package tech.overtondata.lantern.app;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.gnome.adw.Clamp;
import org.gnome.adw.ExpanderRow;
import org.gnome.adw.Spinner;
import org.gnome.adw.WrapBox;
import org.gnome.graphene.Point;
import org.gnome.gtk.Align;
import org.gnome.gtk.Box;
import org.gnome.gtk.Button;
import org.gnome.gtk.EventControllerFocus;
import org.gnome.gtk.Image;
import org.gnome.gtk.ListBox;
import org.gnome.gtk.ListBoxRow;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.PolicyType;
import org.gnome.gtk.ScrolledWindow;
import org.gnome.gtk.SelectionMode;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.view.GroupLine;
import tech.overtondata.lantern.view.PlaceTile;
import tech.overtondata.lantern.view.StorageView;

/** The opening screen: the places, and below them how the storage is put together. */
final class OpeningPage {
  private static final int CONTENT_WIDTH = 844;
  private static final int SIDE_MARGIN = 18;
  /** Three tiles fit in one line of the content. */
  private static final int TILE_WIDTH = 270;

  private final Consumer<String> openItem;
  private final Appearance appearance;
  private final ScrolledWindow scrolledWindow = new ScrolledWindow();
  private final Clamp clamp = new Clamp();
  private final Set<String> openGroupIds = new HashSet<>();
  private Optional<StorageView> shownView = Optional.empty();
  private Optional<String> focusedKey = Optional.empty();
  /** The present buttons. The keys are "place", "jump" or "box", and the item ID. */
  private Map<String, Button> buttonsMap = new HashMap<>();
  private Map<String, ExpanderRow> rowsMap = new HashMap<>();
  private Map<String, GroupMap> groupMapsMap = new HashMap<>();
  /** The target of the active jump. A refresh starts the jump again on the new widgets. */
  private Optional<String> jumpItemId = Optional.empty();
  private Jump jump;
  private List<PlaceTileButton> tiles = new ArrayList<>();
  private Optional<ZoomAnchor> zoomAnchor = Optional.empty();

  OpeningPage(Consumer<String> openItem, Appearance appearance) {
    this.openItem = openItem;
    this.appearance = appearance;
    setContentWidth();
    scrolledWindow.setPolicy(PolicyType.NEVER, PolicyType.AUTOMATIC);
    clamp.setChild(loadingSign());
    scrolledWindow.setChild(clamp);
  }

  private void setContentWidth() {
    // The margins keep their size, so that three tiles also fit at a small zoom.
    int contentWidth = appearance.scaled(CONTENT_WIDTH) + 2 * SIDE_MARGIN;
    clamp.setMaximumSize(contentWidth);
    clamp.setTighteningThreshold(contentWidth);
  }

  /** The widths follow the zoom. What the person looks at stays in the view. */
  void applyZoom() {
    Optional<String> interruptedJump = jumpItemId;
    stopJump();
    if (interruptedJump.isEmpty() && zoomAnchor.isEmpty()) {
      zoomAnchor = newZoomAnchor();
      zoomAnchor.ifPresent(ZoomAnchor::start);
    }
    setContentWidth();
    tiles.forEach(tile -> tile.setWidth(appearance.scaled(TILE_WIDTH)));
    interruptedJump.ifPresent(this::startJump);
  }

  /** Uses the focused button if it is visible, or else the first visible button or line. */
  private Optional<ZoomAnchor> newZoomAnchor() {
    return focusedKey
        .<Widget>map(buttonsMap::get)
        .filter(this::isVisible)
        .or(
            () ->
                Stream.concat(buttonsMap.values().stream(), rowsMap.values().stream())
                    .filter(this::isVisible)
                    .min(Comparator.comparingDouble(this::positionInView)))
        .map(
            widget ->
                new ZoomAnchor(
                    scrolledWindow,
                    groupMapsMap.values().stream()
                        .map(GroupMap::scrolledWindow)
                        .filter(widget::isAncestor)
                        .findFirst(),
                    widget,
                    () -> zoomAnchor = Optional.empty()));
  }

  private boolean isVisible(Widget widget) {
    double position = positionInView(widget);
    return widget.getMapped() && position >= 0 && position < scrolledWindow.getHeight();
  }

  private double positionInView(Widget widget) {
    Point corner = new Point(0, 0);
    widget.computePoint(scrolledWindow, new Point(0, 0), corner);
    return corner.readY();
  }

  private void cancelZoomAnchor() {
    zoomAnchor.ifPresent(ZoomAnchor::cancel);
    zoomAnchor = Optional.empty();
  }

  private void showAgain() {
    Optional<StorageView> oldView = shownView;
    shownView = Optional.empty();
    oldView.ifPresent(this::show);
  }

  /** Stays until the first picture is ready. */
  private static Widget loadingSign() {
    Spinner spinner = new Spinner();
    spinner.setSizeRequest(48, 48);
    spinner.setHalign(Align.CENTER);
    spinner.setValign(Align.CENTER);
    Screen.describe(spinner, "Reading the storage");
    return spinner;
  }

  Widget widget() {
    return scrolledWindow;
  }

  /** Replaces the content in one step. Open lines, scroll position and focus stay. */
  void show(StorageView storageView) {
    if (shownView.isPresent() && shownView.get().equals(storageView)) {
      return;
    }
    shownView = Optional.of(storageView);
    Optional<String> oldFocusedKey = focusedKey;
    stopJump();
    cancelZoomAnchor();
    tiles = new ArrayList<>();
    buttonsMap = new HashMap<>();
    rowsMap = new HashMap<>();
    groupMapsMap = new HashMap<>();

    Box content = new Box(Orientation.VERTICAL, 12);
    content.setMarginTop(24);
    content.setMarginBottom(24);
    content.setMarginStart(SIDE_MARGIN);
    content.setMarginEnd(SIDE_MARGIN);
    content.append(Screen.label("Places", "title-4"));
    content.append(places(storageView));
    if (!storageView.morePlacesText().isEmpty()) {
      content.append(Screen.longLabel(storageView.morePlacesText(), "dim-label"));
    }
    var groupsHeading = Screen.label("How it is put together", "title-4");
    groupsHeading.setMarginTop(12);
    content.append(groupsHeading);
    content.append(groups(storageView));

    buttonsMap.forEach(this::rememberFocus);
    // The new content has no layout yet, so a change of the focus scrolls to the top.
    double scrollPosition = scrolledWindow.getVadjustment().getValue();
    clamp.setChild(content);
    if (jumpItemId.isEmpty()) {
      oldFocusedKey.map(buttonsMap::get).ifPresent(Widget::grabFocus);
    }
    scrolledWindow.getVadjustment().setValue(scrollPosition);
    jumpItemId.ifPresent(this::startJump);
  }

  /** Opens the line of the item, scrolls to its box and moves the focus there. */
  void jumpTo(String itemId) {
    cancelJump();
    cancelZoomAnchor();
    startJump(itemId);
  }

  private void startJump(String itemId) {
    Optional<GroupLine> group = shownView.flatMap(storageView -> storageView.groupOf(itemId));
    if (group.isEmpty()) {
      jumpItemId = Optional.empty();
      return;
    }
    String groupId = group.get().groupId();
    jumpItemId = Optional.of(itemId);
    jump =
        new Jump(
            scrolledWindow,
            groupMapsMap.get(groupId).scrolledWindow(),
            rowsMap.get(groupId),
            buttonsMap.get("box " + itemId),
            () -> jumpItemId = Optional.empty());
    jump.start();
  }

  /** The person did something else, so the jump must not move the focus later. */
  void cancelJump() {
    stopJump();
    jumpItemId = Optional.empty();
  }

  private void stopJump() {
    if (jump != null) {
      jump.cancel();
    }
  }

  Optional<String> focusedKey() {
    return focusedKey;
  }

  /** For the tests. The key is "place", "jump" or "box", a space and the item ID. */
  Button button(String key) {
    return buttonsMap.get(key);
  }

  ExpanderRow groupRow(String groupId) {
    return rowsMap.get(groupId);
  }

  /** For the sample app, which takes screenshots of the open maps. */
  void openAllGroups() {
    StorageView storageView = shownView.orElseThrow();
    storageView.groups().forEach(group -> openGroupIds.add(group.groupId()));
    showAgain();
  }

  private Widget places(StorageView storageView) {
    WrapBox tileBox = new WrapBox();
    tileBox.setChildSpacing(12);
    tileBox.setLineSpacing(12);
    for (PlaceTile place : storageView.places()) {
      PlaceTileButton tile = new PlaceTileButton(
              place, openItem, this::jumpTo, appearance.scaled(TILE_WIDTH));
      buttonsMap.put("place " + place.itemId(), tile.button());
      buttonsMap.put("jump " + place.itemId(), tile.jumpButton());
      tiles.add(tile);
      tileBox.append(tile.widget());
    }
    return tileBox;
  }

  private Widget groups(StorageView storageView) {
    ListBox lines = new ListBox();
    lines.addCssClass("boxed-list");
    lines.setSelectionMode(SelectionMode.NONE);
    for (GroupLine group : storageView.groups()) {
      GroupMap groupMap = new GroupMap(group, openItem);
      groupMap
          .buttonsMap()
          .forEach((itemId, button) -> buttonsMap.put("box " + itemId, button));
      ExpanderRow row = groupRow(group, groupMap);
      groupMapsMap.put(group.groupId(), groupMap);
      rowsMap.put(group.groupId(), row);
      lines.append(row);
    }
    return lines;
  }

  private ExpanderRow groupRow(GroupLine group, GroupMap groupMap) {
    ExpanderRow row = new ExpanderRow();
    row.setUseMarkup(false);
    row.setTitle(group.title());
    row.setSubtitle(group.technology());
    if (!group.unusedText().isEmpty()) {
      row.addSuffix(Screen.label(group.unusedText(), "dim-label"));
    }
    if (!group.dangerText().isEmpty()) {
      Box danger = new Box(Orientation.HORIZONTAL, 6);
      danger.setValign(Align.CENTER);
      danger.addCssClass("warning");
      danger.append(Image.fromIconName("dialog-warning-symbolic"));
      danger.append(Screen.label(group.dangerText()));
      row.addSuffix(danger);
    }
    ListBoxRow mapRow = new ListBoxRow();
    mapRow.setActivatable(false);
    mapRow.setFocusable(false);
    mapRow.setChild(groupMap.scrolledWindow());
    row.addRow(mapRow);
    row.setExpanded(openGroupIds.contains(group.groupId()));
    row.onNotify(
        "expanded",
        property -> {
          if (row.getExpanded()) {
            openGroupIds.add(group.groupId());
          } else {
            openGroupIds.remove(group.groupId());
            if (jumpItemId.flatMap(shownView.orElseThrow()::groupOf).equals(Optional.of(group))) {
              cancelJump();
            }
          }
        });
    return row;
  }

  private void rememberFocus(String key, Button button) {
    EventControllerFocus focus = new EventControllerFocus();
    focus.onEnter(() -> focusedKey = Optional.of(key));
    focus.onLeave(() -> focusedKey = Optional.empty());
    button.addController(focus);
  }
}
