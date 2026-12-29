package tech.overtondata.lantern.app;

import java.util.List;
import org.gnome.adw.HeaderBar;
import org.gnome.adw.StatusPage;
import org.gnome.adw.ToolbarView;
import org.gnome.gtk.Align;
import org.gnome.gtk.Box;
import org.gnome.gtk.Button;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.model.Problem;

/** A full-page message, for when the app cannot show any storage. */
final class MessagePage {
  private static final String PERMISSION_COMMAND =
      "flatpak override --user --talk-name=org.freedesktop.Flatpak"
          + " tech.overtondata.LanternStorage";

  private MessagePage() {}

  static Widget missingAccess(Runnable tryAgain) {
    return page(
        "Lantern Storage cannot run commands on this computer",
        "The app needs the permission to talk to org.freedesktop.Flatpak. Run this command, and"
            + " then open the app again:",
        PERMISSION_COMMAND,
        tryAgain);
  }

  static Widget noStorage(List<Problem> problems, Runnable tryAgain) {
    return page(
        "Lantern Storage could not read the storage",
        String.join("\n", problems.stream().map(Problem::message).toList()),
        String.join("\n", problems.stream().map(Problem::errorText).toList()).strip(),
        tryAgain);
  }

  private static Widget page(String title, String text, String toolText, Runnable tryAgain) {
    Box content = new Box(Orientation.VERTICAL, 18);
    var textLabel = Screen.longLabel(text);
    textLabel.setXalign(0.5f);
    content.append(textLabel);
    if (!toolText.isEmpty()) {
      var toolLabel = Screen.longLabel(toolText, "monospace");
      toolLabel.setXalign(0.5f);
      toolLabel.setSelectable(true);
      content.append(toolLabel);
    }
    Button tryAgainButton = Button.withLabel("Try again");
    tryAgainButton.addCssClass("pill");
    tryAgainButton.setHalign(Align.CENTER);
    tryAgainButton.onClicked(tryAgain::run);
    content.append(tryAgainButton);

    StatusPage statusPage = new StatusPage();
    statusPage.setIconName("dialog-warning-symbolic");
    statusPage.setTitle(title);
    statusPage.setChild(content);
    ToolbarView toolbarView = new ToolbarView();
    HeaderBar headerBar = new HeaderBar();
    headerBar.packEnd(HeaderControls.menuButton());
    toolbarView.addTopBar(headerBar);
    toolbarView.setContent(statusPage);
    return toolbarView;
  }
}
