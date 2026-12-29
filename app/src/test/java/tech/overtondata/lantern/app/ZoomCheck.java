package tech.overtondata.lantern.app;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import org.gnome.adw.AboutDialog;
import org.gnome.adw.Application;
import org.gnome.adw.HeaderBar;
import org.gnome.adw.StyleManager;
import org.gnome.gio.ApplicationFlags;
import org.gnome.graphene.Point;
import org.gnome.gtk.Button;
import org.gnome.gtk.Label;
import org.gnome.gtk.ScrolledWindow;
import org.gnome.gtk.Settings;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.sample.SampleRunner;
import tech.overtondata.lantern.session.NameStore;
import tech.overtondata.lantern.session.PreferenceStore;
import tech.overtondata.lantern.session.Preferences;
import tech.overtondata.lantern.session.SessionState;
import tech.overtondata.lantern.session.StorageSession;
import tech.overtondata.lantern.session.Theme;
import tech.overtondata.lantern.session.Zoom;

/** Changes the zoom and the theme of the real window. Ends with code 1 after a failure. */
public final class ZoomCheck {
  private static final int WAIT = 1500;
  private static final int DIALOG_LIMIT = 8000;

  private final ScreenCheck screenCheck = new ScreenCheck();
  private final StorageSession storageSession;
  private final SessionState sessionState;
  private final Path preferencesFile;
  private final Path normalFile;
  private Appearance appearance;
  private MainWindow mainWindow;
  private int nameHeight;
  private int windowWidth;
  private double scrollPosition;

  private ZoomCheck() throws IOException {
    Path folder = Files.createTempDirectory("lantern-zoom");
    preferencesFile = folder.resolve("preferences.json");
    normalFile = Files.writeString(folder.resolve("normal-file"), "");
    storageSession =
        new StorageSession(
            new SampleRunner(Path.of("samples/virtual-machine")),
            new NameStore(folder.resolve("names.json")),
            Clock.systemDefaultZone());
    sessionState = storageSession.unlock().join();
  }

  public static void main(String[] arguments) throws IOException {
    Screen.loadGLib();
    System.exit(new ZoomCheck().run());
  }

  private int run() {
    Application application =
        new Application(LanternApp.APPLICATION_ID + ".Check", ApplicationFlags.NON_UNIQUE);
    application.onActivate(() -> screenCheck.open(application, () -> open(application)));
    application.run(null);
    storageSession.close();
    return screenCheck.exitCode();
  }

  private void open(Application application) {
    Screen.loadCss();
    appearance = new Appearance(new PreferenceStore(preferencesFile));
    mainWindow = new MainWindow(application, storageSession, appearance);
    mainWindow.window().setDefaultSize(500, 700);
    mainWindow.show(sessionState);
    mainWindow.openingPage().openAllGroups();
    mainWindow.window().present();
    addSteps();
    screenCheck.start(application::quit);
  }

  private void addSteps() {
    screenCheck.after(WAIT, this::checkDefaultSize);
    screenCheck.after(0, this::scrollToABox);
    screenCheck.after(WAIT, () -> scrollPosition = pageScroll().getVadjustment().getValue());
    screenCheck.after(0, () -> appearance.setZoom(Zoom.PERCENT_90));
    screenCheck.after(WAIT, this::checkScrollAndFocus);
    screenCheck.after(0, () -> appearance.setZoom(Zoom.PERCENT_200));
    screenCheck.after(
        WAIT,
        () -> {
          screenCheck.checkNear(
              "2. the text is twice as high", 2 * nameHeight, currentNameHeight(), 2);
          checkWindowWidth("3. the window keeps its width at 200%");
        });
    screenCheck.after(
        0, () -> Settings.getDefault().setProperty("gtk-xft-dpi", 196608));
    screenCheck.after(
        WAIT,
        () -> {
          screenCheck.checkNear(
              "4. the zoom multiplies the text size of the desktop",
              4 * nameHeight,
              currentNameHeight(),
              4);
          checkWindowWidth("4. the window keeps its width with large desktop text");
        });
    screenCheck.after(0, () -> Settings.getDefault().setProperty("gtk-xft-dpi", 98304));
    screenCheck.after(
        0,
        () -> mainWindow.openItem(sessionState.storageView().places().getFirst().itemId()));
    screenCheck.after(
        WAIT,
        () -> {
          checkWindowWidth("3. the window keeps its width with a details page");
          checkHeaderButtons();
        });
    screenCheck.after(0, () -> appearance.setTheme(Theme.LIGHT));
    screenCheck.after(
        WAIT, () -> screenCheck.check("5. light theme", !StyleManager.getDefault().getDark()));
    screenCheck.after(0, () -> appearance.setTheme(Theme.DARK));
    screenCheck.after(
        WAIT,
        () -> {
          screenCheck.check("5. dark theme", StyleManager.getDefault().getDark());
          screenCheck.check(
              "6. the choices stay after a restart",
              new PreferenceStore(preferencesFile)
                  .read()
                  .equals(new Preferences(Theme.DARK, Zoom.PERCENT_200)));
        });
    screenCheck.after(0, this::checkShortcuts);
    screenCheck.after(0, () -> activate("win.about"));
    screenCheck.after(WAIT, this::checkAboutDialog);
    screenCheck.after(WAIT, () -> activate("win.preferences"));
    screenCheck.after(WAIT, this::checkPreferencesWindow);
    screenCheck.waitFor(
        "the zoom row is visible after a change", DIALOG_LIMIT, this::zoomRowIsVisible);
    screenCheck.after(0, this::checkFailedSave);
    screenCheck.after(WAIT, this::checkTextAfterFailedSave);
  }

  private void checkDefaultSize() {
    boolean smallText =
        ScreenCheck.widgetsOf(Label.class, mainWindow.openingPage().widget()).stream()
            .anyMatch(
                label -> label.hasCssClass("caption") || label.hasCssClass("caption-heading"));
    screenCheck.check("1. the opening page has no small text", !smallText);
    nameHeight = currentNameHeight();
    windowWidth = mainWindow.window().getWidth();
  }

  private void scrollToABox() {
    ScreenCheck.widgetsOf(Button.class, pageScroll()).stream()
        .filter(button -> button.hasCssClass("map-box"))
        .skip(12)
        .findFirst()
        .orElseThrow()
        .grabFocus();
  }

  private void checkScrollAndFocus() {
    screenCheck.checkNear(
        "the scroll position stays after a zoom",
        scrollPosition,
        pageScroll().getVadjustment().getValue(),
        120);
    screenCheck.check(
        "the focus stays after a zoom",
        mainWindow.window().getFocus() instanceof Button button && button.hasCssClass("map-box"));
  }

  private void activate(String actionName) {
    mainWindow.window().activateActionVariant(actionName, null);
  }

  private void checkZoom(String point, Zoom zoom) {
    screenCheck.check(point, appearance.preferences().zoom() == zoom);
  }

  private void checkShortcuts() {
    appearance.setZoom(Zoom.PERCENT_200);
    activate("win.zoom-in");
    checkZoom("9. the largest step stays", Zoom.PERCENT_200);
    appearance.setZoom(Zoom.PERCENT_100);
    activate("win.zoom-in");
    checkZoom("8. one step larger", Zoom.PERCENT_110);
    activate("win.zoom-out");
    activate("win.zoom-out");
    checkZoom("8. two steps smaller", Zoom.PERCENT_90);
    activate("win.zoom-reset");
    checkZoom("8. back to 100%", Zoom.PERCENT_100);
  }

  private void checkAboutDialog() {
    if (mainWindow.window().getVisibleDialog() instanceof AboutDialog aboutDialog) {
      screenCheck.check(
          "the about dialog shows the version: " + aboutDialog.getVersion(),
          aboutDialog.getVersion().matches("\\d+\\.\\d+\\.\\d+"));
      aboutDialog.close();
    } else {
      screenCheck.check("the about dialog is open", false);
    }
  }

  private void checkPreferencesWindow() {
    PreferencesWindow preferencesWindow = mainWindow.preferencesWindow();
    activate("win.zoom-in");
    screenCheck.check(
        "10. the open dialog shows the new zoom",
        preferencesWindow.zoomRow().getSelected() == Zoom.PERCENT_110.ordinal());
    preferencesWindow.zoomRow().setSelected(7);
    checkZoom("11. the row changes the zoom", Zoom.PERCENT_200);
    appearance.setTheme(Theme.SYSTEM);
    preferencesWindow.themeRow().setSelected(2);
    screenCheck.check(
        "11. the row changes the theme", appearance.preferences().theme() == Theme.DARK);
  }

  /** The zoom changed from 100% to 200% while the dialog was open. */
  private boolean zoomRowIsVisible() {
    Widget zoomRow = mainWindow.preferencesWindow().zoomRow();
    Widget rowsScroll = zoomRow.getAncestor(ScrolledWindow.getType());
    Point corner = new Point(0, 0);
    // At 200%, the row is higher than 100 pixels. Before the change has its effect, it is lower.
    return zoomRow.getHeight() > 100
        && zoomRow.computePoint(rowsScroll, new Point(0, 0), corner)
        && corner.readY() + zoomRow.getHeight() <= rowsScroll.getHeight();
  }

  /** No button in the header shows only a part of its text. */
  private void checkHeaderButtons() {
    boolean cutText =
        ScreenCheck.widgetsOf(HeaderBar.class, mainWindow.openPages().getLast().page()).stream()
            .flatMap(headerBar -> ScreenCheck.widgetsOf(Button.class, headerBar).stream())
            .flatMap(button -> ScreenCheck.widgetsOf(Label.class, button).stream())
            .anyMatch(label -> label.getMapped() && label.getLayout().isEllipsized());
    screenCheck.check("the header cuts no button text", !cutText);
  }

  private void checkFailedSave() {
    Appearance failingAppearance =
        new Appearance(new PreferenceStore(normalFile.resolve("preferences.json")));
    AtomicInteger reportCount = new AtomicInteger();
    failingAppearance.onSaveFailed(failure -> reportCount.incrementAndGet());
    failingAppearance.setZoom(Zoom.PERCENT_150);
    screenCheck.check("7. a failed save is reported once", reportCount.get() == 1);
    screenCheck.check(
        "7. the choice applies without a save",
        failingAppearance.preferences().zoom() == Zoom.PERCENT_150);
  }

  private void checkTextAfterFailedSave() {
    screenCheck.checkNear(
        "7. the text changes without a save", 1.5 * nameHeight, currentNameHeight(), 2);
  }

  private ScrolledWindow pageScroll() {
    return (ScrolledWindow) mainWindow.openingPage().widget();
  }

  private int currentNameHeight() {
    return ScreenCheck.naturalHeight(
        ScreenCheck.widgetsOf(Label.class, mainWindow.openingPage().widget()).stream()
            .filter(label -> label.hasCssClass("heading"))
            .findFirst()
            .orElseThrow());
  }

  private void checkWindowWidth(String point) {
    screenCheck.checkNear(point, windowWidth, mainWindow.window().getWidth(), 0);
  }
}
