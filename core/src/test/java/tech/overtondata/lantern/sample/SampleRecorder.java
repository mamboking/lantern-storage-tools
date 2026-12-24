package tech.overtondata.lantern.sample;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.CommandRunner;
import tech.overtondata.lantern.command.HostCommandRunner;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.command.RootPrompt;
import tech.overtondata.lantern.command.StorageAccess;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.plugin.BasicPlugin;
import tech.overtondata.lantern.plugin.BtrfsPlugin;
import tech.overtondata.lantern.plugin.LvmPlugin;
import tech.overtondata.lantern.plugin.StoragePlugin;

/** Saves the output of all read commands of this computer, with all UUIDs replaced. */
public final class SampleRecorder {
  private static final List<StoragePlugin> PLUGINS =
      List.of(new BasicPlugin(), new LvmPlugin(), new BtrfsPlugin());

  private SampleRecorder() {}

  public static void main(String[] arguments) throws Exception {
    if (arguments.length == 0) {
      System.err.println("Usage: SampleRecorder <folder> [--pkexec|--sudo]");
      System.exit(2);
    }
    boolean asRoot = arguments.length > 1;
    RootPrompt rootPrompt =
        asRoot && arguments[1].equals("--sudo") ? RootPrompt.SUDO : RootPrompt.PKEXEC;
    CommandRunner commandRunner = new HostCommandRunner(StorageAccess.READ_ONLY, rootPrompt);

    List<CommandOutput> normalOutputs = new ArrayList<>();
    for (StoragePlugin plugin : PLUGINS) {
      for (Command command : plugin.commands()) {
        normalOutputs.add(commandRunner.run(command));
      }
    }
    List<CommandOutput> rootOutputs = asRoot ? readAsRoot(commandRunner, normalOutputs) : List.of();
    write(Path.of(arguments[0]), normalOutputs, rootOutputs);
  }

  private static List<CommandOutput> readAsRoot(
      CommandRunner commandRunner, List<CommandOutput> normalOutputs) throws Exception {
    DeviceTable deviceTable =
        new DeviceTable(
            DeviceTable.parseDevices(outputOf(ReadCommands.LSBLK, normalOutputs)),
            DeviceTable.parseMounts(outputOf(ReadCommands.FINDMNT, normalOutputs)));
    List<Command> rootCommands =
        PLUGINS.stream().flatMap(plugin -> plugin.rootCommands(deviceTable).stream()).toList();
    return rootCommands.isEmpty() ? List.of() : commandRunner.runAsRoot(rootCommands);
  }

  private static String outputOf(Command command, List<CommandOutput> commandOutputs) {
    return commandOutputs.stream()
        .filter(commandOutput -> commandOutput.command().equals(command))
        .findFirst()
        .orElseThrow()
        .output();
  }

  static void write(
      Path folder, List<CommandOutput> normalOutputs, List<CommandOutput> rootOutputs)
      throws IOException {
    Files.createDirectories(folder);
    ObjectMapper jsonWriter = new ObjectMapper();
    ArrayNode indexJson = jsonWriter.createArrayNode();
    Anonymizer anonymizer = new Anonymizer();
    for (CommandOutput commandOutput : Stream.concat(normalOutputs.stream(), rootOutputs.stream()).toList()) {
      String outputFile =
          "%02d-%s.txt".formatted(indexJson.size() + 1, commandOutput.command().tool());
      Files.writeString(folder.resolve(outputFile), anonymizer.anonymize(commandOutput.output()));
      ObjectNode entryJson = indexJson.addObject();
      commandOutput
          .command()
          .words()
          .forEach(word -> entryJson.withArray("words").add(anonymizer.anonymize(word)));
      entryJson.put("root", rootOutputs.contains(commandOutput));
      entryJson.put("exitCode", commandOutput.exitCode());
      entryJson.put("outputFile", outputFile);
      entryJson.put("errorText", anonymizer.anonymize(commandOutput.errorText()));
    }
    Files.writeString(
        folder.resolve("index.json"),
        jsonWriter.writerWithDefaultPrettyPrinter().writeValueAsString(indexJson) + "\n");
  }

  /** Replaces each UUID by a counter. The same UUID always gets the same replacement. */
  static final class Anonymizer {
    private static final Pattern UUID =
        Pattern.compile("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    private static final Pattern LVM_UUID =
        Pattern.compile("\\b[A-Za-z0-9]{6}(-[A-Za-z0-9]{4}){5}-[A-Za-z0-9]{6}\\b");
    private static final Pattern VFAT_ID =
        Pattern.compile("(?<=\"uuid\": ?\")[0-9A-F]{4}-[0-9A-F]{4}(?=\")");

    private final Map<String, String> uuidMap = new HashMap<>();
    private final Map<String, String> lvmUuidMap = new HashMap<>();
    private final Map<String, String> vfatIdMap = new HashMap<>();

    String anonymize(String text) {
      String withoutUuids =
          replace(text, UUID, uuidMap, "00000000-0000-4000-8000-%012d");
      String withoutLvmUuids =
          replace(withoutUuids, LVM_UUID, lvmUuidMap, "lvmuid-0000-0000-0000-0000-0000-%06d");
      return replace(withoutLvmUuids, VFAT_ID, vfatIdMap, "0000-%04d");
    }

    private static String replace(
        String text, Pattern pattern, Map<String, String> replacementsMap, String format) {
      return pattern
          .matcher(text)
          .replaceAll(
              match ->
                  replacementsMap.computeIfAbsent(
                      match.group(), newId -> format.formatted(replacementsMap.size() + 1)));
    }
  }
}
