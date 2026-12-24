package tech.overtondata.lantern.model;

import tech.overtondata.lantern.model.Fact.Known;

/** Something that can fill up. The subject completes the text "The … is almost full". */
public record Gauge(String subject, Fact<Usage> usage, int warningPercent) {
  /** The warning percentage of a gauge that is allowed to be full. */
  public static final int NEVER = 101;

  /** False if the usage is not known, so a caller must also look at the state of the fact. */
  public boolean almostFull() {
    return usage instanceof Known<Usage>(Usage known) && known.percent() >= warningPercent;
  }
}
