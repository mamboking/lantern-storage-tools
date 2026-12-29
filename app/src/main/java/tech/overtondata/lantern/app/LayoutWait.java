package tech.overtondata.lantern.app;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import org.gnome.graphene.Point;
import org.gnome.gtk.Adjustment;
import org.gnome.gtk.ScrolledWindow;
import org.gnome.gtk.Widget;

/** Waits until a widget on a scrolled page has its final position. */
final class LayoutWait {
  private final ScrolledWindow pageScroll;
  private final Widget widget;
  private final BooleanSupplier ready;
  private final DoubleConsumer onStable;
  private double lastStart = Double.NaN;
  private double lastPageLength = Double.NaN;
  private boolean canceled;

  /** The consumer gets the start of the widget, measured from the start of the page. */
  LayoutWait(
      ScrolledWindow pageScroll, Widget widget, BooleanSupplier ready, DoubleConsumer onStable) {
    this.pageScroll = pageScroll;
    this.widget = widget;
    this.ready = ready;
    this.onStable = onStable;
  }

  void start() {
    widget.addTickCallback((tickWidget, frameClock) -> waitAnotherFrame());
  }

  void cancel() {
    canceled = true;
  }

  /** The position is final when two frames give the same one. */
  private boolean waitAnotherFrame() {
    if (canceled) {
      return false;
    }
    Point corner = new Point(0, 0);
    if (!ready.getAsBoolean()
        || widget.getHeight() == 0
        || !widget.computePoint(pageScroll, new Point(0, 0), corner)) {
      return true;
    }
    Adjustment pagePosition = pageScroll.getVadjustment();
    double start = pagePosition.getValue() + corner.readY();
    double pageLength = pagePosition.getUpper();
    if (start != lastStart || pageLength != lastPageLength) {
      lastStart = start;
      lastPageLength = pageLength;
      return true;
    }
    onStable.accept(start);
    return false;
  }
}
