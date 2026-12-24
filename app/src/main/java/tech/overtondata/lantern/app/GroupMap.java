package tech.overtondata.lantern.app;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.gnome.gtk.Box;
import org.gnome.gtk.Button;
import org.gnome.gtk.EventControllerFocus;
import org.gnome.gtk.EventControllerMotion;
import org.gnome.gtk.Grid;
import org.gnome.gtk.Label;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.PolicyType;
import org.gnome.gtk.ScrolledWindow;
import org.gnome.gtk.SizeGroup;
import org.gnome.gtk.SizeGroupMode;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.view.GroupLine;
import tech.overtondata.lantern.view.LayerRow;
import tech.overtondata.lantern.view.MapBox;

/** The map of one group. Each row is a layer, with the files at the top. */
final class GroupMap {
  private static final int SMALLEST_COLUMN_WIDTH = 110;

  private final ScrolledWindow widget = new ScrolledWindow();
  private final Map<String, Button> buttonsMap = new LinkedHashMap<>();

  GroupMap(GroupLine group, Consumer<String> openItem) {
    Grid grid = new Grid();
    grid.setColumnSpacing(6);
    grid.setRowSpacing(6);
    grid.setMarginTop(12);
    grid.setMarginBottom(12);
    grid.setMarginStart(12);
    grid.setMarginEnd(12);
    addEqualColumns(grid, group.columnCount());
    List<LayerRow> rows = group.rows();
    for (int index = 0; index < rows.size(); index++) {
      LayerRow row = rows.get(index);
      Label layerName = new Label(row.layerName());
      layerName.setXalign(0);
      layerName.setMarginEnd(8);
      layerName.addCssClass("caption");
      layerName.addCssClass("dim-label");
      grid.attach(layerName, 0, index + 1, 1, 1);
      for (MapBox box : row.boxes()) {
        Button button = boxButton(box, openItem);
        buttonsMap.put(box.itemId(), button);
        grid.attach(button, box.column() + 1, index + 1, box.columnSpan(), 1);
      }
    }
    rows.stream().flatMap(row -> row.boxes().stream()).forEach(this::lightUpConnectedBoxes);
    widget.setPolicy(PolicyType.AUTOMATIC, PolicyType.NEVER);
    widget.setPropagateNaturalHeight(true);
    widget.setChild(grid);
  }

  /** The first grid row is invisible. It gives all columns of the boxes the same width. */
  private static void addEqualColumns(Grid grid, int columnCount) {
    SizeGroup sizeGroup = new SizeGroup(SizeGroupMode.HORIZONTAL);
    for (int column = 1; column <= columnCount; column++) {
      Box spacer = new Box(Orientation.HORIZONTAL, 0);
      spacer.setSizeRequest(SMALLEST_COLUMN_WIDTH, 0);
      spacer.setHexpand(true);
      sizeGroup.addWidget(spacer);
      grid.attach(spacer, column, 0, 1, 1);
    }
  }

  private static Button boxButton(MapBox box, Consumer<String> openItem) {
    Box content = new Box(Orientation.VERTICAL, 0);
    content.append(narrowLabel(box.name(), "caption-heading"));
    content.append(narrowLabel(box.secondLine(), "caption", "dim-label"));
    Button button = new Button();
    button.setChild(content);
    button.addCssClass("map-box");
    if (box.unusedSpace()) {
      button.addCssClass("unused");
    }
    if (box.danger()) {
      button.addCssClass("danger");
    }
    button.onClicked(() -> openItem.accept(box.itemId()));
    Screen.describe(button, box.accessibleText());
    return button;
  }

  /** The label takes the width of its column, and does not ask for more. */
  private static Label narrowLabel(String text, String... cssClasses) {
    Label label = Screen.label(text, cssClasses);
    label.setMaxWidthChars(1);
    label.setHexpand(false);
    return label;
  }

  private void lightUpConnectedBoxes(MapBox box) {
    Button button = buttonsMap.get(box.itemId());
    EventControllerMotion pointer = new EventControllerMotion();
    pointer.onEnter((x, y) -> showConnected(box, true));
    pointer.onLeave(() -> showConnected(box, false));
    button.addController(pointer);
    EventControllerFocus focus = new EventControllerFocus();
    focus.onEnter(() -> showConnected(box, true));
    focus.onLeave(() -> showConnected(box, false));
    button.addController(focus);
  }

  private void showConnected(MapBox box, boolean connected) {
    buttonsMap.forEach(
        (itemId, button) -> {
          if (itemId.equals(box.itemId()) || box.connectedIds().contains(itemId)) {
            if (connected) {
              button.addCssClass("connected");
            } else {
              button.removeCssClass("connected");
            }
          }
        });
  }

  Widget widget() {
    return widget;
  }

  Map<String, Button> buttonsMap() {
    return buttonsMap;
  }
}
