package tech.overtondata.lantern.app;

import java.time.Clock;
import org.gnome.adw.Application;
import org.gnome.gio.ApplicationFlags;
import tech.overtondata.lantern.command.HostCommandRunner;
import tech.overtondata.lantern.command.RootPrompt;
import tech.overtondata.lantern.command.StorageAccess;
import tech.overtondata.lantern.session.NameStore;
import tech.overtondata.lantern.session.PreferenceStore;
import tech.overtondata.lantern.session.StorageSession;

/** Starts the app on the storage of this computer. */
public final class LanternApp {
  static final String APPLICATION_ID = "tech.overtondata.LanternStorage";

  private MainWindow mainWindow;

  private LanternApp() {}

  public static void main(String[] arguments) {
    Screen.loadGLib();
    System.exit(new LanternApp().run(arguments));
  }

  private int run(String[] arguments) {
    Application application = new Application(APPLICATION_ID, ApplicationFlags.DEFAULT_FLAGS);
    // GTK does not exist before this signal. An earlier widget crashes the whole process.
    application.onActivate(() -> activate(application));
    return application.run(arguments);
  }

  private void activate(Application application) {
    if (mainWindow != null) {
      mainWindow.window().present();
      return;
    }
    Screen.loadCss();
    StorageSession storageSession =
        new StorageSession(
            new HostCommandRunner(StorageAccess.READ_ONLY, RootPrompt.PKEXEC),
            NameStore.inDataFolder(),
            Clock.systemDefaultZone());
    mainWindow = new MainWindow(
            application,
            storageSession,
            new Appearance(PreferenceStore.inConfigurationFolder()));
    mainWindow.present();
  }
}
