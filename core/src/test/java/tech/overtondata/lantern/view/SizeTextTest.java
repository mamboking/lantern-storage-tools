package tech.overtondata.lantern.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SizeTextTest {
  @Test
  void writesSizes() {
    assertEquals("100 GiB", SizeText.of(107307073536L));
    assertEquals("7.3 TiB", SizeText.of(7999423774720L));
    assertEquals("2 TiB", SizeText.of(2199023255552L));
    assertEquals("88 MiB", SizeText.of(92274688L));
    assertEquals("12 KiB", SizeText.of(12288L));
    assertEquals("0 KiB", SizeText.of(0L));
  }

  @Test
  void aSizeJustBelowAUnitUsesTheNextUnit() {
    assertEquals("1 GiB", SizeText.of((1L << 30) - 1));
    assertEquals("1 TiB", SizeText.of((1L << 40) - 1));
  }
}
