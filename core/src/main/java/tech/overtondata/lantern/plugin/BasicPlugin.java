package tech.overtondata.lantern.plugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.Device;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.device.MountEntry;
import tech.overtondata.lantern.model.Detail;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.view.SizeText;

/** Shows disks, partitions, LUKS encryption, ordinary filesystems and unused space. */
public final class BasicPlugin implements StoragePlugin {
  static final long SMALLEST_GAP_BYTES = 1L << 30;
  private static final String LUKS_CONTENT = "crypto_LUKS";
  private static final Set<String> FILESYSTEMS =
      Set.of(
          "ext2", "ext3", "ext4", "xfs", "vfat", "exfat", "ntfs", "f2fs", "jfs", "reiserfs",
          "iso9660", "hfsplus", "udf");

  @Override
  public List<Command> commands() {
    return List.of(ReadCommands.LSBLK, ReadCommands.FINDMNT);
  }

  @Override
  public List<Command> rootCommands(DeviceTable deviceTable) {
    return List.of();
  }

  @Override
  public void addItems(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft) {
    for (Device device : deviceTable.devices()) {
      if (isDisk(device)) {
        draft.add(disk(device));
        addUnusedSpace(device, deviceTable, draft);
      } else if (device.type().equals("part")) {
        draft.add(partition(device));
      } else if (device.type().equals("crypt")) {
        draft.add(unlockedEncryption(device, deviceTable));
      }
      addContent(device, deviceTable, draft);
    }
    addZfsDatasets(deviceTable, draft);
  }

  static List<Detail> addressAndSize(Device device) {
    return List.of(
        known("Address", device.path()), known("Size", SizeText.of(device.sizeBytes())));
  }

  static Detail known(String label, String text) {
    return new Detail(label, new Fact.Known<>(text));
  }

  /** Some virtual devices also have the type "disk", but they sit on other devices. */
  private static boolean isDisk(Device device) {
    return device.type().equals("disk") && device.parentPaths().isEmpty();
  }

  private static Item disk(Device device) {
    String connection = connectionName(device);
    List<Detail> details = new ArrayList<>(addressAndSize(device));
    String shortText = SizeText.of(device.sizeBytes());
    if (!connection.isEmpty()) {
      details.add(known("Connection", connection));
      shortText += ", " + connection;
    }
    return Item.builder(device.path(), Role.DISK, "Disk", diskName(device))
        .address(device.path())
        .sizeBytes(device.sizeBytes())
        .details(details)
        .shortText(shortText)
        .build();
  }

  private static String diskName(Device device) {
    if (device.model().isEmpty()) {
      return "Disk " + device.name();
    }
    boolean vendorSaysNothing =
        device.vendor().isEmpty()
            || device.vendor().equals("ATA")
            || device
                .model()
                .toLowerCase(Locale.ROOT)
                .startsWith(device.vendor().toLowerCase(Locale.ROOT));
    return vendorSaysNothing ? device.model() : device.vendor() + " " + device.model();
  }

  private static String connectionName(Device device) {
    return device.connection().equals("nvme")
        ? "NVMe"
        : device.connection().toUpperCase(Locale.ROOT);
  }

  private static Item partition(Device device) {
    String number =
        device.partitionNumber().isPresent()
            ? Integer.toString(device.partitionNumber().getAsInt())
            : device.name();
    return Item.builder(device.path(), Role.PARTITION, "Partition", "Partition " + number)
        .address(device.path())
        .sizeBytes(device.sizeBytes())
        .below(device.parentPaths())
        .details(addressAndSize(device))
        .shortText(SizeText.of(device.sizeBytes()))
        .build();
  }

  private static Item unlockedEncryption(Device device, DeviceTable deviceTable) {
    boolean isLuks =
        deviceTable.devices().stream()
            .filter(parent -> device.parentPaths().contains(parent.path()))
            .anyMatch(parent -> parent.contentType().equals(LUKS_CONTENT));
    return encryption(device.path(), isLuks ? "LUKS encryption" : "Encryption", device, "Unlocked")
        .below(device.parentPaths())
        .shortText("unlocked")
        .build();
  }

  private static Item lockedEncryption(Device device) {
    return encryption("locked:" + device.path(), "LUKS encryption", device, "Locked")
        .below(List.of(device.path()))
        .shortText("Locked")
        .build();
  }

  private static Item.Builder encryption(String id, String name, Device device, String state) {
    List<Detail> details = new ArrayList<>(addressAndSize(device));
    details.add(known("State", state));
    return Item.builder(id, Role.ENCRYPTION, "Encryption", name)
        .address(device.path())
        .sizeBytes(device.sizeBytes())
        .details(details);
  }

  private static void addContent(Device device, DeviceTable deviceTable, PictureDraft draft) {
    if (device.contentType().equals(LUKS_CONTENT)) {
      draft.claimContent(device.path());
      boolean unlocked =
          deviceTable.children(device.path()).stream()
              .anyMatch(child -> child.type().equals("crypt"));
      if (!unlocked) {
        draft.add(lockedEncryption(device));
      }
    } else if (device.contentType().equals("swap")) {
      draft.claimContent(device.path());
      draft.add(swap(device));
    } else if (FILESYSTEMS.contains(device.contentType())) {
      draft.claimContent(device.path());
      draft.add(filesystem(device, deviceTable));
    }
  }

  private static Item swap(Device device) {
    return Item.builder("filesystem:" + device.path(), Role.FILESYSTEM, "Swap", "Swap")
        .address(device.path())
        .sizeBytes(device.sizeBytes())
        .below(List.of(device.path()))
        .details(addressAndSize(device))
        .shortText(SizeText.of(device.sizeBytes()))
        .build();
  }

  private static Item filesystem(Device device, DeviceTable deviceTable) {
    List<MountEntry> mounts = deviceTable.mountsOf(device);
    List<Detail> details = new ArrayList<>(addressAndSize(device));
    details.add(known("Type", device.contentType()));
    details.add(known("Encrypted", sitsOnEncryption(device, deviceTable) ? "Yes" : "No"));
    String filesystemId = device.uuid().isEmpty() ? device.path() : device.uuid();
    return Item.builder(
            "filesystem:" + device.path(),
            Role.FILESYSTEM,
            "Filesystem",
            device.label().isEmpty() ? device.contentType() : device.label())
        .address(device.path())
        .sizeBytes(device.sizeBytes())
        .below(List.of(device.path()))
        .gauges(MountFacts.filesystemGauges(mounts))
        .details(details)
        .mounts(MountFacts.visibleMounts(mounts))
        .placeKey(mounts.isEmpty() ? "" : filesystemId + ":")
        .shortText(
            mounts.isEmpty()
                ? device.contentType() + ", " + MountFacts.withoutMountsText(deviceTable)
                : device.contentType())
        .problem(deviceTable.mountsProblem())
        .build();
  }

  private static boolean sitsOnEncryption(Device device, DeviceTable deviceTable) {
    return device.type().equals("crypt")
        || deviceTable.devices().stream()
            .filter(parent -> device.parentPaths().contains(parent.path()))
            .anyMatch(parent -> sitsOnEncryption(parent, deviceTable));
  }

  private static void addUnusedSpace(Device disk, DeviceTable deviceTable, PictureDraft draft) {
    List<Device> children = deviceTable.children(disk.path());
    List<Device> partitions =
        children.stream()
            .filter(child -> child.type().equals("part"))
            .sorted(Comparator.comparingLong(child -> child.startBytes().orElse(0)))
            .toList();
    boolean usedWithoutPartitions =
        partitions.isEmpty() && (!children.isEmpty() || !disk.contentType().isEmpty());
    // Without all start positions, the app cannot know where the gaps are.
    boolean unknownPosition =
        partitions.stream().anyMatch(partition -> partition.startBytes().isEmpty());
    if (usedWithoutPartitions || unknownPosition) {
      return;
    }
    long usedUntil = 0;
    for (Device partition : partitions) {
      long partitionStart = partition.startBytes().getAsLong();
      addGap(disk, usedUntil, partitionStart, draft);
      usedUntil = Math.max(usedUntil, partitionStart + partition.sizeBytes());
    }
    addGap(disk, usedUntil, disk.sizeBytes(), draft);
  }

  private static void addGap(Device disk, long gapStart, long gapEnd, PictureDraft draft) {
    long gapBytes = gapEnd - gapStart;
    if (gapBytes < SMALLEST_GAP_BYTES) {
      return;
    }
    draft.add(
        Item.builder(
                "unused:" + disk.path() + ":" + gapStart,
                Role.UNUSED_SPACE,
                "Partition",
                "Not used")
            .address(disk.path())
            .sizeBytes(gapBytes)
            .below(List.of(disk.path()))
            .details(List.of(known("Size", SizeText.of(gapBytes))))
            .shortText(SizeText.of(gapBytes))
            .build());
  }

  /** A ZFS dataset has no block device, so only its mounts show it. */
  private static void addZfsDatasets(DeviceTable deviceTable, PictureDraft draft) {
    Map<String, List<MountEntry>> datasetsMap = new LinkedHashMap<>();
    for (MountEntry mount : deviceTable.mounts()) {
      if (mount.filesystemType().equals("zfs")) {
        datasetsMap.computeIfAbsent(mount.source(), newSource -> new ArrayList<>()).add(mount);
      }
    }
    datasetsMap.forEach(
        (dataset, mounts) ->
            draft.add(
                Item.builder("filesystem:" + dataset, Role.FILESYSTEM, "Filesystem", dataset)
                    .address(dataset)
                    .technology(StorageReader.NOT_SUPPORTED)
                    .sizeBytes(mounts.getFirst().usage().totalBytes())
                    .gauges(MountFacts.filesystemGauges(mounts))
                    .details(List.of(known("Type", "zfs")))
                    .mounts(MountFacts.visibleMounts(mounts))
                    .placeKey(dataset + ":")
                    .shortText("zfs")
                    .build()));
  }
}
