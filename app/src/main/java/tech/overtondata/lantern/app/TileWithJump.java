package tech.overtondata.lantern.app;

import java.lang.foreign.MemorySegment;
import org.gnome.adw.Bin;
import org.gnome.gtk.Button;
import org.gnome.gtk.DirectionType;
import org.gnome.gtk.Overlay;
import org.javagi.gobject.types.Types;

/**
 * Puts the jump button on top of its tile. The Tab key goes from the tile to the jump button. GTK
 * itself sorts by the height on the screen, so there the jump button comes first.
 */
public final class TileWithJump extends Bin {
  static {
    // Without this, GTK creates a normal Bin and never calls the method focus below.
    Types.register(TileWithJump.class);
  }

  private Button tileButton;
  private Button jumpButton;

  public TileWithJump() {}

  /** The registration needs this constructor. */
  public TileWithJump(MemorySegment address) {
    super(address);
  }

  static TileWithJump of(Button tileButton, Button jumpButton) {
    Overlay overlay = new Overlay();
    overlay.setChild(tileButton);
    overlay.addOverlay(jumpButton);
    TileWithJump tileWithJump = new TileWithJump();
    tileWithJump.tileButton = tileButton;
    tileWithJump.jumpButton = jumpButton;
    tileWithJump.setChild(overlay);
    return tileWithJump;
  }

  /** Moves the focus inside the tile. Returns false if the focus must leave the tile. */
  @Override
  public boolean focus(DirectionType direction) {
    boolean forward = direction == DirectionType.TAB_FORWARD;
    if (!forward && direction != DirectionType.TAB_BACKWARD) {
      return super.focus(direction);
    }
    Button firstButton = forward ? tileButton : jumpButton;
    Button secondButton = forward ? jumpButton : tileButton;
    if (secondButton.isFocus()) {
      return false;
    }
    return firstButton.isFocus() ? secondButton.grabFocus() : firstButton.grabFocus();
  }
}
