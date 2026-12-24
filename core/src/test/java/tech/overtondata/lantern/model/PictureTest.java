package tech.overtondata.lantern.model;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class PictureTest {
  @Test
  void aPictureRejectsALinkToAnUnknownItem() {
    Item volume = Item.builder("a", Role.VOLUME, "Logical volume", "a").below(List.of("b")).build();
    assertThrows(IllegalArgumentException.class, () -> new Picture(List.of(volume), List.of()));
  }

  @Test
  void aPictureRejectsTwoItemsWithTheSameId() {
    Item disk = Item.builder("a", Role.DISK, "Disk", "a").build();
    assertThrows(IllegalArgumentException.class, () -> new Picture(List.of(disk, disk), List.of()));
  }
}
