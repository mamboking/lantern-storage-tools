package tech.overtondata.lantern.app;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.gnome.gdk.Display;
import org.gnome.glib.GLib;
import org.gnome.gobject.Value;
import org.gnome.gtk.AccessibleProperty;
import org.gnome.gtk.Button;
import org.gnome.gtk.CssProvider;
import org.gnome.gtk.Gtk;
import org.gnome.gtk.Label;
import org.gnome.gtk.Widget;
import org.gnome.pango.EllipsizeMode;
import org.gnome.pango.WrapMode;
import org.javagi.gobject.types.Types;

/** Small helpers for all screens. Except for loadGLib, call them only after the app started. */
final class Screen {
  private Screen() {}

  /**
   * Loads the class GLib. Call this first in the main method.
   *
   * <p>Java-GI frees objects on its own thread, which loads the class MainContext. That class and
   * GLib load each other. If both threads start at the same time, they wait for each other forever.
   */
  static void loadGLib() {
    GLib.getMonotonicTime();
  }

  /** Runs a change of the screen on the thread of GTK. */
  static void onMainThread(Runnable screenUpdate) {
    GLib.idleAddOnce(screenUpdate::run);
  }

  static void loadCss() {
    try (InputStream cssFile = Screen.class.getResourceAsStream("lantern.css")) {
      CssProvider cssProvider = new CssProvider();
      cssProvider.loadFromString(new String(cssFile.readAllBytes(), StandardCharsets.UTF_8));
      Gtk.styleContextAddProviderForDisplay(
          Display.getDefault(), cssProvider, Gtk.STYLE_PROVIDER_PRIORITY_APPLICATION);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Sets the text for screen readers. */
  static void describe(Widget widget, String accessibleText) {
    Value labelText = new Value();
    labelText.init(Types.STRING);
    labelText.setString(accessibleText);
    widget.updatePropertyValue(
        new AccessibleProperty[] {AccessibleProperty.LABEL}, new Value[] {labelText});
  }

  /** The button that leads from an item to its box in the map. */
  static Button jumpButton(String itemName, Runnable jump) {
    Button jumpButton = Button.fromIconName("find-location-symbolic");
    jumpButton.addCssClass("flat");
    jumpButton.addCssClass("circular");
    jumpButton.setTooltipText("Show how it is put together");
    describeJump(jumpButton, itemName);
    jumpButton.onClicked(jump::run);
    return jumpButton;
  }

  static void describeJump(Button jumpButton, String itemName) {
    describe(jumpButton, "Show how " + itemName + " is put together");
  }

  /** A label on one line. If the text is too long, it ends with "…" and a tooltip shows it. */
  static Label label(String text, String... cssClasses) {
    Label label = new Label(text);
    label.setXalign(0);
    label.setEllipsize(EllipsizeMode.END);
    label.setTooltipText(text);
    for (String cssClass : cssClasses) {
      label.addCssClass(cssClass);
    }
    return label;
  }

  /** A label that uses as many lines as the text needs. A long word also breaks. */
  static Label longLabel(String text, String... cssClasses) {
    Label label = label(text, cssClasses);
    label.setEllipsize(EllipsizeMode.NONE);
    label.setTooltipText(null);
    label.setWrap(true);
    label.setWrapMode(WrapMode.WORD_CHAR);
    return label;
  }
}
