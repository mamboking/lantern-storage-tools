package tech.overtondata.lantern.app;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import org.gnome.adw.AlertDialog;
import org.gnome.adw.Application;
import org.gnome.adw.ApplicationWindow;
import org.gnome.adw.Banner;
import org.gnome.adw.Breakpoint;
import org.gnome.adw.BreakpointCondition;
import org.gnome.adw.BreakpointConditionLengthType;
import org.gnome.adw.LengthUnit;
import org.gnome.adw.NavigationPage;
import org.gnome.adw.NavigationView;
import org.gnome.adw.Toast;
import org.gnome.adw.ToastOverlay;
import org.gnome.adw.ToolbarView;
import org.gnome.gio.SimpleAction;
import org.gnome.gtk.Box;
import org.gnome.gtk.Label;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.command.HostAccessException;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.session.Preferences;
import tech.overtondata.lantern.session.SessionState;
import tech.overtondata.lantern.session.StorageSession;
import tech.overtondata.lantern.session.UnlockOutcome;
import tech.overtondata.lantern.view.ItemPage;
import tech.overtondata.lantern.view.StorageView;

/** The window with all pages. It asks the session for the picture and shows each answer. */
final class MainWindow {
  private static final String OPENING_TITLE = "Storage";
  /** The header with icons fits in this width at each zoom. */
  private static final int SMALLEST_WIDTH = 440;
  private static final int SMALLEST_HEIGHT = 300;
  private static final int HEADER_ICONS_WIDTH = 370;
  private static final int HEADER_TEXT_WIDTH = 270;
  private static final Duration RECENT = Duration.ofSeconds(5);

  private final StorageSession storageSession;
  private final Appearance appearance;
  private final ApplicationWindow window;
  private final ToastOverlay toastOverlay = new ToastOverlay();
  private final NavigationView navigationView = new NavigationView();
  private final NavigationPage openingNavigationPage;
  private final OpeningPage openingPage;
  private final PreferencesWindow preferencesWindow;
  private final HeaderControls openingControls =
      new HeaderControls(OPENING_TITLE, this::refresh, this::unlock);
  private final Banner problemBanner = new Banner("");
  private final Label readAtLabel = Screen.label("", "caption", "dim-label");
  private final List<ItemPageView> openPages = new ArrayList<>();
  private Optional<SessionState> shownState = Optional.empty();
  private boolean promptOpen;
  private final Breakpoint narrowBreakpoint;
  private boolean narrow;
  /** The target of a jump that waits until the opening page is visible again. */
  private Optional<String> itemIdAfterReturn = Optional.empty();

  MainWindow(Application application, StorageSession storageSession, Appearance appearance) {
    this.storageSession = storageSession;
    this.appearance = appearance;
    preferencesWindow = new PreferencesWindow(appearance);
    openingPage = new OpeningPage(this::openItem, appearance);
    problemBanner.setUseMarkup(false);
    problemBanner.setButtonLabel("Show");
    problemBanner.onButtonClicked(this::showProblems);
    readAtLabel.setXalign(0.5f);
    readAtLabel.setMarginBottom(6);
    readAtLabel.setMarginTop(6);
    readAtLabel.setVisible(false);

    Box content = new Box(Orientation.VERTICAL, 0);
    openingPage.widget().setVexpand(true);
    content.append(openingPage.widget());
    content.append(readAtLabel);
    ToolbarView toolbarView = new ToolbarView();
    toolbarView.addTopBar(openingControls.headerBar());
    toolbarView.addTopBar(problemBanner);
    toolbarView.setContent(content);
    openingNavigationPage = new NavigationPage(toolbarView, OPENING_TITLE);
    openingNavigationPage.onShown(this::jumpAfterReturn);
    navigationView.add(openingNavigationPage);
    navigationView.onPopped(
        poppedPage -> openPages.removeIf(openPage -> openPage.page().equals(poppedPage)));
    toastOverlay.setChild(navigationView);

    window = new ApplicationWindow(application);
    window.setTitle("Lantern Storage");
    window.setDefaultSize(940, 760);
    window.setContent(toastOverlay);
    window.setSizeRequest(SMALLEST_WIDTH, SMALLEST_HEIGHT);
    narrowBreakpoint = new Breakpoint(narrowCondition());
    narrowBreakpoint.onApply(() -> setNarrow(true));
    narrowBreakpoint.onUnapply(() -> setNarrow(false));
    window.addBreakpoint(narrowBreakpoint);
    window.onNotify("is-active", property -> refreshAfterFocus());
    addAction(application, "refresh", this::refresh, "<Control>r", "F5");
    addAction(
        application, "preferences", () -> preferencesWindow.open(window), "<Control>comma");
    addAction(application, "about", () -> AboutWindow.open(window));
    addAction(
        application,
        "zoom-in",
        () -> appearance.setZoom(appearance.preferences().zoom().larger()),
        "<Control>plus",
        "<Control>equal",
        "<Control>KP_Add");
    addAction(
        application,
        "zoom-out",
        () -> appearance.setZoom(appearance.preferences().zoom().smaller()),
        "<Control>minus",
        "<Control>KP_Subtract");
    addAction(
        application,
        "zoom-reset",
        () -> appearance.setZoom(Preferences.DEFAULT.zoom()),
        "<Control>0",
        "<Control>KP_0");
    appearance.onZoomChange(this::applyZoom);
    appearance.onZoomChange(preferencesWindow::applyZoom);
    appearance.onChange(preferencesWindow::showChoices);
    appearance.onSaveFailed(
        failure ->
            showToastWithText("The app could not save the preferences.", failure.toString()));
  }

  private void addAction(
      Application application, String name, Runnable activate, String... shortcuts) {
    SimpleAction action = new SimpleAction(name, null);
    action.onActivate(parameter -> activate.run());
    window.addAction(action);
    application.setAccelsForAction("win." + name, shortcuts);
  }

  void present() {
    window.present();
    refresh();
  }

  ApplicationWindow window() {
    return window;
  }

  PreferencesWindow preferencesWindow() {
    return preferencesWindow;
  }

  OpeningPage openingPage() {
    return openingPage;
  }

  /** In a narrow window, the buttons of the header show icons, because their text does not fit. */
  private BreakpointCondition narrowCondition() {
    return BreakpointCondition.length(
        BreakpointConditionLengthType.MAX_WIDTH,
        HEADER_ICONS_WIDTH + appearance.scaled(HEADER_TEXT_WIDTH),
        LengthUnit.SP);
  }

  private void setNarrow(boolean narrow) {
    this.narrow = narrow;
    openingControls.setNarrow(narrow);
    openPages.forEach(openPage -> openPage.setNarrow(narrow));
  }

  private void applyZoom() {
    narrowBreakpoint.setCondition(narrowCondition());
    openingPage.applyZoom();
    openPages.forEach(ItemPageView::applyZoom);
  }

  private void refresh() {
    showWhenReady(storageSession.refresh());
  }

  /** The password prompt moves the focus too, so the app does not read again because of it. */
  private void refreshAfterFocus() {
    if (window.isActive() && !promptOpen && shownState.isPresent()) {
      showWhenReady(storageSession.refreshIfOlderThan(RECENT));
    }
  }

  void unlock() {
    if (promptOpen) {
      return;
    }
    promptOpen = true;
    toastOverlay.dismissAll();
    showControls();
    storageSession
        .unlock()
        .whenComplete(
            (sessionState, failure) ->
                Screen.onMainThread(
                    () -> {
                      promptOpen = false;
                      showAnswer(sessionState, failure);
                      showControls();
                      if (failure == null
                          && sessionState.unlockOutcome()
                              instanceof UnlockOutcome.Failed(String errorText)) {
                        showToastWithText("The app could not unlock the details.", errorText);
                      }
                    }));
  }

  private void showWhenReady(CompletableFuture<SessionState> answer) {
    answer.whenComplete(
        (sessionState, failure) ->
            Screen.onMainThread(() -> showAnswer(sessionState, failure)));
  }

  private void showAnswer(SessionState sessionState, Throwable failure) {
    if (failure == null) {
      show(sessionState);
      return;
    }
    Throwable cause = failure instanceof CompletionException ? failure.getCause() : failure;
    if (cause instanceof HostAccessException) {
      toastOverlay.setChild(MessagePage.missingAccess(this::refresh));
    } else {
      cause.printStackTrace();
      showToastWithText("Something in the app went wrong.", cause.toString());
    }
  }

  void show(SessionState sessionState) {
    boolean firstPicture = shownState.isEmpty();
    shownState = Optional.of(sessionState);
    StorageView storageView = sessionState.storageView();
    if (storageView.groups().isEmpty() && !storageView.problems().isEmpty()) {
      toastOverlay.setChild(MessagePage.noStorage(storageView.problems(), this::refresh));
      return;
    }
    toastOverlay.setChild(navigationView);
    openingPage.show(storageView);
    showProblemBanner(storageView.problems());
    String readAtText = HeaderControls.readAtText(sessionState);
    readAtLabel.setText(readAtText);
    readAtLabel.setVisible(!readAtText.isEmpty());
    showOpenPages(storageView);
    showControls();
    if (firstPicture) {
      printStartTime();
    }
  }

  private void showControls() {
    shownState.ifPresent(
        sessionState -> {
          openingControls.show(sessionState, promptOpen);
          openPages.forEach(
              openPage -> openPage.headerControls().show(sessionState, promptOpen));
        });
  }

  private void showOpenPages(StorageView storageView) {
    for (ItemPageView openPage : openPages) {
      ItemPage newPage = storageView.pagesMap().get(openPage.itemId());
      if (newPage == null) {
        navigationView.popToPage(openingNavigationPage);
        openPages.clear();
        showToast(new Toast("This item is no longer there."));
        return;
      }
      openPage.show(newPage, storageView.groupOf(openPage.itemId()).isPresent());
    }
  }

  void openItem(String itemId) {
    openingPage.cancelJump();
    itemIdAfterReturn = Optional.empty();
    StorageView storageView = shownState.orElseThrow().storageView();
    ItemPage itemPage = storageView.pagesMap().get(itemId);
    ItemPageView itemPageView =
        new ItemPageView(
            itemPage,
            storageView.groupOf(itemId).isPresent(),
            this::openItem,
            this::askForName,
            this::jumpFromPage,
            new HeaderControls(itemPage.title(), this::refresh, this::unlock),
            appearance);
    itemPageView.setNarrow(narrow);
    openPages.add(itemPageView);
    showControls();
    navigationView.push(itemPageView.page());
  }

  /** Without animations, the opening page is shown before popToPage returns. */
  private void jumpFromPage(String itemId) {
    itemIdAfterReturn = Optional.of(itemId);
    navigationView.popToPage(openingNavigationPage);
    openPages.clear();
  }

  private void jumpAfterReturn() {
    Optional<String> itemId = itemIdAfterReturn;
    itemIdAfterReturn = Optional.empty();
    itemId.ifPresent(openingPage::jumpTo);
  }

  /** The details pages from the first to the visible one. */
  List<ItemPageView> openPages() {
    return openPages;
  }

  private void askForName(ItemPage itemPage) {
    Consumer<String> rename =
        newName ->
            storageSession
                .rename(itemPage.placeKey(), newName)
                .whenComplete(
                    (sessionState, failure) ->
                        Screen.onMainThread(
                            () -> {
                              if (failure == null) {
                                show(sessionState);
                              } else {
                                showToastWithText(
                                    "The app could not save the name.", failure.toString());
                              }
                            }));
    RenameDialog.open(window, itemPage.title(), rename);
  }

  private void showProblemBanner(List<Problem> problems) {
    if (!problems.isEmpty()) {
      int moreCount = problems.size() - 1;
      problemBanner.setTitle(
          problems.getFirst().message() + (moreCount == 0 ? "" : " And " + moreCount + " more."));
    }
    problemBanner.setRevealed(!problems.isEmpty());
  }

  private void showProblems() {
    List<Problem> problems = shownState.orElseThrow().storageView().problems();
    String problemsText =
        String.join(
            "\n\n",
            problems.stream()
                .map(problem -> (problem.message() + "\n" + problem.errorText()).strip())
                .toList());
    showText("What the app could not read", problemsText);
  }

  private void showToastWithText(String message, String errorText) {
    Toast toast = new Toast(message);
    if (!errorText.isBlank()) {
      toast.setButtonLabel("Show");
      toast.onButtonClicked(() -> showText(message, errorText.strip()));
    }
    showToast(toast);
  }

  private void showToast(Toast toast) {
    toast.setUseMarkup(false);
    toastOverlay.addToast(toast);
  }

  private void showText(String heading, String text) {
    AlertDialog dialog = new AlertDialog(heading, text);
    dialog.addResponse("close", "Close");
    dialog.setCloseResponse("close");
    dialog.present((Widget) window);
  }

  /** The variable LANTERN_TIMING=1 prints how long the first picture took. */
  private static void printStartTime() {
    if ("1".equals(System.getenv("LANTERN_TIMING"))) {
      ProcessHandle.current()
          .info()
          .startInstant()
          .ifPresent(
              startInstant ->
                  System.err.println(
                      "First picture after "
                          + Duration.between(startInstant, Instant.now()).toMillis()
                          + " ms"));
    }
  }
}
