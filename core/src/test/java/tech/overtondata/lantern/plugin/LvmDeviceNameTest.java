package tech.overtondata.lantern.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LvmDeviceNameTest {
  @Test
  void readsADoubledHyphen() {
    assertEquals(
        new LvmDeviceName("vg1-localbkup", "localbkup", false),
        LvmDeviceName.parse("vg1--localbkup-localbkup"));
    assertEquals(
        new LvmDeviceName("data", "my-disk-2", false), LvmDeviceName.parse("data-my--disk--2"));
  }

  @Test
  void aVolumeNamedRealIsNotAHelper() {
    assertEquals(new LvmDeviceName("vg", "real", false), LvmDeviceName.parse("vg-real"));
    assertEquals(new LvmDeviceName("vg", "home", true), LvmDeviceName.parse("vg-home-real"));
  }

  @Test
  void knowsTheHelpersOfPoolsAndMirrors() {
    for (String mapperName :
        new String[] {"vg-pool_tmeta", "vg-pool_tdata", "vg-pool-tpool", "vg-home_rimage_0"}) {
      assertTrue(LvmDeviceName.parse(mapperName).helper(), mapperName);
    }
  }
}
