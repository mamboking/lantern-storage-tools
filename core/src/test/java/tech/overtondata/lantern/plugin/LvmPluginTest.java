package tech.overtondata.lantern.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static tech.overtondata.lantern.plugin.PictureTesting.itemsAbove;
import static tech.overtondata.lantern.plugin.PictureTesting.itemsWithRole;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Fact.Known;
import tech.overtondata.lantern.model.Fact.Locked;
import tech.overtondata.lantern.model.Fact.NotAvailable;
import tech.overtondata.lantern.model.Gauge;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.model.Usage;
import tech.overtondata.lantern.sample.SampleRunner;

class LvmPluginTest {
  private static final String BACKUP_POOL = "/dev/mapper/vg1--localbkup-thinbkup_pool";
  private static final String TEST_POOL = "/dev/mapper/test--work-pool";

  private final Picture lockedComputer = PictureTesting.lockedPicture("this-computer");
  private final Picture unlockedComputer = PictureTesting.unlockedPicture("this-computer");
  private final Picture virtualMachine = PictureTesting.unlockedPicture("virtual-machine");

  private static Gauge gauge(Item item, String subject) {
    return item.gauges().stream()
        .filter(gauge -> gauge.subject().equals(subject))
        .findFirst()
        .orElseThrow();
  }

  private static int percent(Gauge gauge) {
    if (gauge.usage() instanceof Known<Usage>(Usage usage)) {
      return usage.percent();
    }
    throw new AssertionError(gauge + " is not known");
  }

  @Test
  void showsThePoolButNotItsFullness() {
    Item pool = lockedComputer.item(BACKUP_POOL);
    assertEquals(Role.POOL, pool.role());
    assertEquals("Thin LVM", pool.technology());
    assertEquals(new Locked<Usage>(), gauge(pool, "pool").usage());
    assertEquals(
        List.of(BACKUP_POOL),
        lockedComputer.item("/dev/mapper/vg1--localbkup-localbkup").below());
    assertEquals(List.of("lvm-group:vg1-localbkup"), pool.below());
  }

  @Test
  void anOrdinaryVolumeSitsOnItsGroup() {
    assertEquals(
        List.of("lvm-group:vg0"), lockedComputer.item("/dev/mapper/vg0-home").below());
    assertEquals(
        new Locked<List<String>>(), lockedComputer.item("/dev/mapper/vg0-home").snapshots());
  }

  @Test
  void hidesTheHelperDevices() {
    for (Picture picture : List.of(lockedComputer, unlockedComputer, virtualMachine)) {
      assertTrue(
          picture.items().stream()
              .noneMatch(item -> item.id().matches(".*(_tmeta|_tdata|tpool).*")));
    }
  }

  @Test
  void readsTheFullnessOfThePool() {
    Item pool = unlockedComputer.item(BACKUP_POOL);
    assertEquals(34, percent(gauge(pool, "pool")));
    assertEquals(21, percent(gauge(pool, "pool metadata")));
  }

  @Test
  void aPoolAtExactlyItsThresholdWarns() {
    String lvsJson = rootOutput("this-computer").replace("34.82", "80.00");
    Picture picture =
        PictureTesting.unlockedPicture(
            SampleRunner.of("this-computer").with(ReadCommands.LVS, 0, lvsJson, ""));
    assertEquals(80, percent(gauge(picture.item(BACKUP_POOL), "pool")));
  }

  private static String rootOutput(String setup) {
    try {
      CommandOutput volumes =
          SampleRunner.of(setup).runAsRoot(List.of(ReadCommands.LVS)).getFirst();
      return volumes.output();
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  @Test
  void showsAFullGroupWithoutUnusedSpace() {
    assertTrue(itemsAbove(unlockedComputer, "lvm-group:vg0", Role.UNUSED_SPACE).isEmpty());
    List<Item> unusedItems =
        itemsAbove(unlockedComputer, "lvm-group:vg1-localbkup", Role.UNUSED_SPACE);
    assertEquals(List.of("231 GiB"), unusedItems.stream().map(Item::shortText).toList());
    assertEquals("In vg1-localbkup", unusedItems.getFirst().address());
    assertEquals("Thin pool", unusedItems.getFirst().layerName());
  }

  @Test
  void anAlmostFullPoolWarns() {
    assertTrue(gauge(virtualMachine.item(TEST_POOL), "pool").almostFull());
    assertFalse(gauge(virtualMachine.item(TEST_POOL), "pool metadata").almostFull());
    assertFalse(gauge(virtualMachine.item("lvm-group:test-work"), "volume group").almostFull());
  }

  @Test
  void listsTheSnapshotsOfAVolume() {
    assertEquals(
        new Known<>(List.of("projects-1", "projects-2")),
        virtualMachine.item("/dev/mapper/test--work-projects").snapshots());
    Item snapshot = virtualMachine.item("/dev/mapper/test--work-projects--1");
    assertEquals("projects", snapshot.snapshotOf().orElseThrow());
    assertEquals(List.of(TEST_POOL), snapshot.below());
    assertEquals(
        new Known<>(List.<String>of()),
        virtualMachine.item("/dev/mapper/test--work-plain").snapshots());
  }

  @Test
  void aGroupSitsOnBothDisks() {
    assertEquals(
        List.of("lvm-member:/dev/vdd", "lvm-member:/dev/vde"),
        virtualMachine.item("lvm-group:test-work").below());
    assertEquals(
        List.of("/dev/vdd"), virtualMachine.item("lvm-member:/dev/vdd").below());
  }

  @Test
  void showsThePromisedAndTheRealSizeOfAThinVolume() {
    String machinesId = "/dev/mapper/test--work-machines";
    assertEquals("6 GiB", PictureTesting.detail(virtualMachine, machinesId, "Promised size"));
    assertEquals("2 GiB", PictureTesting.detail(virtualMachine, machinesId, "Real size"));
    assertEquals("Thin", PictureTesting.detail(virtualMachine, machinesId, "Type"));
    assertEquals(
        "Ordinary, not thin",
        PictureTesting.detail(lockedComputer, "/dev/mapper/vg0-home", "Type"));
  }

  @Test
  void aRemovedDiskDoesNotComeBack() throws Exception {
    SampleRunner before = SampleRunner.of("this-computer");
    StorageReader readerBefore = StorageReader.withAllPlugins(before);
    RootReading oldReading = readerBefore.readAsRoot(readerBefore.readBase());

    String lsblkJson = before.run(ReadCommands.LSBLK).output();
    int firstDisk = lsblkJson.indexOf("{", lsblkJson.indexOf('['));
    int secondDisk = lsblkJson.lastIndexOf("{", lsblkJson.indexOf("\"path\": \"/dev/sdb\""));
    StorageReader readerAfter =
        StorageReader.withAllPlugins(
            SampleRunner.of("this-computer")
                .with(
                    ReadCommands.LSBLK,
                    0,
                    lsblkJson.substring(0, firstDisk) + lsblkJson.substring(secondDisk),
                    ""));
    Picture picture = readerAfter.assemble(readerAfter.readBase(), Optional.of(oldReading));
    assertEquals(3, itemsWithRole(picture, Role.DISK).size());
    assertTrue(picture.items().stream().noneMatch(item -> item.id().contains("localbkup")));
  }

  @Test
  void anotherDiskAtTheSamePathIsLocked() throws Exception {
    SampleRunner before = SampleRunner.of("this-computer");
    StorageReader readerBefore = StorageReader.withAllPlugins(before);
    BaseReading baseBefore = readerBefore.readBase();
    RootReading oldReading = readerBefore.readAsRoot(baseBefore);
    String oldUuid =
        baseBefore.deviceTable().devices().stream()
            .filter(device -> device.contentType().equals("LVM2_member"))
            .findFirst()
            .orElseThrow()
            .uuid();
    String lsblkJson = before.run(ReadCommands.LSBLK).output().replace(oldUuid, "another-disk");
    StorageReader readerAfter =
        StorageReader.withAllPlugins(
            SampleRunner.of("this-computer").with(ReadCommands.LSBLK, 0, lsblkJson, ""));
    Picture picture = readerAfter.assemble(readerAfter.readBase(), Optional.of(oldReading));
    assertEquals(new Fact.Locked<Usage>(), gauge(picture.item(BACKUP_POOL), "pool").usage());
    assertEquals(
        new Fact.Locked<Usage>(),
        gauge(picture.item("lvm-group:vg0"), "volume group").usage());
  }

  @Test
  void aFailedReportIsNotEmptySpace() {
    Picture picture =
        PictureTesting.unlockedPicture(
            SampleRunner.of("this-computer").with(ReadCommands.LVS, 5, "", "lvs is broken"));
    Item pool = picture.item(BACKUP_POOL);
    assertEquals(new NotAvailable<Usage>("Not read"), gauge(pool, "pool").usage());
    assertEquals("lvs is broken", pool.problem().orElseThrow().errorText());
    assertEquals(
        new Fact.NotAvailable<List<String>>("Not read"),
        picture.item("/dev/mapper/vg0-home").snapshots());
    assertEquals(100, percent(gauge(picture.item("lvm-group:vg0"), "volume group")));
  }

  @Test
  void aReportThatNobodyUnderstandsIsAProblem() {
    Picture picture =
        PictureTesting.unlockedPicture(
            SampleRunner.of("this-computer").with(ReadCommands.LVS, 0, "{\"report\": 3}", ""));
    assertEquals(
        "The app did not understand the output of \"lvs\".",
        picture.item(BACKUP_POOL).problem().orElseThrow().message());
    assertEquals(1, picture.problems().size());
  }

  @Test
  void aMemberWithoutActiveVolumesDoesNotNameItsGroup() {
    String lsblkJson =
        """
        {"blockdevices": [{"name": "sda", "path": "/dev/sda", "type": "disk",
          "size": 10738466816, "fstype": "LVM2_member"}]}
        """;
    Picture picture = PictureTesting.basicPicture(lsblkJson, "");
    assertEquals(
        "Locked[]", PictureTesting.detail(picture, "lvm-member:/dev/sda", "Volume group"));
    assertTrue(itemsWithRole(picture, Role.POOL).isEmpty());
  }
}
