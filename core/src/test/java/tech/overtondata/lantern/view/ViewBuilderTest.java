package tech.overtondata.lantern.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.plugin.PictureTesting;
import tech.overtondata.lantern.sample.HandmadePictures;
import tech.overtondata.lantern.sample.SampleRunner;

class ViewBuilderTest {
  private final StorageView lockedComputer = view(PictureTesting.lockedPicture("this-computer"));
  private final StorageView unlockedComputer =
      view(PictureTesting.unlockedPicture("this-computer"));
  private final StorageView virtualMachine =
      view(PictureTesting.unlockedPicture("virtual-machine"));

  private static StorageView view(Picture picture) {
    return ViewBuilder.build(picture, Map.of(), true, "");
  }

  private static PlaceTile place(StorageView storageView, String name) {
    return storageView.places().stream()
        .filter(place -> place.name().equals(name))
        .findFirst()
        .orElseThrow(() -> new AssertionError("No place " + name));
  }

  private static ItemPage pageOfPlace(StorageView storageView, String name) {
    return storageView.pagesMap().get(place(storageView, name).itemId());
  }

  private static GroupLine group(StorageView storageView, String title) {
    return storageView.groups().stream()
        .filter(group -> group.title().equals(title))
        .findFirst()
        .orElseThrow(() -> new AssertionError("No group " + title));
  }

  private static MapBox box(StorageView storageView, String itemId) {
    return storageView.groups().stream()
        .flatMap(group -> group.rows().stream())
        .flatMap(row -> row.boxes().stream())
        .filter(box -> box.itemId().equals(itemId))
        .findFirst()
        .orElseThrow(() -> new AssertionError("No box " + itemId));
  }

  @Test
  void ordersThePlacesOfThisComputer() {
    assertEquals(
        List.of("Home", "System", "localbkup", "media", "mediabkup", "boot", "efi"),
        lockedComputer.places().stream().map(PlaceTile::name).toList());
  }

  @Test
  void showsUsageOfHome() {
    PlaceTile home = place(unlockedComputer, "Home");
    assertEquals("52% of 400 GiB", home.usageText());
    assertEquals(0.52, home.usageBar().orElseThrow().usedFraction(), 0.01);
    assertEquals("/var/home", home.mountPointsText());
    assertEquals("Samsung SSD 990 EVO 1TB, no snapshots", home.footer());
    assertEquals(
        "Samsung SSD 990 EVO 1TB, unlock to see snapshots", place(lockedComputer, "Home").footer());
    assertEquals(
        "Home, /var/home, 52% of 400 GiB, Samsung SSD 990 EVO 1TB, no snapshots",
        home.accessibleText());
  }

  @Test
  void aPlaceOnAPartitionHasNoSnapshots() {
    assertEquals("Seagate Desktop, no snapshots", place(lockedComputer, "media").footer());
  }

  @Test
  void aLockedPoolIsNotSafe() {
    PlaceTile backup = place(lockedComputer, "localbkup");
    assertEquals("Unlock to see how full the pool is", backup.lockedText());
    assertEquals("", backup.dangerText());
    assertEquals("", place(unlockedComputer, "localbkup").lockedText());
    // The volume group below Home is locked too, but a full group is not a danger.
    assertEquals("", place(lockedComputer, "Home").lockedText());
  }

  @Test
  void aFullPoolIsADangerForItsPlaces() {
    for (String name : List.of("projects", "machines")) {
      PlaceTile place =
          virtualMachine.places().stream()
              .filter(tile -> tile.mountPointsText().equals("/srv/" + name))
              .findFirst()
              .orElseThrow();
      assertEquals("The pool is almost full: 83%", place.dangerText());
    }
    assertEquals("", place(virtualMachine, "plain").dangerText());
  }

  @Test
  void aFullPoolMarksItsGroupAndItsBox() {
    assertEquals("pool is almost full: 83%", group(virtualMachine, "test-work").dangerText());
    MapBox poolBox = box(virtualMachine, "/dev/mapper/test--work-pool");
    assertTrue(poolBox.danger());
    assertEquals("83% of 4 GiB", poolBox.secondLine());
    assertEquals("Thin pool, pool, 83% of 4 GiB, almost full", poolBox.accessibleText());
    assertFalse(box(virtualMachine, "lvm-group:test-work").danger());
  }

  @Test
  void aGroupSaysHowMuchIsNotUsed() {
    assertTrue(
        group(lockedComputer, "Samsung SSD 990 EVO 1TB").unusedText().matches("42[89] GiB not used"));
    assertEquals("", group(lockedComputer, "Seagate Desktop").unusedText());
  }

  @Test
  void aSubvolumeHasNoBar() {
    PlaceTile photos = place(virtualMachine, "photos");
    assertTrue(photos.usageBar().isEmpty());
    assertTrue(photos.usageText().matches("Shares .* of free space"), photos.usageText());
    assertEquals("/srv/photos, /mnt/data/photos", photos.mountPointsText());
    assertEquals("data, 1 snapshot", photos.footer());
  }

  @Test
  void aVolumeWithEncryptionOnItKeepsItsSnapshots() {
    // LVM, then LUKS, then ext4. The snapshots belong to the volume two layers below.
    assertEquals(
        "test-work, unlock to see snapshots",
        place(view(PictureTesting.lockedPicture("virtual-machine")), "plain").footer());
  }

  @Test
  void systemListsItsMountPoints() {
    ItemPage system = pageOfPlace(lockedComputer, "System");
    assertEquals("One filesystem, mounted in 3 places", system.mountsHeading());
    assertEquals(
        List.of("/etc", "/var", "/sysroot"),
        system.mounts().stream().map(Mount::mountPoint).toList());
    assertEquals("", pageOfPlace(lockedComputer, "Home").mountsHeading());
  }

  @Test
  void aPageShowsHowThePlaceIsBuilt() {
    ItemPage home = pageOfPlace(lockedComputer, "Home");
    assertEquals(
        List.of(
            "Filesystem",
            "Logical volume",
            "Volume group",
            "Physical volume",
            "Encryption",
            "Partition",
            "Disk"),
        home.builtFrom().stream().map(LayerSection::layerName).toList());
    assertTrue(home.details().isEmpty());
    ItemPage volume = lockedComputer.pagesMap().get("/dev/mapper/vg0-home");
    assertEquals("Volume group", volume.builtFrom().getFirst().layerName());
    assertEquals("Logical volume, vg0/home", volume.subtitle());
    assertEquals("Unlock to see", volume.snapshotsText());
  }

  @Test
  void aLockedDetailSaysSo() {
    ItemPage pool =
        lockedComputer.pagesMap().get("/dev/mapper/vg1--localbkup-thinbkup_pool");
    assertTrue(pool.details().contains(new DetailLine("Data", "Unlock to see", true)));
    assertEquals("Unlock to see how full the pool is", pool.usageText());
  }

  @Test
  void aDiskNamesThePlacesThatUseIt() {
    assertEquals(
        List.of("localbkup"),
        lockedComputer.pagesMap().get("/dev/sda").usedBy().stream().map(PageLink::name).toList());
    assertTrue(pageOfPlace(lockedComputer, "Home").usedBy().isEmpty());
  }

  @Test
  void unusedSpaceNamesItsDisk() {
    ItemPage unusedSpace =
        lockedComputer.pagesMap().entrySet().stream()
            .filter(entry -> entry.getKey().startsWith("unused:/dev/nvme0n1"))
            .findFirst()
            .orElseThrow()
            .getValue();
    assertTrue(unusedSpace.title().matches("42[89] GiB on Samsung SSD 990 EVO 1TB"));
  }

  @Test
  void highlightsOnlyConnectedBoxes() {
    Set<String> connectedIds =
        box(lockedComputer, "filesystem:/dev/mapper/vg0-home").connectedIds();
    assertTrue(connectedIds.containsAll(List.of("lvm-group:vg0", "/dev/nvme0n1")));
    assertFalse(connectedIds.contains("/dev/mapper/vg0-root"));
    assertFalse(connectedIds.contains("filesystem:/dev/nvme0n1p1"));
  }

  @Test
  void aFailedReportSaysNotRead() {
    StorageView storageView =
        view(
            PictureTesting.unlockedPicture(
                SampleRunner.of("this-computer").with(ReadCommands.LVS, 5, "", "broken")));
    PlaceTile backup = place(storageView, "localbkup");
    assertEquals("The app could not read how full the pool is", backup.lockedText());
    assertEquals("WD Blue SA510 2.5 1TB, snapshots not read", backup.footer());
    assertEquals(
        "Not read", box(storageView, "/dev/mapper/vg1--localbkup-thinbkup_pool").secondLine());
    ItemPage volume = storageView.pagesMap().get("/dev/mapper/vg0-home");
    assertEquals("Not read", volume.snapshotsText());
    assertEquals("broken", volume.problem().orElseThrow().errorText());
    assertEquals(1, storageView.problems().size());
  }

  @Test
  void aRenamedPlaceHasItsNameEverywhere() {
    Picture picture = PictureTesting.lockedPicture("this-computer");
    String placeKey = picture.item("filesystem:/dev/mapper/vg0-home").placeKey();
    StorageView storageView =
        ViewBuilder.build(picture, Map.of(placeKey, "R&D <2026>"), true, "");
    assertEquals("R&D <2026>", storageView.places().getFirst().name());
    assertEquals(
        "R&D <2026>", box(storageView, "filesystem:/dev/mapper/vg0-home").name());
    assertEquals("R&D <2026>", pageOfPlace(storageView, "R&D <2026>").title());
    assertEquals(
        List.of("R&D <2026>"),
        storageView.pagesMap().get("/dev/mapper/vg0-home").usedBy().stream()
            .map(PageLink::name)
            .toList());
  }

  @Test
  void anotherTechnologyNeedsNoScreenChange() {
    for (Picture picture : HandmadePictures.all()) {
      StorageView storageView = view(picture);
      assertEquals(
          picture.items().stream().filter(Item::isPlace).map(Item::id).collect(Collectors.toSet()),
          storageView.places().stream().map(PlaceTile::itemId).collect(Collectors.toSet()));
      assertEquals(
          picture.items().stream().map(Item::id).collect(Collectors.toSet()),
          storageView.pagesMap().keySet());
    }
  }

  @Test
  void everyPlaceHasABoxInItsGroup() {
    for (StorageView storageView : List.of(lockedComputer, unlockedComputer, virtualMachine)) {
      for (PlaceTile place : storageView.places()) {
        GroupLine group = storageView.groupOf(place.itemId()).orElseThrow();
        assertTrue(
            group.rows().stream()
                .flatMap(row -> row.boxes().stream())
                .anyMatch(box -> box.itemId().equals(place.itemId())),
            place.name());
      }
    }
  }

  @Test
  void anUnknownItemHasNoGroup() {
    assertEquals(Optional.empty(), virtualMachine.groupOf("no such item"));
  }
}
