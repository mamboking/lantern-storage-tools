package tech.overtondata.lantern.session;

import java.util.Arrays;
import java.util.Optional;

/** The zoom steps, from small to large. */
public enum Zoom {
  PERCENT_80(80),
  PERCENT_90(90),
  PERCENT_100(100),
  PERCENT_110(110),
  PERCENT_125(125),
  PERCENT_150(150),
  PERCENT_175(175),
  PERCENT_200(200);

  private final int percent;

  Zoom(int percent) {
    this.percent = percent;
  }

  public int percent() {
    return percent;
  }

  /** The next step. The largest step stays. */
  public Zoom larger() {
    return values()[Math.min(ordinal() + 1, values().length - 1)];
  }

  /** The step before. The smallest step stays. */
  public Zoom smaller() {
    return values()[Math.max(ordinal() - 1, 0)];
  }

  public static Optional<Zoom> ofPercent(int percent) {
    return Arrays.stream(values()).filter(zoom -> zoom.percent == percent).findFirst();
  }
}
