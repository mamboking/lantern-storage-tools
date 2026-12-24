package tech.overtondata.lantern.view;

import java.util.Locale;

/** Writes a number of bytes for people, for example "400 GiB" or "7.3 TiB". */
public final class SizeText {
  private static final double KIB = 1L << 10;
  private static final double MIB = 1L << 20;
  private static final double GIB = 1L << 30;
  private static final double TIB = 1L << 40;

  private SizeText() {}

  public static String of(long bytes) {
    if (Math.round(bytes / GIB) >= 1024) {
      return String.format(Locale.ROOT, "%.1f TiB", bytes / TIB).replace(".0 ", " ");
    }
    if (Math.round(bytes / MIB) >= 1024) {
      return Math.round(bytes / GIB) + " GiB";
    }
    if (Math.round(bytes / KIB) >= 1024) {
      return Math.round(bytes / MIB) + " MiB";
    }
    return Math.round(bytes / KIB) + " KiB";
  }
}
