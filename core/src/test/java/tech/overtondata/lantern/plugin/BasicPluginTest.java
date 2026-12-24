package tech.overtondata.lantern.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static tech.overtondata.lantern.plugin.PictureTesting.basicPicture;
import static tech.overtondata.lantern.plugin.PictureTesting.itemsAbove;
import static tech.overtondata.lantern.plugin.PictureTesting.itemsWithRole;

import java.util.List;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Role;

class BasicPluginTest {
  private static final long GIB = 1L << 30;

  private final Picture thisComputer = PictureTesting.lockedPicture("this-computer");
  private final Picture virtualMachine = PictureTesting.lockedPicture("virtual-machine");

  @Test
  void namesTheDisksOfThisComputer() {
    List<String> diskNames =
        itemsWithRole(thisComputer, Role.DISK).stream().map(Item::name).sorted().toList();
    assertEquals(4, diskNames.size(), diskNames.toString());
    assertTrue(diskNames.contains("WD Blue SA510 2.5 1TB"), diskNames.toString());
    assertTrue(diskNames.contains("Samsung SSD 990 EVO 1TB"), diskNames.toString());
    assertTrue(diskNames.contains("Seagate Expansion Desk"), diskNames.toString());
  }

  @Test
  void aDiskWithoutAModelHasItsDeviceName() {
    assertEquals("Disk vda", virtualMachine.item("/dev/vda").name());
  }

  @Test
  void findsTheUnusedSpaceOnTheSamsungDisk() {
    List<Item> unusedItems = itemsAbove(thisComputer, "/dev/nvme0n1", Role.UNUSED_SPACE);
    assertEquals(1, unusedItems.size());
    long roundedGib = Math.round((double) unusedItems.getFirst().sizeBytes() / GIB);
    assertTrue(roundedGib == 428 || roundedGib == 429, roundedGib + " GiB");
  }

  @Test
  void hidesAMountWithTheSameFolder() {
    List<String> mountPoints =
        thisComputer.item("filesystem:/dev/mapper/vg0-root").mounts().stream()
            .map(Mount::mountPoint)
            .sorted()
            .toList();
    assertEquals(List.of("/etc", "/sysroot", "/var"), mountPoints);
  }

  @Test
  void hidesTheCompressedMemorySwap() {
    assertTrue(thisComputer.items().stream().noneMatch(item -> item.id().contains("zram")));
  }

  @Test
  void showsALockedLuksDevice() {
    Item lockedEncryption = virtualMachine.item("locked:/dev/vdf1");
    assertEquals(Role.ENCRYPTION, lockedEncryption.role());
    assertEquals("Locked", lockedEncryption.shortText());
    assertEquals(List.of("/dev/vdf1"), lockedEncryption.below());
    assertTrue(
        virtualMachine.items().stream()
            .noneMatch(item -> item.below().contains("locked:/dev/vdf1")));
  }

  @Test
  void showsAnEmptyDiskAsUnusedSpace() {
    List<Item> unusedItems = itemsAbove(virtualMachine, "/dev/vdg", Role.UNUSED_SPACE);
    assertEquals(List.of(4 * GIB), unusedItems.stream().map(Item::sizeBytes).toList());
    assertEquals("Not used", unusedItems.getFirst().name());
  }

  @Test
  void showsRaidAsNotSupportedYet() {
    Item array = virtualMachine.item("/dev/md127");
    assertEquals(Role.UNSUPPORTED, array.role());
    assertEquals("raid1", array.name());
    assertEquals(List.of("/dev/md127"), virtualMachine.item("filesystem:/dev/md127").below());
    assertEquals(List.of("content:/dev/vdh1", "content:/dev/vdh2"), array.below());
    assertEquals(List.of("/dev/vdh1"), virtualMachine.item("content:/dev/vdh1").below());
  }

  @Test
  void saysIfAFilesystemIsEncrypted() {
    assertEquals("Yes", PictureTesting.detail(thisComputer, "filesystem:/dev/mapper/vg0-home", "Encrypted"));
    assertEquals("No", PictureTesting.detail(thisComputer, "filesystem:/dev/sdc1", "Encrypted"));
  }

  @Test
  void ignoresASmallGap() {
    // The partition starts at 1 MiB. The disk ends 1 GiB minus 1 byte after the partition.
    long partitionEnd = (1L << 20) + 5 * GIB;
    assertTrue(itemsWithRole(diskWithOnePartition(partitionEnd + GIB - 1), Role.UNUSED_SPACE).isEmpty());
    assertEquals(
        List.of(GIB),
        itemsWithRole(diskWithOnePartition(partitionEnd + GIB), Role.UNUSED_SPACE).stream()
            .map(Item::sizeBytes)
            .toList());
  }

  private static Picture diskWithOnePartition(long diskBytes) {
    return basicPicture(
        """
        {"blockdevices": [{"name": "sda", "path": "/dev/sda", "type": "disk", "size": %d,
          "pttype": "gpt", "children": [{"name": "sda1", "path": "/dev/sda1", "type": "part",
          "size": %d, "start": 2048, "partn": 1, "fstype": "xfs"}]}]}
        """
            .formatted(diskBytes, 5 * GIB),
        "");
  }

  @Test
  void hidesTheContainerOfLogicalPartitions() {
    Picture picture =
        basicPicture(
            """
            {"blockdevices": [{"name": "sda", "path": "/dev/sda", "type": "disk",
              "size": 10738466816, "pttype": "dos", "children": [
              {"name": "sda1", "path": "/dev/sda1", "type": "part", "size": 1024, "start": 2048,
               "partn": 1, "parttype": "0x5"},
              {"name": "sda5", "path": "/dev/sda5", "type": "part", "size": 5368709120,
               "start": 4096, "partn": 5, "parttype": "0x83", "fstype": "ext4"}]}]}
            """,
            "");
    assertEquals(
        List.of("Partition 5"),
        itemsWithRole(picture, Role.PARTITION).stream().map(Item::name).toList());
    assertFalse(picture.items().stream().anyMatch(item -> item.id().contains("sda1")));
    assertEquals(1, itemsWithRole(picture, Role.UNUSED_SPACE).size());
  }

  @Test
  void showsAMountedZfsDataset() {
    Picture picture =
        basicPicture(
            "{\"blockdevices\": []}",
            """
            {"filesystems": [{"target": "/tank", "source": "tank/files", "fstype": "zfs",
              "fsroot": "/", "size": 100, "used": 10, "avail": 90}]}
            """);
    Item dataset = picture.item("filesystem:tank/files");
    assertTrue(dataset.isPlace());
    assertEquals("Not supported yet", dataset.technology());
  }

  @Test
  void aFilesystemWithoutAMountSaysSo() {
    Item filesystem = diskWithOnePartition(6 * GIB).item("filesystem:/dev/sda1");
    assertEquals("xfs, Not mounted", filesystem.shortText());
    assertFalse(filesystem.isPlace());
  }

  @Test
  void showsAFilesystemThatFillsAWholeDisk() {
    Picture picture =
        basicPicture(
            """
            {"blockdevices": [{"name": "sda", "path": "/dev/sda", "type": "disk",
              "size": 10738466816, "fstype": "ext4"}]}
            """,
            "");
    assertEquals(List.of("/dev/sda"), picture.item("filesystem:/dev/sda").below());
    assertTrue(itemsWithRole(picture, Role.UNUSED_SPACE).isEmpty());
  }

  @Test
  void hidesEverythingThatSitsOnAFile() {
    Picture picture =
        basicPicture(
            """
            {"blockdevices": [{"name": "loop0", "path": "/dev/loop0", "type": "loop",
              "size": 10738466816, "fstype": "crypto_LUKS", "children": [
              {"name": "secret", "path": "/dev/mapper/secret", "type": "crypt",
               "size": 10738466816, "fstype": "ext4"}]}]}
            """,
            "");
    assertEquals(List.of(), picture.items());
  }
}
