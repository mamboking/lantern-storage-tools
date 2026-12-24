package tech.overtondata.lantern.plugin;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.CommandRunner;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;
import tech.overtondata.lantern.command.PromptCancelledException;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.command.RootFailedException;
import tech.overtondata.lantern.device.Device;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.device.MountEntry;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.model.Role;

/** Runs the commands of all plug-ins, and lets the plug-ins build one picture from the output. */
public final class StorageReader {
  static final String NOT_SUPPORTED = "Not supported yet";
  private static final Set<String> HIDDEN_TYPES = Set.of("rom", "loop");
  private static final Set<String> MBR_CONTAINER_TYPES = Set.of("0x5", "0xf", "0x85");

  private final CommandRunner commandRunner;
  private final List<StoragePlugin> plugins;

  /** The basic plug-in comes first. The order of the others does not matter. */
  public StorageReader(CommandRunner commandRunner, List<StoragePlugin> plugins) {
    this.commandRunner = commandRunner;
    this.plugins = List.copyOf(plugins);
  }

  public static StorageReader withAllPlugins(CommandRunner commandRunner) {
    return new StorageReader(
        commandRunner, List.of(new BasicPlugin(), new LvmPlugin(), new BtrfsPlugin()));
  }

  /** Runs all commands that work without root, at the same time. */
  public BaseReading readBase() throws InterruptedException {
    List<Command> commands =
        plugins.stream().flatMap(plugin -> plugin.commands().stream()).toList();
    List<CommandOutput> commandOutputs = runTogether(commands);
    List<Problem> problems = new ArrayList<>();
    DeviceTable deviceTable = visibleDevices(readDeviceTable(commandOutputs, problems));
    return new BaseReading(
        commandOutputs, deviceTable, problems, !rootCommands(deviceTable).isEmpty());
  }

  /** Asks for the password once, and runs all commands that need root. */
  public RootReading readAsRoot(BaseReading baseReading)
      throws InterruptedException, PromptCancelledException, RootFailedException {
    List<Command> rootCommands = rootCommands(baseReading.deviceTable());
    return new RootReading(
        baseReading.deviceTable(),
        rootCommands.isEmpty() ? List.of() : commandRunner.runAsRoot(rootCommands));
  }

  /** Builds the picture. Without a root reading, the details are locked. */
  public Picture assemble(BaseReading baseReading, Optional<RootReading> rootReading) {
    DeviceTable deviceTable = baseReading.deviceTable();
    List<CommandOutput> rootOutputs = validOutputs(baseReading, rootReading);
    CommandOutputs outputs =
        new CommandOutputs(
            Stream.concat(baseReading.commandOutputs().stream(), rootOutputs.stream()).toList());
    PictureDraft draft = new PictureDraft();
    baseReading.problems().forEach(draft::addProblem);
    rootOutputs.stream()
        .flatMap(rootOutput -> ToolProblem.of(rootOutput).stream())
        .forEach(draft::addProblem);
    for (StoragePlugin plugin : plugins) {
      plugin.addItems(deviceTable, outputs, draft);
    }
    addUnknownDevices(deviceTable, draft);
    addUnknownContent(deviceTable, draft);
    return draft.finish();
  }

  /** Leaves out the output that belongs to a disk which is no longer in its place. */
  private List<CommandOutput> validOutputs(
      BaseReading baseReading, Optional<RootReading> optionalReading) {
    if (optionalReading.isEmpty()) {
      return List.of();
    }
    RootReading rootReading = optionalReading.get();
    Set<Command> validCommands =
        plugins.stream()
            .flatMap(
                plugin ->
                    plugin
                        .stillValid(rootReading.deviceTable(), baseReading.deviceTable())
                        .stream())
            .collect(Collectors.toSet());
    return rootReading.commandOutputs().stream()
        .filter(rootOutput -> validCommands.contains(rootOutput.command()))
        .toList();
  }

  /** The hint of each plug-in that still has locked details and can show more places. */
  public String lockedPlacesHint(BaseReading baseReading, Optional<RootReading> rootReading) {
    Set<Command> knownCommands =
        validOutputs(baseReading, rootReading).stream()
            .map(CommandOutput::command)
            .collect(Collectors.toSet());
    return String.join(
        " ",
        plugins.stream()
            .filter(
                plugin ->
                    !knownCommands.containsAll(plugin.rootCommands(baseReading.deviceTable())))
            .map(StoragePlugin::lockedPlacesHint)
            .filter(hint -> !hint.isEmpty())
            .toList());
  }

  private List<Command> rootCommands(DeviceTable deviceTable) {
    return plugins.stream().flatMap(plugin -> plugin.rootCommands(deviceTable).stream()).toList();
  }

  private List<CommandOutput> runTogether(List<Command> commands) throws InterruptedException {
    List<Callable<CommandOutput>> calls =
        commands.stream()
            .<Callable<CommandOutput>>map(command -> () -> commandRunner.run(command))
            .toList();
    List<CommandOutput> commandOutputs = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (Future<CommandOutput> call : executor.invokeAll(calls)) {
        commandOutputs.add(call.get());
      }
    } catch (ExecutionException e) {
      switch (e.getCause()) {
        case RuntimeException failure -> throw failure;
        case Error failure -> throw failure;
        case null, default -> throw new IllegalStateException(e.getCause());
      }
    }
    return commandOutputs;
  }

  private static DeviceTable readDeviceTable(
      List<CommandOutput> commandOutputs, List<Problem> problems) {
    CommandOutputs outputs = new CommandOutputs(commandOutputs);
    List<Device> devices =
        read(outputs.of(ReadCommands.LSBLK), DeviceTable::parseDevices, problems);
    List<Problem> mountsProblems = new ArrayList<>();
    List<MountEntry> mounts =
        read(
            outputs.of(ReadCommands.FINDMNT).filter(mountsOutput -> !nothingMounted(mountsOutput)),
            DeviceTable::parseMounts,
            mountsProblems);
    problems.addAll(mountsProblems);
    return new DeviceTable(devices, mounts, mountsProblems.stream().findFirst());
  }

  /** The tool findmnt ends with 1 and prints nothing if it finds no mount. */
  private static boolean nothingMounted(CommandOutput mounts) {
    return mounts.exitCode() == 1 && mounts.output().isBlank() && mounts.errorText().isBlank();
  }

  private interface OutputParser<T> {
    List<T> parse(String output) throws OutputNotUnderstoodException;
  }

  private static <T> List<T> read(
      Optional<CommandOutput> optionalOutput, OutputParser<T> parser, List<Problem> problems) {
    if (optionalOutput.isEmpty()) {
      return List.of();
    }
    CommandOutput commandOutput = optionalOutput.get();
    Optional<Problem> problem = ToolProblem.of(commandOutput);
    if (problem.isPresent()) {
      problems.add(problem.get());
      return List.of();
    }
    try {
      return parser.parse(commandOutput.output());
    } catch (OutputNotUnderstoodException e) {
      problems.add(ToolProblem.notUnderstood(commandOutput, e));
      return List.of();
    }
  }

  /**
   * Leaves out optical drives, empty card readers, compressed memory swap, files that act as disks,
   * the containers of logical partitions, and everything that sits only on these devices.
   */
  private static DeviceTable visibleDevices(DeviceTable deviceTable) {
    Set<String> hiddenPaths = new LinkedHashSet<>();
    boolean changed = true;
    while (changed) {
      changed = false;
      for (Device device : deviceTable.devices()) {
        boolean onHiddenOnly =
            !device.parentPaths().isEmpty() && hiddenPaths.containsAll(device.parentPaths());
        if (isHidden(device) || onHiddenOnly) {
          changed |= hiddenPaths.add(device.path());
        }
      }
    }
    List<Device> visibleDevices =
        deviceTable.devices().stream()
            .filter(device -> !hiddenPaths.contains(device.path()))
            .map(device -> device.withoutParents(hiddenPaths))
            .toList();
    return new DeviceTable(visibleDevices, deviceTable.mounts(), deviceTable.mountsProblem());
  }

  private static boolean isHidden(Device device) {
    return HIDDEN_TYPES.contains(device.type())
        || device.sizeBytes() == 0
        || device.name().startsWith("zram")
        || (device.type().equals("part") && MBR_CONTAINER_TYPES.contains(device.partitionType()));
  }

  private static void addUnknownDevices(DeviceTable deviceTable, PictureDraft draft) {
    for (Device device : deviceTable.devices()) {
      if (!draft.deviceClaimed(device.path())) {
        draft.add(
            unsupported(device.path(), device.type(), device)
                .below(device.parentPaths())
                .build());
      }
    }
  }

  /** Shows content that no plug-in knows. The devices above then sit on this content. */
  private static void addUnknownContent(DeviceTable deviceTable, PictureDraft draft) {
    for (Device device : deviceTable.devices()) {
      if (device.contentType().isEmpty() || draft.contentClaimed(device.path())) {
        continue;
      }
      String contentId = "content:" + device.path();
      List<MountEntry> mounts = deviceTable.mountsOf(device);
      draft.add(
          unsupported(contentId, device.contentType(), device)
              .below(List.of(device.path()))
              .mounts(MountFacts.visibleMounts(mounts))
              .gauges(MountFacts.filesystemGauges(mounts))
              .placeKey(mounts.isEmpty() ? "" : device.uuid() + ":")
              .problem(deviceTable.mountsProblem())
              .build());
      for (Device child : deviceTable.children(device.path())) {
        draft
            .find(child.path())
            .ifPresent(
                childItem ->
                    draft.replace(childItem.withBelowReplaced(device.path(), contentId)));
      }
    }
  }

  private static Item.Builder unsupported(String id, String name, Device device) {
    return Item.builder(id, Role.UNSUPPORTED, NOT_SUPPORTED, name)
        .address(device.path())
        .technology(NOT_SUPPORTED)
        .sizeBytes(device.sizeBytes())
        .details(BasicPlugin.addressAndSize(device))
        .shortText(NOT_SUPPORTED);
  }
}
