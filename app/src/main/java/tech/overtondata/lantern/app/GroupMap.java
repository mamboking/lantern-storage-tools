package tech.overtondata.lantern.app;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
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
import tech.overtondata.lantern.view.GroupLine;
import tech.overtondata.lantern.view.LayerRow;
import tech.overtondata.lantern.view.MapBox;

/** The map of one group. Each row is a layer, with the files at the top. */
final class GroupMap {
  private final ScrolledWindow scrolledWindow = new ScrolledWindow();
  private final Map<String, Button> buttonsMap = new LinkedHashMap<>();
  private Optional<MapBox> pointedBox = Optional.empty();
  private Optional<MapBox> focusedBox = Optional.empty();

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
      layerName.addCssClass("dim-label");
      grid.attach(layerName, 0, index + 1, 1, 1);
      for (MapBox box : row.boxes()) {
        Button button = boxButton(box, openItem);
        buttonsMap.put(box.itemId(), button);
        grid.attach(button, box.column() + 1, index + 1, box.columnSpan(), 1);
      }
    }
    rows.stream().flatMap(row -> row.boxes().stream()).forEach(this::lightUpConnectedBoxes);
    scrolledWindow.setPolicy(PolicyType.AUTOMATIC, PolicyType.NEVER);
    scrolledWindow.setPropagateNaturalHeight(true);
    scrolledWindow.setChild(grid);
  }

  /** The first grid row is invisible. It gives all columns of the boxes the same width. */
  private static void addEqualColumns(Grid grid, int columnCount) {
    SizeGroup sizeGroup = new SizeGroup(SizeGroupMode.HORIZONTAL);
    for (int column = 1; column <= columnCount; column++) {
      Box spacer = new Box(Orientation.HORIZONTAL, 0);
      spacer.addCssClass("map-column");
      spacer.setHexpand(true);
      sizeGroup.addWidget(spacer);
      grid.attach(spacer, column, 0, 1, 1);
    }
  }

  private static Button boxButton(MapBox box, Consumer<String> openItem) {
    Box content = new Box(Orientation.VERTICAL, 0);
    content.append(narrowLabel(box.name(), "heading"));
    content.append(narrowLabel(box.secondLine(), "dim-label"));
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
    pointer.setName("connected boxes");
    pointer.onEnter((x, y) -> showPointed(Optional.of(box)));
    pointer.onLeave(() -> showPointed(Optional.empty()));
    button.addController(pointer);
    EventControllerFocus focus = new EventControllerFocus();
    focus.onEnter(() -> showFocused(Optional.of(box)));
    focus.onLeave(() -> showFocused(Optional.empty()));
    button.addController(focus);
  }

  private void showPointed(Optional<MapBox> box) {
    pointedBox = box;
    showConnected();
  }

  private void showFocused(Optional<MapBox> box) {
    focusedBox = box;
    showConnected();
  }

  /** The boxes of the pointer and the boxes of the focus light up at the same time. */
  private void showConnected() {
    Set<String> connectedIds = new HashSet<>();
    Stream.of(pointedBox, focusedBox)
        .flatMap(Optional::stream)
        .forEach(
            box -> {
              connectedIds.add(box.itemId());
              connectedIds.addAll(box.connectedIds());
            });
    buttonsMap.forEach(
        (itemId, button) -> {
          if (connectedIds.contains(itemId)) {
            button.addCssClass("connected");
          } else {
            button.removeCssClass("connected");
          }
        });
  }

  ScrolledWindow scrolledWindow() {
    return scrolledWindow;
  }

  Map<String, Button> buttonsMap() {
    return buttonsMap;
  }
}
