package tech.overtondata.lantern.session;

import java.util.Locale;

/** The colors of the app. SYSTEM follows the desktop. */
public enum Theme {
  SYSTEM,
  LIGHT,
  DARK;

  /** The name in the preferences file. */
  public String fileName() {
    return name().toLowerCase(Locale.ROOT);
  }
}
