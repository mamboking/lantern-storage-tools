package tech.overtondata.lantern.plugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.Device;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.device.MountEntry;

/** Shows btrfs filesystems with their subvolumes and snapshots. */
public final class BtrfsPlugin implements StoragePlugin {
  private static final String CONTENT = "btrfs";
  private static final Comparator<MountEntry> SHORTEST_FIRST =
      Comparator.<MountEntry>comparingInt(mount -> mount.mountPoint().length())
          .thenComparing(MountEntry::mountPoint);

  @Override
  public List<Command> commands() {
    return List.of();
  }

  @Override
  public List<Command> rootCommands(DeviceTable deviceTable) {
    List<Command> rootCommands = new ArrayList<>();
    for (String uuid : devicesByUuidMap(deviceTable).keySet()) {
      mountsOf(uuid, deviceTable).stream()
          .findFirst()
          .ifPresent(
              mount -> {
                rootCommands.add(ReadCommands.btrfsSubvolumes(mount.mountPoint()));
                rootCommands.add(ReadCommands.btrfsUsage(mount.mountPoint()));
              });
    }
    return rootCommands;
  }

  @Override
  public void addItems(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft) {
    devicesByUuidMap(deviceTable)
        .forEach(
            (uuid, devices) ->
                new BtrfsPicture(uuid, devices, mountsOf(uuid, deviceTable), deviceTable, draft)
                    .addItems(outputs));
  }

  @Override
  public String lockedPlacesHint() {
    return "Unlock details to see all btrfs subvolumes. Some of them can be more places.";
  }

  /** All disks of one filesystem have the same UUID. */
  private static Map<String, List<Device>> devicesByUuidMap(DeviceTable deviceTable) {
    Map<String, List<Device>> devicesMap = new LinkedHashMap<>();
    for (Device device : deviceTable.devices()) {
      if (device.contentType().equals(CONTENT)) {
        devicesMap.computeIfAbsent(device.uuid(), newUuid -> new ArrayList<>()).add(device);
      }
    }
    return devicesMap;
  }

  /** The mounts of one filesystem. The root commands use the first one. */
  private static List<MountEntry> mountsOf(String uuid, DeviceTable deviceTable) {
    return deviceTable.mounts().stream()
        .filter(mount -> mount.filesystemType().equals(CONTENT) && mount.uuid().equals(uuid))
        .sorted(SHORTEST_FIRST)
        .toList();
  }
}
