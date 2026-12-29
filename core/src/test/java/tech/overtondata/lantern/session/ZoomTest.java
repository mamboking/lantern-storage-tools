package tech.overtondata.lantern.session;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class ZoomTest {
  @Test
  void goesOneStep() {
    assertEquals(Zoom.PERCENT_125, Zoom.PERCENT_110.larger());
    assertEquals(Zoom.PERCENT_100, Zoom.PERCENT_110.smaller());
  }

  @Test
  void staysAtTheEnds() {
    assertEquals(Zoom.PERCENT_200, Zoom.PERCENT_200.larger());
    assertEquals(Zoom.PERCENT_80, Zoom.PERCENT_80.smaller());
  }

  @Test
  void knowsOnlyItsSteps() {
    assertEquals(Optional.of(Zoom.PERCENT_175), Zoom.ofPercent(175));
    assertEquals(Optional.empty(), Zoom.ofPercent(5000));
  }
}
