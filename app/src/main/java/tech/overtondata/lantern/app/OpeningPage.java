package tech.overtondata.lantern.app;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import org.gnome.adw.Clamp;
import org.gnome.adw.ExpanderRow;
import org.gnome.adw.Spinner;
import org.gnome.adw.WrapBox;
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

  /** Builds the content again, because the widths of the tiles follow the zoom. */
  void applyZoom() {
    setContentWidth();
    showAgain();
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
    Map<String, Button> buttonsMap = new HashMap<>();

    Box content = new Box(Orientation.VERTICAL, 12);
    content.setMarginTop(24);
    content.setMarginBottom(24);
    content.setMarginStart(SIDE_MARGIN);
    content.setMarginEnd(SIDE_MARGIN);
    content.append(Screen.label("Places", "title-4"));
    content.append(places(storageView, buttonsMap));
    if (!storageView.morePlacesText().isEmpty()) {
      content.append(Screen.longLabel(storageView.morePlacesText(), "dim-label"));
    }
    var groupsHeading = Screen.label("How it is put together", "title-4");
    groupsHeading.setMarginTop(12);
    content.append(groupsHeading);
    content.append(groups(storageView, buttonsMap));

    buttonsMap.forEach(this::rememberFocus);
    // The new content has no layout yet, so a change of the focus scrolls to the top.
    double scrollPosition = scrolledWindow.getVadjustment().getValue();
    clamp.setChild(content);
    oldFocusedKey.map(buttonsMap::get).ifPresent(Widget::grabFocus);
    scrolledWindow.getVadjustment().setValue(scrollPosition);
  }

  /** For the sample app, which takes screenshots of the open maps. */
  void openAllGroups() {
    StorageView storageView = shownView.orElseThrow();
    storageView.groups().forEach(group -> openGroupIds.add(group.groupId()));
    showAgain();
  }

  private Widget places(StorageView storageView, Map<String, Button> buttonsMap) {
    WrapBox tiles = new WrapBox();
    tiles.setChildSpacing(12);
    tiles.setLineSpacing(12);
    for (PlaceTile place : storageView.places()) {
      PlaceTileButton tile = new PlaceTileButton(place, openItem, appearance.scaled(TILE_WIDTH));
      buttonsMap.put("place " + place.itemId(), tile.button());
      tiles.append(tile.widget());
    }
    return tiles;
  }

  private Widget groups(StorageView storageView, Map<String, Button> buttonsMap) {
    ListBox lines = new ListBox();
    lines.addCssClass("boxed-list");
    lines.setSelectionMode(SelectionMode.NONE);
    for (GroupLine group : storageView.groups()) {
      GroupMap groupMap = new GroupMap(group, openItem);
      groupMap
          .buttonsMap()
          .forEach((itemId, button) -> buttonsMap.put("box " + itemId, button));
      lines.append(groupRow(group, groupMap));
    }
    return lines;
  }

  private Widget groupRow(GroupLine group, GroupMap groupMap) {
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
    mapRow.setChild(groupMap.widget());
    row.addRow(mapRow);
    row.setExpanded(openGroupIds.contains(group.groupId()));
    row.onNotify(
        "expanded",
        property -> {
          if (row.getExpanded()) {
            openGroupIds.add(group.groupId());
          } else {
            openGroupIds.remove(group.groupId());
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
