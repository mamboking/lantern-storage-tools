package tech.overtondata.lantern.app;

import org.gnome.adw.CallbackAnimationTarget;
import org.gnome.adw.ExpanderRow;
import org.gnome.adw.TimedAnimation;
import org.gnome.graphene.Point;
import org.gnome.gtk.Adjustment;
import org.gnome.gtk.Button;
import org.gnome.gtk.Revealer;
import org.gnome.gtk.ScrolledWindow;
import org.gnome.gtk.Viewport;

/** One jump to a box of a map: opens the line, scrolls to the box and moves the focus there. */
final class Jump {
  private static final int SCROLL_MILLISECONDS = 250;

  private final ScrolledWindow pageScroll;
  private final ScrolledWindow mapScroll;
  private final ExpanderRow row;
  private final Button box;
  private final Runnable onEnd;
  private final LayoutWait layoutWait;
  private boolean ended;
  private TimedAnimation animation;

  Jump(
      ScrolledWindow pageScroll,
      ScrolledWindow mapScroll,
      ExpanderRow row,
      Button box,
      Runnable onEnd) {
    this.pageScroll = pageScroll;
    this.mapScroll = mapScroll;
    this.row = row;
    this.box = box;
    this.onEnd = onEnd;
    layoutWait = new LayoutWait(pageScroll, box, this::lineIsOpen, this::scroll);
  }

  void start() {
    row.setExpanded(true);
    layoutWait.start();
  }

  /** Stops the jump. The focus stays where it is, and the runnable for the end does not run. */
  void cancel() {
    ended = true;
    layoutWait.cancel();
    if (animation != null) {
      animation.pause();
    }
  }

  /** While the line opens, the box moves, and at first it has no height. */
  private boolean lineIsOpen() {
    return ((Revealer) box.getAncestor(Revealer.getType())).getChildRevealed();
  }

  private void scroll(double start) {
    Point corner = new Point(0, 0);
    box.computePoint(mapScroll, new Point(0, 0), corner);
    Adjustment pagePosition = pageScroll.getVadjustment();
    Adjustment mapPosition = mapScroll.getHadjustment();
    double pageFrom = pagePosition.getValue();
    double mapFrom = mapPosition.getValue();
    double pageTo =
        centeredOffset(
            start, box.getHeight(), pagePosition.getPageSize(), pagePosition.getUpper());
    double mapTo =
        centeredOffset(
            mapFrom + corner.readX(),
            box.getWidth(),
            mapPosition.getPageSize(),
            mapPosition.getUpper());
    animation =
        new TimedAnimation(
            pageScroll,
            0,
            1,
            SCROLL_MILLISECONDS,
            new CallbackAnimationTarget(
                progress -> {
                  pagePosition.setValue(pageFrom + (pageTo - pageFrom) * progress);
                  mapPosition.setValue(mapFrom + (mapTo - mapFrom) * progress);
                }));
    animation.onDone(
        () -> {
          if (!ended) {
            moveFocus();
            end();
          }
        });
    animation.play();
  }

  /**
   * GTK scrolls to a widget that gets the focus. Until the next frame it still uses the positions
   * from before our scroll, and would scroll too far. So it must not scroll here.
   */
  private void moveFocus() {
    Viewport pageView = (Viewport) pageScroll.getChild();
    Viewport mapView = (Viewport) mapScroll.getChild();
    pageView.setScrollToFocus(false);
    mapView.setScrollToFocus(false);
    box.grabFocus();
    pageView.setScrollToFocus(true);
    mapView.setScrollToFocus(true);
  }

  private void end() {
    ended = true;
    onEnd.run();
  }

  /**
   * The scroll position that puts a box in the middle of the view, or as near as the content
   * permits. If the box is longer than the view, its start is visible.
   */
  static double centeredOffset(double start, double length, double pageSize, double contentSize) {
    double centered = Math.min(start, start + length / 2 - pageSize / 2);
    return Math.clamp(centered, 0, Math.max(0, contentSize - pageSize));
  }
}
