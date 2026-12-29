package tech.overtondata.lantern.session;

/** What the user chose for the look of the app. */
public record Preferences(Theme theme, Zoom zoom) {
  public static final Preferences DEFAULT = new Preferences(Theme.SYSTEM, Zoom.PERCENT_100);

  public Preferences withTheme(Theme newTheme) {
    return new Preferences(newTheme, zoom);
  }

  public Preferences withZoom(Zoom newZoom) {
    return new Preferences(theme, newZoom);
  }
}
