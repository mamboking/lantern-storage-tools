package tech.overtondata.lantern.app;

import java.util.function.Consumer;
import org.gnome.adw.Clamp;
import org.gnome.gdk.Paintable;
import org.gnome.gtk.Box;
import org.gnome.gtk.Button;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.Picture;
import org.gnome.gtk.ProgressBar;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.view.PlaceTile;

/** One tile of the section "Places". */
final class PlaceTileButton {
  /** Wider than any tile. */
  private static final int WIDE = 4000;

  private final Clamp widget = new Clamp();
  private final Button button = new Button();

  PlaceTileButton(PlaceTile place, Consumer<String> openItem, int tileWidth) {
    Box content = new Box(Orientation.VERTICAL, 4);
    content.append(Screen.label(place.name(), "heading"));
    content.append(Screen.label(place.mountPointsText(), "dim-label"));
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
    append(content, place.usageText(), "dim-label");
    append(content, place.dangerText(), "heading");
    append(content, place.lockedText());
    append(content, place.footer(), "dim-label");

    Box fullWidthContent = new Box(Orientation.VERTICAL, 0);
    fullWidthContent.append(content);
    fullWidthContent.append(widthRequest());
    button.setChild(fullWidthContent);
    button.addCssClass("card");
    button.addCssClass("place");
    if (!place.dangerText().isEmpty()) {
      button.addCssClass("danger");
    }
    button.onClicked(() -> openItem.accept(place.itemId()));
    Screen.describe(button, place.accessibleText());
    widget.setMaximumSize(tileWidth);
    widget.setTighteningThreshold(tileWidth);
    widget.setChild(button);
  }

  /**
   * An invisible picture. It asks for a large width but accepts any smaller one. So the tile takes
   * its full width, and never makes the window wider as a size request does.
   */
  private static Widget widthRequest() {
    Picture picture = Picture.forPaintable(Paintable.newEmpty(WIDE, 1));
    picture.setCanShrink(true);
    return picture;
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
