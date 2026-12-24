package tech.overtondata.lantern.plugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.device.MountEntry;

/** Shows btrfs filesystems with their subvolumes and snapshots. */
public final class BtrfsPlugin implements StoragePlugin {
  static final String CONTENT = "btrfs";
  private static final Comparator<String> SHORTEST_FIRST =
      Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder());

  @Override
  public List<Command> commands() {
    return List.of();
  }

  @Override
  public List<Command> rootCommands(DeviceTable deviceTable) {
    List<Command> rootCommands = new ArrayList<>();
    for (String mountPoint : mountPointsByUuidMap(deviceTable).values()) {
      rootCommands.add(ReadCommands.btrfsSubvolumes(mountPoint));
      rootCommands.add(ReadCommands.btrfsUsage(mountPoint));
    }
    return rootCommands;
  }

  @Override
  public void addItems(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft) {}

  @Override
  public String lockedPlacesHint() {
    return "Unlock details to see all btrfs subvolumes. Some of them can be more places.";
  }

  /** The shortest mount point of each mounted btrfs filesystem, by the UUID of the filesystem. */
  private static Map<String, String> mountPointsByUuidMap(DeviceTable deviceTable) {
    Map<String, String> mountPointsMap = new LinkedHashMap<>();
    for (MountEntry mount : deviceTable.mounts()) {
      if (mount.filesystemType().equals(CONTENT)) {
        mountPointsMap.merge(
            mount.uuid(),
            mount.mountPoint(),
            (first, second) -> SHORTEST_FIRST.compare(first, second) <= 0 ? first : second);
      }
    }
    return mountPointsMap;
  }
}
