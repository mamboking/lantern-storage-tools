package tech.overtondata.lantern.app;

import java.util.Arrays;
import java.util.function.IntConsumer;
import org.gnome.adw.ComboRow;
import org.gnome.adw.PreferencesDialog;
import org.gnome.adw.PreferencesGroup;
import org.gnome.adw.PreferencesPage;
import org.gnome.gtk.StringList;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.session.Preferences;
import tech.overtondata.lantern.session.Theme;
import tech.overtondata.lantern.session.Zoom;

/** The dialog "Preferences". Each change applies immediately. */
final class PreferencesWindow {
  /** In the order of the enum Theme. */
  private static final String[] THEME_NAMES = {"System", "Light", "Dark"};

  private final Appearance appearance;
  private PreferencesDialog openDialog;
  private ComboRow themeRow;
  private ComboRow zoomRow;

  PreferencesWindow(Appearance appearance) {
    this.appearance = appearance;
  }

  void open(Widget parent) {
    if (openDialog != null) {
      return;
    }
    Preferences preferences = appearance.preferences();
    themeRow =
        row(
            "Theme",
            "System follows the desktop.",
            THEME_NAMES,
            preferences.theme().ordinal(),
            position -> appearance.setTheme(Theme.values()[position]));
    zoomRow =
        row(
            "Zoom",
            "Ctrl and + or − also change the zoom.",
            Arrays.stream(Zoom.values()).map(zoom -> zoom.percent() + "%").toArray(String[]::new),
            preferences.zoom().ordinal(),
            position -> appearance.setZoom(Zoom.values()[position]));
    PreferencesGroup group = new PreferencesGroup();
    group.add(themeRow);
    group.add(zoomRow);
    PreferencesPage page = new PreferencesPage();
    page.add(group);
    openDialog = new PreferencesDialog();
    openDialog.add(page);
    openDialog.onClosed(() -> openDialog = null);
    openDialog.present(parent);
  }

  private static ComboRow row(
      String title, String subtitle, String[] choices, int position, IntConsumer choose) {
    ComboRow row = new ComboRow();
    row.setTitle(title);
    row.setSubtitle(subtitle);
    row.setModel(new StringList(choices));
    row.setSelected(position);
    row.onNotify("selected", property -> choose.accept(row.getSelected()));
    return row;
  }

  /** After a shortcut changed the zoom, the open dialog shows the new choice. */
  void showChoices() {
    if (openDialog != null) {
      themeRow.setSelected(appearance.preferences().theme().ordinal());
      zoomRow.setSelected(appearance.preferences().zoom().ordinal());
    }
  }

  ComboRow zoomRow() {
    return zoomRow;
  }

  ComboRow themeRow() {
    return themeRow;
  }
}
