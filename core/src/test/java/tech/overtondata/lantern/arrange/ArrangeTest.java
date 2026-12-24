package tech.overtondata.lantern.arrange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.plugin.PictureTesting;
import tech.overtondata.lantern.sample.HandmadePictures;

class ArrangeTest {
  private record ArrangedGroup(ItemGroup itemGroup, List<Layer> layers, ColumnLayout columnLayout) {
    List<String> layerNames() {
      return layers.stream().map(Layer::layerName).toList();
    }

    Cell cell(String itemId) {
      return columnLayout.rows().stream()
          .flatMap(List::stream)
          .filter(cell -> cell.itemId().equals(itemId))
          .findFirst()
          .orElseThrow();
    }
  }

  private static List<ArrangedGroup> arrange(Picture picture) {
    ItemGraph itemGraph = new ItemGraph(picture);
    return Grouping.groups(picture, itemGraph).stream()
        .map(
            itemGroup -> {
              List<Layer> layers = LayerOrder.layers(itemGroup, itemGraph);
              return new ArrangedGroup(itemGroup, layers, ColumnLayout.of(layers, itemGraph));
            })
        .toList();
  }

  private static List<Picture> allPictures() {
    List<Picture> pictures = new ArrayList<>(HandmadePictures.all());
    for (String setup : List.of("this-computer", "virtual-machine")) {
      pictures.add(PictureTesting.lockedPicture(setup));
      pictures.add(PictureTesting.unlockedPicture(setup));
    }
    return pictures;
  }

  @Test
  void stratisHasItsThreeLayers() {
    ArrangedGroup group = arrange(HandmadePictures.stratis()).getFirst();
    assertEquals(List.of("Stratis filesystem", "Stratis pool", "Disk"), group.layerNames());
    assertEquals("tank", group.itemGroup().title());
    assertEquals("Stratis on 2 disks", group.itemGroup().technology());
  }

  @Test
  void raidCarriesLvm() {
    ArrangedGroup group = arrange(HandmadePictures.raid()).getFirst();
    assertEquals(
        List.of(
            "Filesystem",
            "Logical volume",
            "Volume group",
            "Physical volume",
            "RAID array",
            "RAID member",
            "Partition",
            "Disk"),
        group.layerNames());
    assertEquals("vg", group.itemGroup().title());
    assertEquals("LVM on 2 disks", group.itemGroup().technology());
  }

  @Test
  void zfsCarriesAnOrdinaryFilesystem() {
    List<String> layerNames = arrange(HandmadePictures.zfs()).getFirst().layerNames();
    List<String> chain = List.of("Filesystem", "ZFS volume", "ZFS pool", "Mirror", "Disk");
    assertEquals(
        chain.stream().map(layerNames::indexOf).sorted().toList(),
        chain.stream().map(layerNames::indexOf).toList());
    assertTrue(layerNames.containsAll(chain));
  }

  @Test
  void encryptionCanBeOnBothSides() {
    assertEquals(
        List.of(
            "Filesystem",
            "Encryption",
            "Logical volume",
            "Volume group",
            "Physical volume",
            "Encryption",
            "Disk"),
        arrange(HandmadePictures.encryptionOnBothSides()).getFirst().layerNames());
  }

  @Test
  void bothOrdersOfEncryptionGetTwoRows() {
    assertEquals(
        List.of(
            "Filesystem",
            "Encryption",
            "Logical volume",
            "Volume group",
            "Physical volume",
            "Encryption",
            "Partition",
            "Disk"),
        arrange(HandmadePictures.encryptionInBothOrders()).getFirst().layerNames());
  }

  @Test
  void thisComputerHasFourGroups() {
    List<ItemGroup> groups =
        arrange(PictureTesting.lockedPicture("this-computer")).stream()
            .map(ArrangedGroup::itemGroup)
            .toList();
    assertEquals(
        List.of(
            "Samsung SSD 990 EVO 1TB: LVM",
            "Seagate Desktop: No pool",
            "Seagate Expansion Desk: No pool",
            "WD Blue SA510 2.5 1TB: Thin LVM"),
        groups.stream().map(group -> group.title() + ": " + group.technology()).toList());
  }

  @Test
  void theVirtualMachineHasItsGroupsInOrder() {
    assertEquals(
        List.of(
            "data: Btrfs on 2 disks",
            "Disk vda: Btrfs",
            "Disk vdh: Not supported yet",
            "test-work: Thin LVM on 2 disks",
            "Disk vdf: No pool",
            "Disk vdg: No pool"),
        arrange(PictureTesting.unlockedPicture("virtual-machine")).stream()
            .map(group -> group.itemGroup().title() + ": " + group.itemGroup().technology())
            .toList());
  }

  @Test
  void theSamsungDiskHasTheColumnsOfTheMockup() {
    Picture picture = PictureTesting.lockedPicture("this-computer");
    ArrangedGroup group = arrange(picture).getFirst();
    assertEquals(5, group.columnLayout().columnCount());
    assertEquals(new Cell("/dev/nvme0n1", 0, 5), group.cell("/dev/nvme0n1"));
    Item partition = picture.item("/dev/nvme0n1p3");
    Item encryption = itemOn(picture, partition.id());
    Item member = itemOn(picture, encryption.id());
    for (Item item : List.of(partition, encryption, member, picture.item("lvm-group:vg0"))) {
      assertEquals(new Cell(item.id(), 2, 2), group.cell(item.id()));
    }
    Item unusedSpace =
        picture.items().stream().filter(item -> item.id().startsWith("unused:/dev/nvme")).findFirst().orElseThrow();
    assertEquals(new Cell(unusedSpace.id(), 4, 1), group.cell(unusedSpace.id()));
  }

  private static Item itemOn(Picture picture, String belowId) {
    return picture.items().stream()
        .filter(item -> item.below().contains(belowId))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void eachLayerIsAboveTheLayersThatCarryIt() {
    for (Picture picture : allPictures()) {
      for (ArrangedGroup group : arrange(picture)) {
        for (Item item : group.itemGroup().items()) {
          for (String belowId : item.below()) {
            assertTrue(row(group, item.id()) < row(group, belowId), item.id() + " on " + belowId);
          }
        }
      }
    }
  }

  private static int row(ArrangedGroup group, String itemId) {
    return IntStream.range(0, group.layers().size())
        .filter(
            index ->
                group.layers().get(index).items().stream()
                    .anyMatch(item -> item.id().equals(itemId)))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void cellsOfOneRowNeverOverlap() {
    for (Picture picture : allPictures()) {
      for (ArrangedGroup group : arrange(picture)) {
        for (List<Cell> row : group.columnLayout().rows()) {
          List<Cell> cells = row.stream().sorted(Comparator.comparingInt(Cell::column)).toList();
          for (int index = 1; index < cells.size(); index++) {
            Cell left = cells.get(index - 1);
            assertTrue(left.column() + left.columnSpan() <= cells.get(index).column(), row.toString());
          }
        }
      }
    }
  }

  @Test
  void eachRowStaysInsideTheColumns() {
    for (Picture picture : allPictures()) {
      int cellCount = 0;
      for (ArrangedGroup group : arrange(picture)) {
        for (Cell cell : group.columnLayout().rows().stream().flatMap(List::stream).toList()) {
          cellCount++;
          assertTrue(cell.column() >= 0 && cell.columnSpan() >= 1, cell.toString());
          assertTrue(
              cell.column() + cell.columnSpan() <= group.columnLayout().columnCount(),
              cell.toString());
        }
      }
      assertEquals(picture.items().size(), cellCount);
    }
  }

  @Test
  void theCellsOfARowGoFromLeftToRight() {
    for (Picture picture : allPictures()) {
      for (ArrangedGroup group : arrange(picture)) {
        for (List<Cell> row : group.columnLayout().rows()) {
          assertEquals(
              row.stream().map(Cell::column).sorted().toList(),
              row.stream().map(Cell::column).toList(),
              row.toString());
        }
      }
    }
  }
}
