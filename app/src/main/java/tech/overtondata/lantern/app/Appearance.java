package tech.overtondata.lantern.app;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.gnome.adw.ColorScheme;
import org.gnome.adw.StyleManager;
import org.gnome.gdk.Display;
import org.gnome.gtk.CssProvider;
import org.gnome.gtk.Gtk;
import tech.overtondata.lantern.session.PreferenceStore;
import tech.overtondata.lantern.session.Preferences;
import tech.overtondata.lantern.session.Theme;
import tech.overtondata.lantern.session.Zoom;

/** Applies the zoom and the theme to the whole app, and saves each choice. */
final class Appearance {
  private final PreferenceStore preferenceStore;
  private final CssProvider zoomCss = new CssProvider();
  private final List<Runnable> changeListeners = new ArrayList<>();
  private final List<Runnable> zoomListeners = new ArrayList<>();
  private final List<Consumer<IOException>> saveFailedListeners = new ArrayList<>();
  private Preferences preferences;

  Appearance(PreferenceStore preferenceStore) {
    this.preferenceStore = preferenceStore;
    preferences = preferenceStore.read();
    Gtk.styleContextAddProviderForDisplay(
        Display.getDefault(), zoomCss, Gtk.STYLE_PROVIDER_PRIORITY_APPLICATION);
    apply();
  }

  Preferences preferences() {
    return preferences;
  }

  void setTheme(Theme theme) {
    change(preferences.withTheme(theme));
  }

  void setZoom(Zoom zoom) {
    change(preferences.withZoom(zoom));
  }

  /** A width that grows with the text of the app. */
  int scaled(int width) {
    return Math.round(width * preferences.zoom().percent() / 100f);
  }

  /** The listener runs after each change of the zoom or the theme. */
  void onChange(Runnable listener) {
    changeListeners.add(listener);
  }

  void onZoomChange(Runnable listener) {
    zoomListeners.add(listener);
  }

  void onSaveFailed(Consumer<IOException> listener) {
    saveFailedListeners.add(listener);
  }

  private void change(Preferences newPreferences) {
    if (newPreferences.equals(preferences)) {
      return;
    }
    boolean newZoom = newPreferences.zoom() != preferences.zoom();
    preferences = newPreferences;
    apply();
    if (newZoom) {
      zoomListeners.forEach(Runnable::run);
    }
    changeListeners.forEach(Runnable::run);
    try {
      preferenceStore.save(newPreferences);
    } catch (IOException e) {
      saveFailedListeners.forEach(listener -> listener.accept(e));
    }
  }

  /**
   * The unit rem is the text size of the desktop, so the zoom multiplies it. A percentage does not
   * work here, because GTK resets the text size in popovers.
   */
  private void apply() {
    zoomCss.loadFromString(
        String.format(
            Locale.ROOT,
            "window, popover, tooltip { font-size: %.2frem; }",
            preferences.zoom().percent() / 100.0));
    StyleManager.getDefault()
        .setColorScheme(
            switch (preferences.theme()) {
              case SYSTEM -> ColorScheme.DEFAULT;
              case LIGHT -> ColorScheme.FORCE_LIGHT;
              case DARK -> ColorScheme.FORCE_DARK;
            });
  }
}
