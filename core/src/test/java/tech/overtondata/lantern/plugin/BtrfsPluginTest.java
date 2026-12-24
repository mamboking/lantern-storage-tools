package tech.overtondata.lantern.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static tech.overtondata.lantern.plugin.PictureTesting.detail;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.model.Fact.Known;
import tech.overtondata.lantern.model.Fact.Locked;
import tech.overtondata.lantern.model.Fact.NotAvailable;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.sample.SampleRunner;

class BtrfsPluginTest {
  private final Picture locked = PictureTesting.lockedPicture("virtual-machine");
  private final Picture unlocked = PictureTesting.unlockedPicture("virtual-machine");

  /** The virtual machine also has btrfs on its system disk. The tests look only at "data". */
  private static Item dataFilesystem(Picture picture) {
    return picture.items().stream()
        .filter(item -> item.role() == Role.POOL && item.name().equals("data"))
        .findFirst()
        .orElseThrow();
  }

  private static List<Item> subvolumes(Picture picture) {
    return PictureTesting.itemsAbove(picture, dataFilesystem(picture).id(), Role.VOLUME);
  }

  private static Item subvolume(Picture picture, String name) {
    return subvolumes(picture).stream()
        .filter(item -> item.name().equals(name))
        .findFirst()
        .orElseThrow(() -> new AssertionError("No subvolume " + name));
  }

  private static List<String> names(List<Item> items) {
    return items.stream().map(Item::name).sorted().toList();
  }

  @Test
  void joinsBothDisksByUuid() {
    Item filesystem = dataFilesystem(locked);
    assertEquals(List.of("/dev/mapper/data-1", "/dev/mapper/data-2"), filesystem.below());
    assertEquals("Btrfs", filesystem.technology());
    assertEquals("2", detail(locked, filesystem.id(), "Disks"));
    assertEquals("Locked[]", detail(locked, filesystem.id(), "Profile"));
  }

  @Test
  void showsOnlyMountedSubvolumesBeforeTheUnlock() {
    assertEquals(List.of("Top level", "photos"), names(subvolumes(locked)));
    Item photos = subvolume(locked, "photos");
    assertEquals(new Locked<List<String>>(), photos.snapshots());
    assertEquals("Unlock to see", photos.shortText());
    assertEquals(List.of(new Mount("/srv/photos", "/photos")), photos.mounts());
  }

  @Test
  void showsSubvolumesInsideAMountedFolder() {
    List<Item> places = subvolumes(unlocked).stream().filter(Item::isPlace).toList();
    assertEquals(List.of("Top level", "documents", "photos", "projects"), names(places));
    assertEquals(
        List.of(new Mount("/mnt/data/documents", "/documents")),
        subvolume(unlocked, "documents").mounts());
  }

  @Test
  void photosIsOnePlaceWithTwoMountPoints() {
    assertEquals(
        List.of(new Mount("/srv/photos", "/photos"), new Mount("/mnt/data/photos", "/photos")),
        subvolume(unlocked, "photos").mounts());
  }

  @Test
  void putsTheRestInOneBox() {
    Item others = subvolume(unlocked, "4 other subvolumes");
    assertFalse(others.isPlace());
    assertEquals("3", detail(unlocked, others.id(), "Snapshots"));
  }

  @Test
  void countsTheSnapshots() {
    assertEquals(
        new Known<>(List.of("documents-1", "documents-2")),
        subvolume(unlocked, "documents").snapshots());
    assertEquals("2 snapshots", subvolume(unlocked, "documents").shortText());
    assertEquals("1 snapshot", subvolume(unlocked, "photos").shortText());
    assertEquals("no snapshots", subvolume(unlocked, "projects").shortText());
    assertEquals(new Known<>(List.<String>of()), subvolume(unlocked, "Top level").snapshots());
  }

  @Test
  void readsTheProfileAndTheUseOfEachDisk() {
    String filesystemId = dataFilesystem(unlocked).id();
    assertEquals("raid1", detail(unlocked, filesystemId, "Profile"));
    assertEquals("672 MiB", detail(unlocked, filesystemId, "Use of /dev/mapper/data-1"));
  }

  @Test
  void severalFoldersOfOneSubvolumeAreOnePlace() {
    String optionsText = "\"options\": \"rw,subvolid=256,subvol=/root\", \"size\": 100";
    Picture picture =
        PictureTesting.basicPicture(
            """
            {"blockdevices": [{"name": "sda", "path": "/dev/sda", "type": "disk", "size": 100,
              "fstype": "btrfs", "uuid": "u1"}]}
            """,
            """
            {"filesystems": [
              {"target": "/sysroot", "source": "/dev/sda[/root]", "fstype": "btrfs", "uuid": "u1",
               "fsroot": "/root", OPTIONS},
              {"target": "/var", "source": "/dev/sda[/root/ostree/deploy/fedora/var]",
               "fstype": "btrfs", "uuid": "u1", "fsroot": "/root/ostree/deploy/fedora/var", OPTIONS},
              {"target": "/etc", "source": "/dev/sda[/root/ostree/deploy/fedora/deploy/1.0/etc]",
               "fstype": "btrfs", "uuid": "u1",
               "fsroot": "/root/ostree/deploy/fedora/deploy/1.0/etc", OPTIONS}]}
            """
                .replace("OPTIONS", optionsText));
    List<Item> places = picture.items().stream().filter(Item::isPlace).toList();
    assertEquals(1, places.size());
    assertEquals(3, places.getFirst().mounts().size());
    assertEquals("u1:root", places.getFirst().placeKey());
  }

  @Test
  void aFailedListKeepsTheMountedSubvolumes() {
    Picture picture =
        PictureTesting.unlockedPicture(
            SampleRunner.of("virtual-machine")
                .with(ReadCommands.btrfsSubvolumes("/mnt/data"), 1, "", "ERROR: broken"));
    assertEquals(List.of("Top level", "photos"), names(subvolumes(picture)));
    Item photos = subvolume(picture, "photos");
    assertEquals(new NotAvailable<List<String>>("Not read"), photos.snapshots());
    assertEquals("ERROR: broken", photos.problem().orElseThrow().errorText());
    assertEquals("raid1", detail(picture, dataFilesystem(picture).id(), "Profile"));
  }

  @Test
  void aFilesystemThatIsNotMountedSaysSo() {
    Picture picture =
        PictureTesting.basicPicture(
            """
            {"blockdevices": [{"name": "sda", "path": "/dev/sda", "type": "disk", "size": 100,
              "fstype": "btrfs", "uuid": "u1"}]}
            """,
            "");
    Item filesystem = picture.item("btrfs:u1");
    assertEquals("Btrfs filesystem", filesystem.name());
    assertEquals("Not mounted", filesystem.shortText());
    assertTrue(filesystem.gauges().isEmpty());
  }

  @Test
  void equalSnapshotNamesBecomeFullPaths() {
    String listText =
        """
        ID 256 gen 10 parent 5 top level 5 parent_uuid - uuid home path home
        ID 257 gen 10 parent 5 top level 5 parent_uuid home uuid s1 path .snapshots/1/snapshot
        ID 258 gen 10 parent 5 top level 5 parent_uuid home uuid s2 path .snapshots/2/snapshot
        ID 259 gen 10 parent 5 top level 5 parent_uuid deleted uuid s3 path .snapshots/3/snapshot
        """;
    Picture picture =
        PictureTesting.unlockedPicture(
            SampleRunner.of("virtual-machine")
                .with(ReadCommands.btrfsSubvolumes("/mnt/data"), 0, listText, ""));
    assertEquals(
        new Known<>(List.of(".snapshots/1/snapshot", ".snapshots/2/snapshot")),
        subvolume(picture, "home").snapshots());
    // Nobody knows if the third snapshot belongs to the top level.
    assertTrue(subvolume(picture, "Top level").snapshots() instanceof NotAvailable<List<String>>);
  }

  @Test
  void aSubvolumeInsideAMountedSubvolumeIsAPlace() {
    String listText =
        """
        ID 256 gen 31 parent 5 top level 5 parent_uuid - uuid u1 path <FS_TREE>/root
        ID 260 gen 31 parent 256 top level 256 parent_uuid - uuid u2 path root/videos
        """;
    Picture picture =
        PictureTesting.unlockedPicture(
            SampleRunner.of("virtual-machine")
                .with(ReadCommands.btrfsSubvolumes("/"), 0, listText, ""));
    Item videos =
        PictureTesting.itemsWithRole(picture, Role.VOLUME).stream()
            .filter(item -> item.name().equals("root/videos"))
            .findFirst()
            .orElseThrow();
    assertEquals(List.of(new Mount("/videos", "/root/videos")), videos.mounts());
  }

  @Test
  void anotherDiskAtTheSameFolderIsLocked() throws Exception {
    SampleRunner before = SampleRunner.of("virtual-machine");
    StorageReader readerBefore = StorageReader.withAllPlugins(before);
    RootReading oldReading = readerBefore.readAsRoot(readerBefore.readBase());
    String oldUuid = dataFilesystem(locked).id().substring("btrfs:".length());
    SampleRunner after = SampleRunner.of("virtual-machine");
    for (Command command : List.of(ReadCommands.LSBLK, ReadCommands.FINDMNT)) {
      after.with(command, 0, before.run(command).output().replace(oldUuid, "backup-b"), "");
    }
    StorageReader readerAfter = StorageReader.withAllPlugins(after);
    Picture picture = readerAfter.assemble(readerAfter.readBase(), Optional.of(oldReading));
    assertEquals(List.of("Top level", "photos"), names(subvolumes(picture)));
    assertEquals(new Locked<List<String>>(), subvolume(picture, "photos").snapshots());
    assertEquals("Locked[]", detail(picture, "btrfs:backup-b", "Profile"));
  }

  @Test
  void unknownMountsAreNotAFactAboutTheFilesystem() {
    Picture picture =
        PictureTesting.lockedPicture(
            SampleRunner.of("virtual-machine").with(ReadCommands.FINDMNT, 124, "", ""));
    Item filesystem = dataFilesystem(picture);
    assertEquals("Not read", filesystem.shortText());
    assertTrue(filesystem.problem().isPresent());
  }
}
