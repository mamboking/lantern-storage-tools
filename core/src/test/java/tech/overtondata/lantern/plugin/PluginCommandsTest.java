package tech.overtondata.lantern.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.DeviceTable;

class PluginCommandsTest {
  private static final List<StoragePlugin> PLUGINS =
      List.of(new BasicPlugin(), new LvmPlugin(), new BtrfsPlugin());

  private static DeviceTable lvmAndBtrfs() throws Exception {
    return new DeviceTable(
        DeviceTable.parseDevices(
            """
            {"blockdevices": [
              {"name": "sda", "path": "/dev/sda", "type": "disk", "size": 9, "fstype": "LVM2_member"},
              {"name": "sdb", "path": "/dev/sdb", "type": "disk", "size": 9, "fstype": "btrfs",
               "uuid": "data-uuid"}]}
            """),
        DeviceTable.parseMounts(
            """
            {"filesystems": [
              {"target": "/srv/photos", "source": "/dev/sdb[/photos]", "fstype": "btrfs",
               "uuid": "data-uuid"},
              {"target": "/mnt/data", "source": "/dev/sdb", "fstype": "btrfs",
               "uuid": "data-uuid"}]}
            """));
  }

  @Test
  void eachPluginUsesOnlyPermittedCommands() throws Exception {
    DeviceTable deviceTable = lvmAndBtrfs();
    for (StoragePlugin plugin : PLUGINS) {
      for (Command command : plugin.commands()) {
        assertTrue(ReadCommands.permits(command), command.toString());
      }
      for (Command command : plugin.rootCommands(deviceTable)) {
        assertTrue(ReadCommands.permits(command), command.toString());
      }
    }
    assertEquals(
        List.of(ReadCommands.LVS, ReadCommands.VGS, ReadCommands.PVS),
        new LvmPlugin().rootCommands(deviceTable));
  }

  @Test
  void asksForNoRootCommandWithoutLvmAndBtrfs() throws Exception {
    DeviceTable deviceTable =
        new DeviceTable(
            DeviceTable.parseDevices(
                """
                {"blockdevices": [{"name": "sda", "path": "/dev/sda", "type": "disk", "size": 9,
                  "fstype": "xfs"}]}
                """),
            List.of());
    for (StoragePlugin plugin : PLUGINS) {
      assertTrue(plugin.rootCommands(deviceTable).isEmpty());
    }
  }

  @Test
  void readsABtrfsFilesystemOnTwoMountsOnce() throws Exception {
    assertEquals(
        List.of(
            ReadCommands.btrfsSubvolumes("/mnt/data"), ReadCommands.btrfsUsage("/mnt/data")),
        new BtrfsPlugin().rootCommands(lvmAndBtrfs()));
  }

  @Test
  void onlyBtrfsCanHideMorePlaces() {
    assertFalse(new BtrfsPlugin().lockedPlacesHint().isEmpty());
    assertTrue(new LvmPlugin().lockedPlacesHint().isEmpty());
  }
}
