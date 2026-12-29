package tech.overtondata.lantern.app;

import org.gnome.adw.HeaderBar;
import org.gnome.gio.Menu;
import org.gnome.gtk.Button;
import org.gnome.gtk.Label;
import org.gnome.gtk.MenuButton;
import tech.overtondata.lantern.session.SessionState;

/** The buttons "Refresh" and "Unlock details", and the menu. Each page has its own set. */
final class HeaderControls {
  private final HeaderBar headerBar = new HeaderBar();
  /** The title of GNOME has a smallest width, and makes a narrow window wider at a large zoom. */
  private final Label titleLabel = Screen.label("", "title");
  private final HeaderButton unlockButton;

  HeaderControls(String title, Runnable refresh, Runnable unlock) {
    setTitle(title);
    headerBar.setTitleWidget(titleLabel);
    Button refreshButton = Button.fromIconName("view-refresh-symbolic");
    refreshButton.setTooltipText("Refresh");
    Screen.describe(refreshButton, "Refresh");
    refreshButton.onClicked(refresh::run);
    unlockButton = new HeaderButton("Unlock details", "dialog-password-symbolic", unlock);
    unlockButton.button().setVisible(false);
    headerBar.packEnd(menuButton());
    headerBar.packEnd(unlockButton.button());
    headerBar.packEnd(refreshButton);
  }

  void setTitle(String title) {
    titleLabel.setText(title);
    titleLabel.setTooltipText(title);
  }

  void setNarrow(boolean narrow) {
    unlockButton.setNarrow(narrow);
  }

  static MenuButton menuButton() {
    Menu menu = new Menu();
    menu.append("Preferences", "win.preferences");
    menu.append("About Lantern Storage", "win.about");
    MenuButton menuButton = new MenuButton();
    menuButton.setIconName("open-menu-symbolic");
    menuButton.setMenuModel(menu);
    menuButton.setTooltipText("Main menu");
    Screen.describe(menuButton, "Main menu");
    return menuButton;
  }

  HeaderBar headerBar() {
    return headerBar;
  }

  void show(SessionState sessionState, boolean promptOpen) {
    unlockButton.button().setVisible(sessionState.storageView().canUnlock());
    unlockButton.button().setSensitive(!promptOpen);
    if (sessionState.unlockedAt().isPresent()) {
      unlockButton.setText("Read again");
      unlockButton
          .button()
          .setTooltipText(
              "Read again. " + readAtText(sessionState) + ". Reading again asks for the password.");
    }
  }

  /** For example "Read at 14:02". Empty while the details are locked. */
  static String readAtText(SessionState sessionState) {
    return sessionState
        .unlockedAt()
        .map(time -> "Read at %02d:%02d".formatted(time.getHour(), time.getMinute()))
        .orElse("");
  }
}
