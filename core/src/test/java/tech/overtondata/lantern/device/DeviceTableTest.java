package tech.overtondata.lantern.device;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;

class DeviceTableTest {
  @Test
  void joinsADeviceThatHasSeveralParents() throws Exception {
    List<Device> devices =
        DeviceTable.parseDevices(
            """
            {"blockdevices": [
              {"name": "sda", "path": "/dev/sda", "type": "disk", "size": 100, "children": [
                {"name": "md0", "path": "/dev/md0", "type": "raid1", "size": 90}]},
              {"name": "sdb", "path": "/dev/sdb", "type": "disk", "size": 100, "children": [
                {"name": "md0", "path": "/dev/md0", "type": "raid1", "size": 90}]}]}
            """);
    assertEquals(
        List.of("/dev/sda", "/dev/md0", "/dev/sdb"), devices.stream().map(Device::path).toList());
    assertEquals(List.of("/dev/sda", "/dev/sdb"), devices.get(1).parentPaths());
  }

  @Test
  void convertsTheStartToBytes() throws Exception {
    List<Device> devices =
        DeviceTable.parseDevices(
            """
            {"blockdevices": [
              {"name": "sda1", "path": "/dev/sda1", "type": "part", "size": 5, "start": 34}]}
            """);
    assertEquals(OptionalLong.of(17408), devices.getFirst().startBytes());
  }

  @Test
  void findsAMountThroughItsSourceFolder() throws Exception {
    DeviceTable deviceTable =
        new DeviceTable(
            DeviceTable.parseDevices(
                """
                {"blockdevices": [{"name": "vg0-root", "path": "/dev/mapper/vg0-root",
                  "type": "lvm", "size": 100, "fstype": "xfs", "maj:min": "252:1"}]}
                """),
            DeviceTable.parseMounts(
                """
                {"filesystems": [{"target": "/etc", "source": "/dev/mapper/vg0-root[/ostree/x]",
                  "fstype": "xfs", "fsroot": "/ostree/x", "size": 100, "used": 40, "avail": 60,
                  "maj:min": "9:9"}]}
                """));
    List<MountEntry> mounts = deviceTable.mountsOf(deviceTable.devices().getFirst());
    assertEquals(List.of("/etc"), mounts.stream().map(MountEntry::mountPoint).toList());
    assertEquals("/ostree/x", mounts.getFirst().folder());
  }

  @Test
  void findsAMountThroughItsDeviceNumber() throws Exception {
    DeviceTable deviceTable =
        new DeviceTable(
            DeviceTable.parseDevices(
                """
                {"blockdevices": [{"name": "sda1", "path": "/dev/sda1", "type": "part",
                  "size": 100, "fstype": "ext4", "maj:min": "8:1"}]}
                """),
            DeviceTable.parseMounts(
                """
                {"filesystems": [{"target": "/", "source": "/dev/root", "fstype": "ext4",
                  "maj:min": "8:1"}]}
                """));
    assertEquals(1, deviceTable.mountsOf(deviceTable.devices().getFirst()).size());
  }

  @Test
  void findsAMountBelowAnotherMount() throws Exception {
    List<MountEntry> mounts =
        DeviceTable.parseMounts(
            """
            {"filesystems": [{"target": "/", "source": "/dev/a", "children": [
              {"target": "/home", "source": "/dev/b"}]}]}
            """);
    assertEquals(List.of("/", "/home"), mounts.stream().map(MountEntry::mountPoint).toList());
  }

  @Test
  void rejectsBrokenJson() {
    assertThrows(OutputNotUnderstoodException.class, () -> DeviceTable.parseDevices("{"));
    assertThrows(OutputNotUnderstoodException.class, () -> DeviceTable.parseDevices(""));
    assertThrows(OutputNotUnderstoodException.class, () -> DeviceTable.parseDevices("{}"));
    assertThrows(OutputNotUnderstoodException.class, () -> DeviceTable.parseMounts("{\"a\": 1}"));
  }

  @Test
  void readsNoMountsFromEmptyText() throws Exception {
    assertEquals(List.of(), DeviceTable.parseMounts(""));
  }
}
