package tech.overtondata.lantern.app;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import org.gnome.adw.Application;
import org.gnome.glib.GLib;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.Snapshot;
import org.gnome.gtk.Widget;
import org.gnome.gtk.WidgetPaintable;
import org.javagi.base.Out;

/** Runs steps on the real widgets, one after the other, and prints one line for each point. */
final class ScreenCheck {
  private static final int POLL_MILLISECONDS = 50;

  /** One step. It calls the runnable when the next step can start. */
  private interface Step {
    void start(Runnable startNext);
  }

  private final Queue<Step> steps = new ArrayDeque<>();
  private int failureCount;

  /** Opens the window. Java-GI hides an error in this place, and the program never ends. */
  void open(Application application, Runnable openWindow) {
    int oldFailureCount = failureCount;
    runSafely(openWindow);
    if (failureCount > oldFailureCount) {
      application.quit();
    }
  }

  /** Adds a step that runs some time after the step before it. */
  void after(int delayMilliseconds, Runnable action) {
    steps.add(
        startNext ->
            GLib.timeoutAddOnce(
                delayMilliseconds,
                () -> {
                  runSafely(action);
                  startNext.run();
                }));
  }

  /** Adds a step that waits until the condition is true. After too much time, the point fails. */
  void waitFor(String point, int limitMilliseconds, BooleanSupplier condition) {
    steps.add(startNext -> poll(point, limitMilliseconds, condition, startNext));
  }

  private void poll(
      String point, int remainingMilliseconds, BooleanSupplier condition, Runnable startNext) {
    GLib.timeoutAddOnce(
        POLL_MILLISECONDS,
        () -> {
          boolean[] correct = {false};
          runSafely(() -> correct[0] = condition.getAsBoolean());
          if (correct[0] || remainingMilliseconds <= 0) {
            check(point, correct[0]);
            startNext.run();
          } else {
            poll(point, remainingMilliseconds - POLL_MILLISECONDS, condition, startNext);
          }
        });
  }

  /** Runs all steps, and then the last action. */
  void start(Runnable lastAction) {
    Step nextStep = steps.poll();
    if (nextStep == null) {
      lastAction.run();
    } else {
      nextStep.start(() -> start(lastAction));
    }
  }

  void check(String point, boolean correct) {
    System.out.println((correct ? "ok      " : "FAILED  ") + point);
    if (!correct) {
      failureCount++;
    }
  }

  void checkNear(String point, double expected, double actual, double tolerance) {
    check(
        "%s (expected %.1f, got %.1f)".formatted(point, expected, actual),
        Math.abs(expected - actual) <= tolerance);
  }

  private void runSafely(Runnable action) {
    try {
      action.run();
    } catch (RuntimeException | Error e) {
      e.printStackTrace();
      check(e.toString(), false);
    }
  }

  int exitCode() {
    return failureCount == 0 ? 0 : 1;
  }

  /** All widgets of one class below a widget, from top to bottom. */
  static <T extends Widget> List<T> widgetsOf(Class<T> widgetClass, Widget parent) {
    List<T> widgets = new ArrayList<>();
    if (widgetClass.isInstance(parent)) {
      widgets.add(widgetClass.cast(parent));
    }
    for (Widget child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
      widgets.addAll(widgetsOf(widgetClass, child));
    }
    return widgets;
  }

  static int naturalHeight(Widget widget) {
    Out<Integer> naturalHeight = new Out<>(0);
    widget.measure(
        Orientation.VERTICAL, -1, new Out<>(0), naturalHeight, new Out<>(0), new Out<>(0));
    return naturalHeight.get();
  }

  /** Draws the widget and gives its background color, at a place without text. */
  static Color colorNearTheEdge(Widget widget) {
    Snapshot snapshot = new Snapshot();
    new WidgetPaintable(widget).snapshot(snapshot, widget.getWidth(), widget.getHeight());
    try {
      Path pngFile = Files.createTempFile("lantern-widget", ".png");
      widget
          .getNative()
          .getRenderer()
          .renderTexture(snapshot.toNode(), null)
          .saveToPng(pngFile.toString());
      BufferedImage image = ImageIO.read(pngFile.toFile());
      Files.delete(pngFile);
      return new Color(image.getRGB(image.getWidth() / 2, image.getHeight() - 4));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
