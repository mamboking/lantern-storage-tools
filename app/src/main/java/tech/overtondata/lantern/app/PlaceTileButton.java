package tech.overtondata.lantern.app;

import java.util.function.Consumer;
import org.gnome.adw.Clamp;
import org.gnome.gdk.Paintable;
import org.gnome.gtk.Align;
import org.gnome.gtk.Box;
import org.gnome.gtk.Button;
import org.gnome.gtk.Label;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.Picture;
import org.gnome.gtk.ProgressBar;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.view.PlaceTile;

/** One tile of the section "Places". */
final class PlaceTileButton {
  /** Wider than any tile. */
  private static final int WIDE = 4000;
  /** Keeps the name out of the way of the jump button. */
  private static final int NAME_MARGIN = 28;
  private static final int JUMP_BUTTON_MARGIN = 6;

  private final Clamp widget = new Clamp();
  private final Button button = new Button();
  private final Button jumpButton;

  PlaceTileButton(
      PlaceTile place,
      Consumer<String> openItem,
      Consumer<String> jumpToMap,
      int tileWidth) {
    Box content = new Box(Orientation.VERTICAL, 4);
    Label nameLabel = Screen.label(place.name(), "heading");
    nameLabel.setMarginEnd(NAME_MARGIN);
    content.append(nameLabel);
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
    setWidth(tileWidth);

    jumpButton = Screen.jumpButton(place.name(), () -> jumpToMap.accept(place.itemId()));
    jumpButton.setHalign(Align.END);
    jumpButton.setValign(Align.START);
    jumpButton.setMarginTop(JUMP_BUTTON_MARGIN);
    jumpButton.setMarginEnd(JUMP_BUTTON_MARGIN);
    widget.setChild(TileWithJump.of(button, jumpButton));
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

  void setWidth(int tileWidth) {
    widget.setMaximumSize(tileWidth);
    widget.setTighteningThreshold(tileWidth);
  }

  private static void append(Box content, String text, String... cssClasses) {
    if (!text.isEmpty()) {
      content.append(Screen.longLabel(text, cssClasses));
    }
  }

  Widget widget() {
    return widget;
  }

  Button jumpButton() {
    return jumpButton;
  }

  Button button() {
    return button;
  }
}
