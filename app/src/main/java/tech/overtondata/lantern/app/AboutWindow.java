package tech.overtondata.lantern.app;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;
import org.gnome.adw.AboutDialog;
import org.gnome.gdk.Display;
import org.gnome.gtk.IconTheme;
import org.gnome.gtk.License;
import org.gnome.gtk.Widget;

/** The dialog "About Lantern Storage". */
final class AboutWindow {
  private static final String PROJECT_PAGE = "https://github.com/mamboking/lantern-storage-tools";

  private AboutWindow() {}

  static void open(Widget parent) {
    AboutDialog dialog = new AboutDialog();
    dialog.setApplicationName("Lantern Storage");
    // Only the Flatpak installs the icon.
    if (IconTheme.getForDisplay(Display.getDefault()).hasIcon(LanternApp.APPLICATION_ID)) {
      dialog.setApplicationIcon(LanternApp.APPLICATION_ID);
    }
    dialog.setVersion(version());
    dialog.setDeveloperName("Kevin Hostelley");
    dialog.setComments("Shows how your storage is built and how full it is.");
    dialog.setWebsite(PROJECT_PAGE);
    dialog.setIssueUrl(PROJECT_PAGE + "/issues");
    dialog.setCopyright("Copyright 2026 Kevin Hostelley");
    dialog.setLicenseType(License.APACHE_2_0);
    dialog.addLegalSection("Java-GI", null, License.LGPL_2_1_ONLY, null);
    dialog.addLegalSection("Jackson", null, License.APACHE_2_0, null);
    dialog.present(parent);
  }

  /** Maven writes the version of the project into this file. */
  private static String version() {
    try (InputStream propertiesFile = AboutWindow.class.getResourceAsStream("app.properties")) {
      Properties properties = new Properties();
      properties.load(propertiesFile);
      return properties.getProperty("version");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
