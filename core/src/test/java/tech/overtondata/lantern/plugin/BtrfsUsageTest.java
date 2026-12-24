package tech.overtondata.lantern.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;

class BtrfsUsageTest {
  @Test
  void readsTheProfile() throws Exception {
    BtrfsUsage usage =
        BtrfsUsage.parse(
            """
            Overall:
                Device size:\t\t        8552185856
                Data ratio:\t\t\t              2.00

            Data,RAID1: Size:427556864, Used:387973120 (90.74%)
               /dev/mapper/data-1\t 427556864
               /dev/mapper/data-2\t 427556864

            Metadata,RAID1: Size:268435456, Used:655360 (0.24%)
               /dev/mapper/data-1\t 268435456
               /dev/mapper/data-2\t 268435456

            Unallocated:
               /dev/mapper/data-1\t3571712000
               /dev/mapper/data-2\t3571712000
            """);
    assertEquals("raid1", usage.dataProfile());
    assertEquals(
        Map.of("/dev/mapper/data-1", 695992320L, "/dev/mapper/data-2", 695992320L),
        usage.usedBytesByDeviceMap());
  }

  @Test
  void rejectsTextWithoutADataSection() {
    assertThrows(OutputNotUnderstoodException.class, () -> BtrfsUsage.parse("Overall:\n"));
  }
}
