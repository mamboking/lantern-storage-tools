package tech.overtondata.lantern.app;

import org.gnome.adw.HeaderBar;
import org.gnome.gtk.Button;
import tech.overtondata.lantern.session.SessionState;

/** The buttons "Refresh" and "Unlock details". Each page has its own pair. */
final class HeaderControls {
  private final HeaderBar headerBar = new HeaderBar();
  private final Button unlockButton = Button.withLabel("Unlock details");

  HeaderControls(Runnable refresh, Runnable unlock) {
    Button refreshButton = Button.fromIconName("view-refresh-symbolic");
    refreshButton.setTooltipText("Refresh");
    Screen.describe(refreshButton, "Refresh");
    refreshButton.onClicked(refresh::run);
    unlockButton.onClicked(unlock::run);
    unlockButton.setCanShrink(true);
    unlockButton.setVisible(false);
    headerBar.packEnd(unlockButton);
    headerBar.packEnd(refreshButton);
  }

  HeaderBar headerBar() {
    return headerBar;
  }

  void show(SessionState sessionState, boolean promptOpen) {
    unlockButton.setVisible(sessionState.storageView().canUnlock());
    unlockButton.setSensitive(!promptOpen);
    if (sessionState.unlockedAt().isPresent()) {
      unlockButton.setLabel("Read again");
      unlockButton.setTooltipText(readAtText(sessionState) + ". Reading again asks for the password.");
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
