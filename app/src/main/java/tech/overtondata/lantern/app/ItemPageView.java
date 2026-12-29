package tech.overtondata.lantern.app;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.gnome.adw.ActionRow;
import org.gnome.adw.Clamp;
import org.gnome.adw.ExpanderRow;
import org.gnome.adw.NavigationPage;
import org.gnome.adw.ToolbarView;
import org.gnome.gtk.Box;
import org.gnome.gtk.Button;
import org.gnome.gtk.Image;
import org.gnome.gtk.ListBox;
import org.gnome.gtk.Orientation;
import org.gnome.gtk.PolicyType;
import org.gnome.gtk.ProgressBar;
import org.gnome.gtk.ScrolledWindow;
import org.gnome.gtk.SelectionMode;
import org.gnome.gtk.Widget;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.view.DetailLine;
import tech.overtondata.lantern.view.ItemPage;
import tech.overtondata.lantern.view.LayerSection;
import tech.overtondata.lantern.view.PageLink;

/** The page of one item. After a new read, the same page shows the new data. */
final class ItemPageView {
  private static final int CONTENT_WIDTH = 720;

  private final String itemId;
  private final Consumer<String> openItem;
  private final HeaderControls headerControls;
  private final Appearance appearance;
  private final NavigationPage navigationPage;
  private final HeaderButton renameButton;
  private final Button jumpButton;
  private final Clamp clamp = new Clamp();
  private final Set<String> openLayerIds = new HashSet<>();
  private ItemPage itemPage;

  ItemPageView(
      ItemPage itemPage,
      boolean inMap,
      Consumer<String> openItem,
      Consumer<ItemPage> askForName,
      Consumer<String> jumpToMap,
      HeaderControls headerControls,
      Appearance appearance) {
    this.itemId = itemPage.itemId();
    this.openItem = openItem;
    this.headerControls = headerControls;
    this.appearance = appearance;
    renameButton =
        new HeaderButton(
            "Rename…", "document-edit-symbolic", () -> askForName.accept(this.itemPage));
    jumpButton = Screen.jumpButton(itemPage.title(), () -> jumpToMap.accept(itemId));
    headerControls.headerBar().packStart(renameButton.button());
    headerControls.headerBar().packStart(jumpButton);

    applyZoom();
    ScrolledWindow scrolledWindow = new ScrolledWindow();
    scrolledWindow.setPolicy(PolicyType.NEVER, PolicyType.AUTOMATIC);
    scrolledWindow.setChild(clamp);
    ToolbarView toolbarView = new ToolbarView();
    toolbarView.addTopBar(headerControls.headerBar());
    toolbarView.setContent(scrolledWindow);
    navigationPage = new NavigationPage(toolbarView, itemPage.title());
    show(itemPage, inMap);
  }

  void setNarrow(boolean narrow) {
    renameButton.setNarrow(narrow);
    headerControls.setNarrow(narrow);
  }

  void applyZoom() {
    clamp.setMaximumSize(appearance.scaled(CONTENT_WIDTH));
  }

  String itemId() {
    return itemId;
  }

  NavigationPage page() {
    return navigationPage;
  }

  Button jumpButton() {
    return jumpButton;
  }

  HeaderControls headerControls() {
    return headerControls;
  }

  /** An item without a box in the map has no jump button. */
  void show(ItemPage newPage, boolean inMap) {
    jumpButton.setVisible(inMap);
    if (newPage.equals(itemPage)) {
      return;
    }
    itemPage = newPage;
    navigationPage.setTitle(newPage.title());
    headerControls.setTitle(newPage.title());
    Screen.describeJump(jumpButton, newPage.title());
    renameButton.button().setVisible(!newPage.placeKey().isEmpty());
    Box content = new Box(Orientation.VERTICAL, 12);
    content.setMarginTop(24);
    content.setMarginBottom(24);
    content.setMarginStart(18);
    content.setMarginEnd(18);
    addTop(content);
    addMounts(content);
    addSnapshots(content);
    addDetails(content);
    addUsedBy(content);
    addBuiltFrom(content);
    clamp.setChild(content);
  }

  private void addTop(Box content) {
    Box headings = new Box(Orientation.VERTICAL, 4);
    headings.append(Screen.longLabel(itemPage.title(), "title-1"));
    headings.append(Screen.longLabel(itemPage.subtitle(), "dim-label"));
    content.append(headings);
    itemPage
        .usageBar()
        .ifPresent(
            usageBar -> {
              ProgressBar progressBar = new ProgressBar();
              progressBar.setFraction(usageBar.usedFraction());
              Screen.describe(progressBar, usageBar.text());
              content.append(progressBar);
            });
    if (!itemPage.usageText().isEmpty()) {
      content.append(Screen.longLabel(itemPage.usageText()));
    }
    if (!itemPage.dangerText().isEmpty()) {
      Box danger = new Box(Orientation.HORIZONTAL, 8);
      danger.addCssClass("card");
      danger.addCssClass("place");
      danger.addCssClass("danger");
      danger.append(Image.fromIconName("dialog-warning-symbolic"));
      danger.append(Screen.longLabel(itemPage.dangerText(), "heading"));
      content.append(danger);
    }
    itemPage.problem().ifPresent(problem -> content.append(problemCard(problem)));
  }

  private static Widget problemCard(Problem problem) {
    Box card = new Box(Orientation.VERTICAL, 6);
    card.addCssClass("card");
    card.addCssClass("place");
    card.append(Screen.longLabel(problem.message(), "heading"));
    if (!problem.errorText().isEmpty()) {
      var errorLabel = Screen.longLabel(problem.errorText(), "monospace");
      errorLabel.setSelectable(true);
      card.append(errorLabel);
    }
    return card;
  }

  private void addMounts(Box content) {
    if (itemPage.mountsHeading().isEmpty()) {
      return;
    }
    addHeading(content, itemPage.mountsHeading());
    ListBox mountRows = rows();
    for (Mount mount : itemPage.mounts()) {
      mountRows.append(row(mount.mountPoint(), "Folder: " + mount.folder()));
    }
    content.append(mountRows);
  }

  private void addSnapshots(Box content) {
    List<String> snapshotNames = itemPage.snapshotNames();
    if (itemPage.snapshotsText().isEmpty() && snapshotNames.isEmpty()) {
      return;
    }
    addHeading(content, "Snapshots");
    if (!itemPage.snapshotsText().isEmpty()) {
      content.append(Screen.longLabel(itemPage.snapshotsText(), "dim-label"));
    }
    if (!snapshotNames.isEmpty()) {
      ListBox snapshotRows = rows();
      snapshotNames.forEach(snapshotName -> snapshotRows.append(row(snapshotName, "")));
      content.append(snapshotRows);
    }
  }

  private void addDetails(Box content) {
    if (itemPage.details().isEmpty()) {
      return;
    }
    addHeading(content, "Details");
    ListBox detailRows = rows();
    itemPage.details().forEach(detail -> detailRows.append(detailRow(detail)));
    content.append(detailRows);
  }

  private void addUsedBy(Box content) {
    if (itemPage.usedBy().isEmpty()) {
      return;
    }
    addHeading(content, "Used by");
    ListBox linkRows = rows();
    for (PageLink pageLink : itemPage.usedBy()) {
      ActionRow linkRow = row(pageLink.name(), "");
      linkRow.setActivatable(true);
      linkRow.addSuffix(Image.fromIconName("go-next-symbolic"));
      linkRow.onActivated(() -> openItem.accept(pageLink.itemId()));
      linkRows.append(linkRow);
    }
    content.append(linkRows);
  }

  private void addBuiltFrom(Box content) {
    if (itemPage.builtFrom().isEmpty()) {
      return;
    }
    addHeading(content, "How " + itemPage.title() + " is built");
    content.append(
        Screen.longLabel(
            "Your files are at the top. The hardware is at the bottom.", "dim-label"));
    ListBox layerRows = rows();
    itemPage.builtFrom().forEach(layer -> layerRows.append(layerRow(layer)));
    content.append(layerRows);
  }

  private Widget layerRow(LayerSection layer) {
    ExpanderRow layerRow = new ExpanderRow();
    layerRow.setUseMarkup(false);
    layerRow.setTitle(layer.layerName());
    layerRow.setSubtitle(layer.name());
    layerRow.addSuffix(Screen.label(layer.summary(), "dim-label"));
    layer
        .problem()
        .ifPresent(problem -> layerRow.addRow(row(problem.message(), problem.errorText())));
    layer.details().forEach(detail -> layerRow.addRow(detailRow(detail)));
    layerRow.setExpanded(openLayerIds.contains(layer.itemId()));
    layerRow.onNotify(
        "expanded",
        property -> {
          if (layerRow.getExpanded()) {
            openLayerIds.add(layer.itemId());
          } else {
            openLayerIds.remove(layer.itemId());
          }
        });
    return layerRow;
  }

  private static void addHeading(Box content, String text) {
    var heading = Screen.longLabel(text, "title-4");
    heading.setMarginTop(12);
    content.append(heading);
  }

  private static ListBox rows() {
    ListBox rows = new ListBox();
    rows.addCssClass("boxed-list");
    rows.setSelectionMode(SelectionMode.NONE);
    return rows;
  }

  /** The names come from the user and from tools, so the row does not read them as markup. */
  private static ActionRow row(String title, String subtitle) {
    ActionRow row = new ActionRow();
    row.setUseMarkup(false);
    row.setTitle(title);
    row.setSubtitle(subtitle);
    return row;
  }

  private static ActionRow detailRow(DetailLine detail) {
    ActionRow detailRow = row(detail.label(), detail.text());
    detailRow.addCssClass("property");
    detailRow.setSubtitleSelectable(true);
    return detailRow;
  }
}
