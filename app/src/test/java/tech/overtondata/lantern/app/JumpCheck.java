package tech.overtondata.lantern.app;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.gnome.adw.Application;
import org.gnome.adw.NavigationView;
import org.gnome.gio.ApplicationFlags;
import org.gnome.graphene.Point;
import org.gnome.gtk.Button;
import org.gnome.gtk.DirectionType;
import org.gnome.gtk.EventControllerMotion;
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
import tech.overtondata.lantern.view.GroupLine;
import tech.overtondata.lantern.view.MapBox;
import tech.overtondata.lantern.view.PlaceTile;
import tech.overtondata.lantern.view.StorageView;

/**
 * Jumps to the map in the real window. Ends with code 1 after a failure.
 *
 * <p>Arguments: {@code <sample folder> --case <name> [--places <first>-<last>] [--zoom <percent>]
 * [--no-animations]}
 */
public final class JumpCheck {
  /** The invisible display draws one frame each second, so a jump takes seconds there. */
  private static final int JUMP_LIMIT = 9000;
  private static final int SETTLE = 1500;
  private static final int AFTER_JUMP = 4000;

  private final ScreenCheck screenCheck = new ScreenCheck();
  private final List<String> arguments;
  private final StorageView storageView;
  private final StorageSession storageSession;
  private final SessionState sessionState;
  private final PreferenceStore preferenceStore;
  private Appearance appearance;
  private MainWindow mainWindow;
  private double scrollPosition;

  private JumpCheck(List<String> arguments) throws Exception {
    this.arguments = arguments;
    Path folder = Files.createTempDirectory("lantern-jump");
    preferenceStore = new PreferenceStore(folder.resolve("preferences.json"));
    int zoomPercent =
        arguments.contains("--zoom") ? Integer.parseInt(argumentAfter("--zoom")) : 100;
    preferenceStore.save(new Preferences(Theme.LIGHT, Zoom.ofPercent(zoomPercent).orElseThrow()));
    storageSession =
        new StorageSession(
            new SampleRunner(Path.of(arguments.getFirst())),
            new NameStore(folder.resolve("names.json")),
            Clock.systemDefaultZone());
    sessionState = storageSession.unlock().join();
    storageView = sessionState.storageView();
  }

  public static void main(String[] arguments) throws Exception {
    Screen.loadGLib();
    System.exit(new JumpCheck(List.of(arguments)).run());
  }

  private String argumentAfter(String option) {
    return arguments.get(arguments.indexOf(option) + 1);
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
    if (arguments.contains("--no-animations")) {
      Settings.getDefault().setProperty("gtk-enable-animations", false);
    }
    String caseName = argumentAfter("--case");
    appearance = new Appearance(preferenceStore);
    mainWindow = new MainWindow(application, storageSession, appearance);
    if (caseName.endsWith("sideways")) {
      mainWindow.window().setDefaultSize(500, 700);
    }
    mainWindow.show(sessionState);
    mainWindow.window().present();
    screenCheck.after(1500, () -> {});
    switch (caseName) {
      case "offset" -> checkOffsets();
      case "every-place" -> jumpToEveryPlace();
      case "open-line" -> jumpIntoAnOpenLine();
      case "sideways" -> jumpSideways();
      case "refresh" -> refreshDuringAJump();
      case "closed-line" -> closeTheLineDuringAJump();
      case "details-page" -> openAPageDuringAJump();
      case "keyboard" -> useTheKeyboard();
      case "zoom-after-jump" -> zoomAfterAJump(lastPlace().itemId());
      case "zoom-sideways" -> zoomAfterAJump(lastBoxOfTheWidestMap().itemId());
      case "zoom-during-jump" -> zoomDuringAJump();
      case "pointer" -> movePointerOverTheBox();
      case "danger" -> jumpToADangerBox();
      case "from-page" -> jumpFromAPage();
      case "from-deep-page" -> jumpFromADeepPage();
      case "every-page" -> checkEveryPage();
      default -> throw new IllegalArgumentException(caseName);
    }
    screenCheck.start(application::quit);
  }

  private void checkOffsets() {
    screenCheck.checkNear("in the middle", 623, Jump.centeredOffset(1184, 30, 686, 1309), 0);
    screenCheck.checkNear("near the end", 623, Jump.centeredOffset(1270, 30, 686, 1309), 0);
    screenCheck.checkNear("near the start", 0, Jump.centeredOffset(10, 30, 686, 1309), 0);
    screenCheck.checkNear("content that fits", 0, Jump.centeredOffset(10, 30, 686, 400), 0);
    screenCheck.checkNear("a long box", 600, Jump.centeredOffset(600, 900, 500, 2000), 0);
  }

  private void jumpToEveryPlace() {
    List<PlaceTile> places = storageView.places();
    if (arguments.contains("--places")) {
      String[] range = argumentAfter("--places").split("-");
      places =
          places.subList(
              Integer.parseInt(range[0]),
              Math.min(Integer.parseInt(range[1]) + 1, places.size()));
    }
    for (PlaceTile place : places) {
      screenCheck.after(300, this::closeAllLines);
      screenCheck.after(300, () -> clickJump(place.itemId()));
      waitForJump(place.itemId());
    }
  }

  private void jumpIntoAnOpenLine() {
    String itemId = lastPlace().itemId();
    GroupLine group = storageView.groupOf(itemId).orElseThrow();
    GroupLine otherGroup =
        storageView.groups().stream().filter(line -> !line.equals(group)).findFirst().orElseThrow();
    screenCheck.after(
        0,
        () -> {
          page().groupRow(group.groupId()).setExpanded(true);
          page().groupRow(otherGroup.groupId()).setExpanded(true);
        });
    screenCheck.after(2500, () -> clickJump(itemId));
    waitForJump(itemId);
    screenCheck.after(
        0,
        () ->
            screenCheck.check(
                "the other line stays open", page().groupRow(otherGroup.groupId()).getExpanded()));
  }

  private void jumpSideways() {
    MapBox lastBox = lastBoxOfTheWidestMap();
    screenCheck.after(0, () -> page().jumpTo(lastBox.itemId()));
    waitForJump(lastBox.itemId());
    screenCheck.after(
        0,
        () ->
            screenCheck.check(
                "the map scrolled sideways",
                mapScroll(boxButton(lastBox.itemId())).getHadjustment().getValue() > 0));
  }

  private MapBox lastBoxOfTheWidestMap() {
    return boxes().max(Comparator.comparingInt(MapBox::column)).orElseThrow();
  }

  private Stream<MapBox> boxes() {
    return storageView.groups().stream()
        .flatMap(group -> group.rows().stream())
        .flatMap(row -> row.boxes().stream());
  }

  /** The box stays visible and keeps the focus in each zoom step, and after a large step. */
  private void zoomAfterAJump(String itemId) {
    screenCheck.after(0, () -> page().jumpTo(itemId));
    waitForJump(itemId);
    for (Zoom zoom : List.of(Zoom.PERCENT_110, Zoom.PERCENT_200, Zoom.PERCENT_80)) {
      screenCheck.after(0, () -> appearance.setZoom(zoom));
      screenCheck.after(
          AFTER_JUMP, () -> screenCheck.check("the box stays visible at " + zoom, jumpWorked(itemId)));
    }
  }

  private void zoomDuringAJump() {
    String itemId = lastPlace().itemId();
    screenCheck.after(0, () -> clickJump(itemId));
    screenCheck.after(100, () -> appearance.setZoom(Zoom.PERCENT_200));
    waitForJump(itemId);
  }

  private void movePointerOverTheBox() {
    String itemId = lastPlace().itemId();
    screenCheck.after(0, () -> clickJump(itemId));
    waitForJump(itemId);
    screenCheck.after(
        0,
        () -> {
          var controllers = boxButton(itemId).observeControllers();
          for (int index = 0; index < controllers.getNItems(); index++) {
            if (controllers.getItem(index) instanceof EventControllerMotion pointer
                && "connected boxes".equals(pointer.getName())) {
              pointer.emitEnter(1, 1);
              pointer.emitLeave();
            }
          }
          screenCheck.check(
              "the highlight stays with the focus", boxButton(itemId).hasCssClass("connected"));
        });
  }

  /** The warning must stay yellow, because its text is dark in both themes. */
  private void jumpToADangerBox() {
    String itemId = boxes().filter(MapBox::danger).findFirst().orElseThrow().itemId();
    screenCheck.after(0, () -> appearance.setTheme(Theme.DARK));
    screenCheck.after(0, () -> page().jumpTo(itemId));
    waitForJump(itemId);
    screenCheck.after(
        0,
        () ->
            screenCheck.check(
                "the highlighted warning is yellow",
                ScreenCheck.colorNearTheEdge(boxButton(itemId)).equals(new Color(0xf9e27d))));
  }

  private void refreshDuringAJump() {
    String itemId = lastPlace().itemId();
    Widget[] oldBox = new Widget[1];
    screenCheck.after(
        0,
        () -> {
          oldBox[0] = boxButton(itemId);
          clickJump(itemId);
        });
    screenCheck.after(100, () -> page().show(withAnotherName(storageView)));
    waitForJump(itemId);
    screenCheck.after(
        0,
        () -> screenCheck.check("the widgets are new", !boxButton(itemId).equals(oldBox[0])));
  }

  private static StorageView withAnotherName(StorageView view) {
    List<PlaceTile> places = new ArrayList<>(view.places());
    PlaceTile first = places.getFirst();
    places.set(
        0,
        new PlaceTile(
            first.itemId(),
            "Another name",
            first.mountPointsText(),
            first.usageBar(),
            first.usageText(),
            first.footer(),
            first.dangerText(),
            first.lockedText(),
            first.accessibleText()));
    return new StorageView(
        places,
        view.groups(),
        view.pagesMap(),
        view.canUnlock(),
        view.morePlacesText(),
        view.problems());
  }

  private void closeTheLineDuringAJump() {
    String itemId = lastPlace().itemId();
    String groupId = storageView.groupOf(itemId).orElseThrow().groupId();
    screenCheck.after(0, () -> clickJump(itemId));
    screenCheck.after(100, () -> page().groupRow(groupId).setExpanded(false));
    screenCheck.after(
        AFTER_JUMP,
        () -> {
          screenCheck.check("the line stays closed", !page().groupRow(groupId).getExpanded());
          screenCheck.check("the box has no focus", !hasFocus(boxButton(itemId)));
        });
    screenCheck.after(0, () -> page().groupRow(groupId).setExpanded(true));
    screenCheck.after(
        AFTER_JUMP,
        () -> screenCheck.check("the jump does not start again", !hasFocus(boxButton(itemId))));
  }

  private void openAPageDuringAJump() {
    String itemId = lastPlace().itemId();
    screenCheck.after(0, () -> clickJump(itemId));
    screenCheck.after(100, () -> mainWindow.openItem(itemId));
    screenCheck.after(AFTER_JUMP, () -> scrollPosition = pageScroll().getVadjustment().getValue());
    screenCheck.after(
        0,
        () ->
            ScreenCheck.widgetsOf(NavigationView.class, mainWindow.window()).getFirst().pop());
    screenCheck.after(
        AFTER_JUMP,
        () -> {
          screenCheck.checkNear(
              "the opening page does not scroll",
              scrollPosition,
              pageScroll().getVadjustment().getValue(),
              0);
          screenCheck.check("the box has no focus", !hasFocus(boxButton(itemId)));
        });
  }

  private void useTheKeyboard() {
    String firstId = storageView.places().get(0).itemId();
    String secondId = storageView.places().get(1).itemId();
    screenCheck.after(0, () -> page().button("place " + firstId).grabFocus());
    screenCheck.after(0, () -> mainWindow.window().childFocus(DirectionType.TAB_FORWARD));
    screenCheck.after(
        0,
        () -> {
          screenCheck.check(
              "Tab goes to the jump button", hasFocus(page().button("jump " + firstId)));
          screenCheck.check(
              "the page remembers the jump button",
              page().focusedKey().equals(Optional.of("jump " + firstId)));
        });
    screenCheck.after(0, () -> mainWindow.window().childFocus(DirectionType.TAB_FORWARD));
    screenCheck.after(
        0,
        () ->
            screenCheck.check(
                "Tab goes to the next tile", hasFocus(page().button("place " + secondId))));
    screenCheck.after(0, () -> mainWindow.window().childFocus(DirectionType.TAB_BACKWARD));
    screenCheck.after(
        0,
        () ->
            screenCheck.check(
                "Shift and Tab goes back to the jump button",
                hasFocus(page().button("jump " + firstId))));
    screenCheck.after(0, () -> mainWindow.window().childFocus(DirectionType.TAB_BACKWARD));
    screenCheck.after(
        0,
        () ->
            screenCheck.check(
                "Shift and Tab goes back to the tile",
                hasFocus(page().button("place " + firstId))));
    // The tile must keep its buttons after Java frees unused objects.
    screenCheck.after(0, System::gc);
    screenCheck.after(1000, System::gc);
    screenCheck.after(500, () -> mainWindow.window().childFocus(DirectionType.TAB_FORWARD));
    screenCheck.after(
        0,
        () ->
            screenCheck.check(
                "Tab still works after a garbage collection",
                hasFocus(page().button("jump " + firstId))));
    screenCheck.after(
        0,
        () -> {
          page().button("place " + firstId).grabFocus();
          mainWindow.window().childFocus(DirectionType.RIGHT);
          screenCheck.check(
              "the arrow key leaves the tile", !hasFocus(page().button("place " + firstId)));
        });
  }

  private void jumpFromAPage() {
    String itemId = lastPlace().itemId();
    screenCheck.after(0, () -> mainWindow.openItem(itemId));
    jumpFromLastPage(itemId);
  }

  private void jumpFromADeepPage() {
    String placeId = storageView.places().getFirst().itemId();
    String diskId =
        storageView.groupOf(placeId).orElseThrow().rows().getLast().boxes().getLast().itemId();
    screenCheck.after(0, () -> mainWindow.openItem(placeId));
    screenCheck.after(1500, () -> mainWindow.openItem(diskId));
    jumpFromLastPage(diskId);
  }

  private void jumpFromLastPage(String itemId) {
    screenCheck.after(
        1500, () -> mainWindow.openPages().getLast().jumpButton().emitClicked());
    waitForJump(itemId);
    screenCheck.after(
        0,
        () -> {
          screenCheck.check("no page is open", mainWindow.openPages().isEmpty());
          screenCheck.check(
              "the opening page is visible",
              ScreenCheck.widgetsOf(NavigationView.class, mainWindow.window())
                  .getFirst()
                  .getVisiblePage()
                  .getTitle()
                  .equals("Storage"));
        });
  }

  private void checkEveryPage() {
    for (String itemId : storageView.pagesMap().keySet()) {
      screenCheck.after(
          0,
          () -> {
            mainWindow.openItem(itemId);
            screenCheck.check(
                "the button exists only with a box: " + itemId,
                mainWindow.openPages().getLast().jumpButton().getVisible()
                    == storageView.groupOf(itemId).isPresent());
          });
    }
  }

  private OpeningPage page() {
    return mainWindow.openingPage();
  }

  private ScrolledWindow pageScroll() {
    return (ScrolledWindow) page().widget();
  }

  private PlaceTile lastPlace() {
    return storageView.places().getLast();
  }

  private Button boxButton(String itemId) {
    return page().button("box " + itemId);
  }

  private static ScrolledWindow mapScroll(Widget box) {
    return (ScrolledWindow) box.getAncestor(ScrolledWindow.getType());
  }

  private boolean hasFocus(Widget widget) {
    return widget.equals(mainWindow.window().getFocus());
  }

  private void clickJump(String itemId) {
    page().button("jump " + itemId).emitClicked();
  }

  private void closeAllLines() {
    storageView.groups().forEach(group -> page().groupRow(group.groupId()).setExpanded(false));
  }

  private void waitForJump(String itemId) {
    screenCheck.waitFor("jump to " + itemId, JUMP_LIMIT, () -> jumpWorked(itemId));
    screenCheck.after(
        SETTLE,
        () -> screenCheck.check("the view stays at " + itemId, jumpWorked(itemId)));
  }

  /** The line is open, and the box is visible, has the focus and is highlighted. */
  private boolean jumpWorked(String itemId) {
    Button box = boxButton(itemId);
    ScrolledWindow mapScroll = mapScroll(box);
    Point pagePoint = new Point(0, 0);
    Point mapPoint = new Point(0, 0);
    return page().groupRow(storageView.groupOf(itemId).orElseThrow().groupId()).getExpanded()
        && hasFocus(box)
        && box.hasCssClass("connected")
        && box.computePoint(pageScroll(), new Point(0, 0), pagePoint)
        && pagePoint.readY() >= 0
        && pagePoint.readY() + box.getHeight() <= pageScroll().getHeight()
        && box.computePoint(mapScroll, new Point(0, 0), mapPoint)
        && mapPoint.readX() >= 0
        && (mapPoint.readX() < 40
            || mapPoint.readX() + box.getWidth() <= mapScroll.getWidth());
  }
}
