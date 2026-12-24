package tech.overtondata.lantern.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.gnome.adw.Application;
import org.gnome.adw.ColorScheme;
import org.gnome.adw.StyleManager;
import org.gnome.gio.ApplicationFlags;
import org.gnome.glib.GLib;
import org.gnome.gsk.RenderNode;
import org.gnome.gtk.ScrolledWindow;
import org.gnome.gtk.Snapshot;
import org.gnome.gtk.WidgetPaintable;
import tech.overtondata.lantern.sample.SampleRunner;
import tech.overtondata.lantern.session.NameStore;
import tech.overtondata.lantern.session.SessionState;
import tech.overtondata.lantern.session.StorageSession;

/**
 * Opens the app on a saved sample instead of the storage of this computer.
 *
 * <p>Arguments: {@code <sample folder> [--unlock] [--dark] [--open] [--item <item ID>] [--height
 * <pixels>] [--scroll <pixels>]
 * [--name <place key>=<name>] [--screenshot <file.png>]}
 */
public final class SampleApp {
  private static final int SCREENSHOT_DELAY_MILLISECONDS = 900;
  private static final int RETRY_DELAY_MILLISECONDS = 30;

  private final List<String> arguments;

  private SampleApp(List<String> arguments) {
    this.arguments = arguments;
  }

  public static void main(String[] arguments) throws Exception {
    Screen.loadGLib();
    new SampleApp(List.of(arguments)).run();
  }

  private void run() throws Exception {
    NameStore nameStore =
        new NameStore(Files.createTempDirectory("lantern-sample").resolve("names.json"));
    if (arguments.contains("--name")) {
      String[] keyAndName = argumentAfter("--name").split("=", 2);
      nameStore.saveName(keyAndName[0], keyAndName[1]);
    }
    StorageSession storageSession =
        new StorageSession(
            new SampleRunner(Path.of(arguments.getFirst())), nameStore, Clock.systemDefaultZone());
    SessionState sessionState =
        (arguments.contains("--unlock") ? storageSession.unlock() : storageSession.refresh())
            .join();
    Application application =
        new Application(LanternApp.APPLICATION_ID + ".Sample", ApplicationFlags.NON_UNIQUE);
    application.onActivate(() -> open(application, storageSession, sessionState));
    application.run(null);
    storageSession.close();
  }

  private String argumentAfter(String option) {
    return arguments.get(arguments.indexOf(option) + 1);
  }

  private void open(
      Application application, StorageSession storageSession, SessionState sessionState) {
    Screen.loadCss();
    StyleManager.getDefault()
        .setColorScheme(
            arguments.contains("--dark") ? ColorScheme.FORCE_DARK : ColorScheme.FORCE_LIGHT);
    MainWindow mainWindow = new MainWindow(application, storageSession);
    if (arguments.contains("--height")) {
      mainWindow.window().setDefaultSize(940, Integer.parseInt(argumentAfter("--height")));
    }
    mainWindow.show(sessionState);
    if (arguments.contains("--open")) {
      mainWindow.openingPage().openAllGroups();
    }
    if (arguments.contains("--item")) {
      mainWindow.openItem(argumentAfter("--item"));
    }
    mainWindow.window().present();
    if (arguments.contains("--screenshot")) {
      if (arguments.contains("--scroll")) {
        GLib.timeoutAddOnce(
            SCREENSHOT_DELAY_MILLISECONDS / 2,
            () ->
                ((ScrolledWindow) mainWindow.openingPage().widget())
                    .getVadjustment()
                    .setValue(Integer.parseInt(argumentAfter("--scroll"))));
      }
      GLib.timeoutAddOnce(
          SCREENSHOT_DELAY_MILLISECONDS,
          () -> saveScreenshotAndQuit(application, mainWindow, argumentAfter("--screenshot")));
    }
  }

  /** While a part of the window still moves, GTK has no picture. Then this method tries again. */
  private static void saveScreenshotAndQuit(
      Application application, MainWindow mainWindow, String pngFile) {
    WidgetPaintable windowPicture = new WidgetPaintable(mainWindow.window());
    Snapshot snapshot = new Snapshot();
    windowPicture.snapshot(
        snapshot, mainWindow.window().getWidth(), mainWindow.window().getHeight());
    RenderNode renderNode = snapshot.toNode();
    if (renderNode == null) {
      GLib.timeoutAddOnce(
          RETRY_DELAY_MILLISECONDS,
          () -> saveScreenshotAndQuit(application, mainWindow, pngFile));
      return;
    }
    mainWindow.window().getRenderer().renderTexture(renderNode, null).saveToPng(pngFile);
    application.quit();
  }
}
