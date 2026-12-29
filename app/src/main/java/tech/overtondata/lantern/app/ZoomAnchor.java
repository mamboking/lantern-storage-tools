package tech.overtondata.lantern.app;

import java.util.Optional;
import org.gnome.graphene.Point;
import org.gnome.gtk.Adjustment;
import org.gnome.gtk.ScrolledWindow;
import org.gnome.gtk.Widget;

/** Keeps one widget at the same place in the view while the zoom changes the length of the page. */
final class ZoomAnchor {
  private final ScrolledWindow pageScroll;
  private final Optional<ScrolledWindow> mapScroll;
  private final Widget widget;
  private final Point oldCorner = new Point(0, 0);
  private final Point oldMapCorner = new Point(0, 0);
  private final Runnable onEnd;
  private final LayoutWait layoutWait;

  /** Create it before the change, because it remembers the present position. */
  ZoomAnchor(
      ScrolledWindow pageScroll,
      Optional<ScrolledWindow> mapScroll,
      Widget widget,
      Runnable onEnd) {
    this.pageScroll = pageScroll;
    this.mapScroll = mapScroll;
    this.widget = widget;
    this.onEnd = onEnd;
    widget.computePoint(pageScroll, new Point(0, 0), oldCorner);
    mapScroll.ifPresent(scroll -> widget.computePoint(scroll, new Point(0, 0), oldMapCorner));
    layoutWait = new LayoutWait(pageScroll, widget, () -> true, this::scroll);
  }

  void start() {
    layoutWait.start();
  }

  void cancel() {
    layoutWait.cancel();
  }

  private void scroll(double start) {
    keep(pageScroll.getVadjustment(), start, widget.getHeight(), oldCorner.readY());
    mapScroll.ifPresent(
        scroll -> {
          Point corner = new Point(0, 0);
          widget.computePoint(scroll, new Point(0, 0), corner);
          Adjustment mapPosition = scroll.getHadjustment();
          keep(
              mapPosition,
              mapPosition.getValue() + corner.readX(),
              widget.getWidth(),
              oldMapCorner.readX());
        });
    onEnd.run();
  }

  private static void keep(Adjustment position, double start, double length, double oldPosition) {
    position.setValue(
        keptOffset(
            position.getValue(),
            start,
            length,
            oldPosition,
            position.getPageSize(),
            position.getUpper()));
  }

  /**
   * The scroll position that leaves a widget at its old place in the view. A widget that grew stays
   * visible completely. A view at the start of the content stays there if the widget is visible.
   */
  static double keptOffset(
      double offset,
      double start,
      double length,
      double oldPosition,
      double pageSize,
      double contentSize) {
    if (offset == 0 && start + length <= pageSize) {
      return 0;
    }
    double samePlace = start - oldPosition;
    double visible = Math.min(start, Math.max(samePlace, start + length - pageSize));
    return Math.clamp(visible, 0, Math.max(0, contentSize - pageSize));
  }
}
