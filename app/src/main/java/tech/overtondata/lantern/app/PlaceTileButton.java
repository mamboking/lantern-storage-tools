package tech.overtondata.lantern.app;

import java.util.function.Consumer;
import org.gnome.adw.Clamp;
import org.gnome.gtk.Box;
import org.gnome.gtk.Button;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.ProgressBar;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.view.PlaceTile;

/** One tile of the section "Places". */
final class PlaceTileButton {
  private static final int TILE_WIDTH = 250;

  private final Clamp widget = new Clamp();
  private final Button button = new Button();

  PlaceTileButton(PlaceTile place, Consumer<String> openItem) {
    Box content = new Box(Orientation.VERTICAL, 4);
    content.append(Screen.label(place.name(), "heading"));
    content.append(Screen.label(place.mountPointsText(), "caption", "dim-label"));
    place
        .usageBar()
        .ifPresent(
            usageBar -> {
              ProgressBar progressBar = new ProgressBar();
              progressBar.setFraction(usageBar.usedFraction());
              progressBar.setMarginTop(4);
              progressBar.setMarginBottom(2);
              content.append(progressBar);
            });
    append(content, place.usageText(), "caption", "dim-label");
    append(content, place.dangerText(), "caption-heading");
    append(content, place.lockedText(), "caption");
    append(content, place.footer(), "caption", "dim-label");

    button.setChild(content);
    button.addCssClass("card");
    button.addCssClass("place");
    if (!place.dangerText().isEmpty()) {
      button.addCssClass("danger");
    }
    button.setSizeRequest(TILE_WIDTH, -1);
    button.onClicked(() -> openItem.accept(place.itemId()));
    Screen.describe(button, place.accessibleText());
    widget.setMaximumSize(TILE_WIDTH);
    widget.setTighteningThreshold(TILE_WIDTH);
    widget.setChild(button);
  }

  private static void append(Box content, String text, String... cssClasses) {
    if (!text.isEmpty()) {
      content.append(Screen.longLabel(text, cssClasses));
    }
  }

  Widget widget() {
    return widget;
  }

  Button button() {
    return button;
  }
}
