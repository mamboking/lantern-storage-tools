package tech.overtondata.lantern.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.model.Fact.Known;
import tech.overtondata.lantern.model.Fact.Locked;

class GaugeTest {
  @Test
  void aPercentageRoundsDown() {
    assertEquals(89, new Usage(896, 1000, 104).percent());
  }

  @Test
  void aGaugeWarnsAtItsThreshold() {
    assertTrue(new Gauge("pool", new Known<>(new Usage(80, 100, 20)), 80).almostFull());
    assertFalse(new Gauge("pool", new Known<>(new Usage(799, 1000, 201)), 80).almostFull());
  }

  @Test
  void aLockedGaugeDoesNotClaimAnything() {
    assertFalse(new Gauge("pool", new Locked<>(), 80).almostFull());
  }
}
