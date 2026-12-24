package tech.overtondata.lantern.plugin;

import static tech.overtondata.lantern.plugin.BasicPlugin.known;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.Device;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.device.MountEntry;
import tech.overtondata.lantern.model.Detail;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.view.SizeText;

/** Builds the items of one btrfs filesystem. */
final class BtrfsPicture {
  private static final String NOT_READ = "Not read";
  private static final String SUBVOLUME_LAYER = "Subvolume";
  private static final Pattern SUBVOLUME_ID = Pattern.compile("(?:^|,)subvolid=(\\d+)");

  /** The path is the last option, so a comma in it does no harm. */
  private static final Pattern SUBVOLUME_PATH = Pattern.compile("(?:^|,)subvol=/(.*)$");

  private final String uuid;
  private final String filesystemId;
  private final List<Device> devices;
  private final List<MountEntry> mounts;
  private final DeviceTable deviceTable;
  private final PictureDraft draft;

  BtrfsPicture(
      String uuid,
      List<Device> devices,
      List<MountEntry> mounts,
      DeviceTable deviceTable,
      PictureDraft draft) {
    this.uuid = uuid;
    this.filesystemId = "btrfs:" + uuid;
    this.devices = devices;
    this.mounts = mounts;
    this.deviceTable = deviceTable;
    this.draft = draft;
  }

  /** The content of one command, or the reason why it is missing. */
  private record Report<T>(Fact<T> content, Optional<Problem> problem) {}

  private interface OutputParser<T> {
    T parse(String output) throws OutputNotUnderstoodException;
  }

  void addItems(CommandOutputs outputs) {
    devices.forEach(device -> draft.claimContent(device.path()));
    if (mounts.isEmpty()) {
      draft.add(
          filesystem()
              .shortText(MountFacts.withoutMountsText(deviceTable))
              .details(basicDetails())
              .problem(deviceTable.mountsProblem())
              .build());
      return;
    }
    String mountPoint = mounts.getFirst().mountPoint();
    Report<BtrfsUsage> usageReport =
        read(outputs, ReadCommands.btrfsUsage(mountPoint), BtrfsUsage::parse);
    draft.add(
        filesystem()
            .gauges(MountFacts.filesystemGauges(mounts))
            .details(mountedDetails(usageReport.content()))
            .problem(usageReport.problem())
            .build());
    addSubvolumes(
        read(outputs, ReadCommands.btrfsSubvolumes(mountPoint), BtrfsSubvolumeList::parse));
  }

  private <T> Report<T> read(CommandOutputs outputs, Command command, OutputParser<T> parser) {
    Optional<CommandOutput> optionalOutput = outputs.of(command);
    if (optionalOutput.isEmpty()) {
      return new Report<>(new Fact.Locked<>(), Optional.empty());
    }
    CommandOutput commandOutput = optionalOutput.get();
    Optional<Problem> failure = ToolProblem.of(commandOutput);
    if (failure.isPresent()) {
      return new Report<>(new Fact.NotAvailable<>(NOT_READ), failure);
    }
    try {
      return new Report<>(
          new Fact.Known<>(parser.parse(commandOutput.output())), Optional.empty());
    } catch (OutputNotUnderstoodException e) {
      Problem problem = ToolProblem.notUnderstood(commandOutput, e);
      draft.addProblem(problem);
      return new Report<>(new Fact.NotAvailable<>(NOT_READ), Optional.of(problem));
    }
  }

  private Item.Builder filesystem() {
    String label = devices.getFirst().label();
    return Item.builder(
            filesystemId,
            Role.POOL,
            "Btrfs filesystem",
            label.isEmpty() ? "Btrfs filesystem" : label)
        .technology("Btrfs")
        .sizeBytes(devices.stream().mapToLong(Device::sizeBytes).sum())
        .below(devices.stream().map(Device::path).toList());
  }

  private List<Detail> basicDetails() {
    return List.of(known("Disks", Integer.toString(devices.size())));
  }

  private List<Detail> mountedDetails(Fact<BtrfsUsage> usageFact) {
    List<Detail> details = new ArrayList<>();
    details.add(known("Used", SizeText.of(mounts.getFirst().usage().usedBytes())));
    details.addAll(basicDetails());
    details.add(new Detail("Profile", usageFact.map(BtrfsUsage::dataProfile)));
    for (Device device : devices) {
      details.add(new Detail("Use of " + device.path(), useOf(device, usageFact)));
    }
    return details;
  }

  private static Fact<String> useOf(Device device, Fact<BtrfsUsage> usageFact) {
    if (usageFact instanceof Fact.Known<BtrfsUsage>(BtrfsUsage usage)
        && !usage.usedBytesByDeviceMap().containsKey(device.path())) {
      return new Fact.NotAvailable<>(NOT_READ);
    }
    return usageFact.map(usage -> SizeText.of(usage.usedBytesByDeviceMap().get(device.path())));
  }

  /** A subvolume that a person can reach through at least one folder. */
  private record PlaceSubvolume(long id, String path, List<MountEntry> mounts) {}

  private void addSubvolumes(Report<List<BtrfsSubvolume>> listReport) {
    List<BtrfsSubvolume> subvolumes =
        listReport.content() instanceof Fact.Known<List<BtrfsSubvolume>>(List<BtrfsSubvolume> list)
            ? list
            : List.of();
    Map<Long, PlaceSubvolume> placesMap = mountedSubvolumes();
    for (BtrfsSubvolume subvolume : subvolumes) {
      List<MountEntry> folderMounts = subvolume.isSnapshot() ? List.of() : folderMounts(subvolume);
      PlaceSubvolume mounted = placesMap.get(subvolume.id());
      if (mounted != null) {
        mounted.mounts().addAll(folderMounts);
      } else if (!folderMounts.isEmpty()) {
        placesMap.put(
            subvolume.id(),
            new PlaceSubvolume(subvolume.id(), subvolume.path(), new ArrayList<>(folderMounts)));
      }
    }
    placesMap.values().forEach(place -> draft.add(place(place, subvolumes, listReport)));
    List<BtrfsSubvolume> others =
        subvolumes.stream().filter(subvolume -> !placesMap.containsKey(subvolume.id())).toList();
    if (!others.isEmpty()) {
      draft.add(otherSubvolumes(others));
    }
  }

  private Map<Long, PlaceSubvolume> mountedSubvolumes() {
    Map<Long, PlaceSubvolume> placesMap = new LinkedHashMap<>();
    for (MountEntry mount : mounts) {
      Matcher idOption = SUBVOLUME_ID.matcher(mount.options());
      Matcher pathOption = SUBVOLUME_PATH.matcher(mount.options());
      long id = idOption.find() ? Long.parseLong(idOption.group(1)) : BtrfsSubvolumeList.TOP_LEVEL_ID;
      String path = pathOption.find() ? pathOption.group(1) : "";
      placesMap
          .computeIfAbsent(id, newId -> new PlaceSubvolume(newId, path, new ArrayList<>()))
          .mounts()
          .add(mount);
    }
    return placesMap;
  }

  /** The subvolume appears as a folder in each mount that shows its parent folder. */
  private List<MountEntry> folderMounts(BtrfsSubvolume subvolume) {
    List<MountEntry> folderMounts = new ArrayList<>();
    for (MountEntry mount : mounts) {
      String folder =
          (mount.mountPoint().equals("/") ? "" : mount.mountPoint()) + "/" + subvolume.lastFolder();
      boolean covered =
          deviceTable.mounts().stream().anyMatch(other -> other.mountPoint().equals(folder));
      if (mount.folder().equals(subvolume.parentFolder()) && !covered) {
        folderMounts.add(
            new MountEntry(
                folder,
                mount.source(),
                mount.filesystemType(),
                mount.uuid(),
                "/" + subvolume.path(),
                mount.options(),
                mount.usage(),
                mount.deviceNumber()));
      }
    }
    return folderMounts;
  }

  private Item place(
      PlaceSubvolume place,
      List<BtrfsSubvolume> subvolumes,
      Report<List<BtrfsSubvolume>> listReport) {
    boolean topLevel = place.id() == BtrfsSubvolumeList.TOP_LEVEL_ID;
    Optional<BtrfsSubvolume> listed =
        subvolumes.stream().filter(subvolume -> subvolume.id() == place.id()).findFirst();
    Fact<List<String>> snapshots = snapshots(topLevel, listed, listReport.content());
    List<Mount> visibleMounts = MountFacts.visibleMounts(place.mounts());
    return Item.builder(
            "btrfs-subvolume:" + uuid + ":" + place.id(),
            Role.VOLUME,
            SUBVOLUME_LAYER,
            topLevel ? "Top level" : place.path())
        .address(visibleMounts.getFirst().mountPoint())
        .below(List.of(filesystemId))
        .details(
            List.of(
                known("Path", "/" + place.path()),
                known("Subvolume ID", Long.toString(place.id()))))
        .mounts(visibleMounts)
        .snapshots(snapshots)
        .snapshotOf(
            listed
                .filter(BtrfsSubvolume::isSnapshot)
                .map(snapshot -> originName(snapshot, subvolumes)))
        .placeKey(uuid + ":" + place.path())
        .shortText(snapshotsText(snapshots))
        .problem(listReport.problem())
        .build();
  }

  private static Fact<List<String>> snapshots(
      boolean topLevel, Optional<BtrfsSubvolume> listed, Fact<List<BtrfsSubvolume>> listFact) {
    return switch (listFact) {
      case Fact.Locked<List<BtrfsSubvolume>> locked -> new Fact.Locked<>();
      case Fact.NotAvailable<List<BtrfsSubvolume>>(String reason) ->
          new Fact.NotAvailable<>(reason);
      case Fact.Known<List<BtrfsSubvolume>>(List<BtrfsSubvolume> subvolumes) -> {
        if (listed.isPresent()) {
          yield new Fact.Known<>(snapshotNames(listed.get().uuid(), subvolumes));
        }
        // The list does not have the UUID of the top level. A snapshot of an unknown subvolume can
        // come from the top level, or from a subvolume that somebody deleted.
        yield topLevel && allOriginsListed(subvolumes)
            ? new Fact.Known<>(List.of())
            : new Fact.NotAvailable<>(NOT_READ);
      }
    };
  }

  private static boolean allOriginsListed(List<BtrfsSubvolume> subvolumes) {
    List<String> uuids = subvolumes.stream().map(BtrfsSubvolume::uuid).toList();
    return subvolumes.stream()
        .filter(BtrfsSubvolume::isSnapshot)
        .allMatch(snapshot -> uuids.contains(snapshot.originUuid()));
  }

  /** The last folder of each snapshot, or the full paths if two of them have the same folder. */
  private static List<String> snapshotNames(String originUuid, List<BtrfsSubvolume> subvolumes) {
    List<BtrfsSubvolume> snapshots =
        subvolumes.stream()
            .filter(subvolume -> subvolume.originUuid().equals(originUuid))
            .toList();
    List<String> folders = snapshots.stream().map(BtrfsSubvolume::lastFolder).toList();
    return new HashSet<>(folders).size() == folders.size()
        ? folders
        : snapshots.stream().map(BtrfsSubvolume::path).toList();
  }

  private static String originName(BtrfsSubvolume snapshot, List<BtrfsSubvolume> subvolumes) {
    return subvolumes.stream()
        .filter(subvolume -> subvolume.uuid().equals(snapshot.originUuid()))
        .map(BtrfsSubvolume::path)
        .findFirst()
        .orElse("an unknown subvolume");
  }

  private static String snapshotsText(Fact<List<String>> snapshots) {
    return switch (snapshots) {
      case Fact.Known<List<String>>(List<String> names) when names.isEmpty() -> "no snapshots";
      case Fact.Known<List<String>>(List<String> names) when names.size() == 1 -> "1 snapshot";
      case Fact.Known<List<String>>(List<String> names) -> names.size() + " snapshots";
      case Fact.Locked<List<String>> locked -> "Unlock to see";
      case Fact.NotAvailable<List<String>> notAvailable -> "snapshots not read";
    };
  }

  private Item otherSubvolumes(List<BtrfsSubvolume> others) {
    long snapshotCount = others.stream().filter(BtrfsSubvolume::isSnapshot).count();
    return Item.builder(
            "btrfs-others:" + uuid,
            Role.VOLUME,
            SUBVOLUME_LAYER,
            others.size() == 1
                ? "1 other subvolume"
                : others.size() + " other subvolumes")
        .below(List.of(filesystemId))
        .details(List.of(known("Snapshots", Long.toString(snapshotCount))))
        .shortText(snapshotCount == 1 ? "1 snapshot" : snapshotCount + " snapshots")
        .build();
  }
}
