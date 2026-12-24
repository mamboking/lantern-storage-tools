package tech.overtondata.lantern.view;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import tech.overtondata.lantern.arrange.Cell;
import tech.overtondata.lantern.arrange.ColumnLayout;
import tech.overtondata.lantern.arrange.Grouping;
import tech.overtondata.lantern.arrange.ItemGraph;
import tech.overtondata.lantern.arrange.ItemGroup;
import tech.overtondata.lantern.arrange.Layer;
import tech.overtondata.lantern.arrange.LayerOrder;
import tech.overtondata.lantern.model.Detail;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Gauge;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.model.Usage;

/** Turns a picture into finished screen data, with all names, texts, dangers and positions. */
public final class ViewBuilder {
  private static final String UNLOCK_TO_SEE = "Unlock to see";
  private static final String NOT_READ = "Not read";

  private final Picture picture;
  private final ItemGraph itemGraph;
  private final PlaceNames placeNames;
  private final Map<String, ItemGroup> groupsMap = new HashMap<>();
  private final Map<String, Integer> rowsMap = new HashMap<>();

  private ViewBuilder(Picture picture, Map<String, String> userNamesMap) {
    this.picture = picture;
    this.itemGraph = new ItemGraph(picture);
    this.placeNames = new PlaceNames(userNamesMap);
  }

  /**
   * Builds the data of all screens.
   *
   * @param userNamesMap the names that the user gave, by place key
   * @param morePlacesText the hint while an unlock can show more places, and otherwise empty
   */
  public static StorageView build(
      Picture picture, Map<String, String> userNamesMap, boolean canUnlock, String morePlacesText) {
    return new ViewBuilder(picture, userNamesMap).build(canUnlock, morePlacesText);
  }

  private StorageView build(boolean canUnlock, String morePlacesText) {
    List<GroupLine> groupLines =
        Grouping.groups(picture, itemGraph).stream().map(this::groupLine).toList();
    Map<String, ItemPage> pagesMap = new LinkedHashMap<>();
    picture.items().forEach(item -> pagesMap.put(item.id(), page(item)));
    List<PlaceTile> places =
        picture.items().stream()
            .filter(Item::isPlace)
            .sorted(placeNames.placeOrder())
            .map(this::tile)
            .toList();
    return new StorageView(
        places, groupLines, pagesMap, canUnlock, morePlacesText, picture.problems());
  }

  private String displayName(Item item) {
    return item.isPlace() ? placeNames.nameOf(item) : item.name();
  }

  private static String joined(String... texts) {
    return String.join(", ", Stream.of(texts).filter(text -> !text.isEmpty()).toList());
  }

  // Groups and the map

  private GroupLine groupLine(ItemGroup itemGroup) {
    List<Layer> layers = LayerOrder.layers(itemGroup, itemGraph);
    for (int row = 0; row < layers.size(); row++) {
      for (Item item : layers.get(row).items()) {
        groupsMap.put(item.id(), itemGroup);
        rowsMap.put(item.id(), row);
      }
    }
    ColumnLayout columnLayout = ColumnLayout.of(layers, itemGraph);
    List<LayerRow> rows = new ArrayList<>();
    for (int row = 0; row < layers.size(); row++) {
      rows.add(
          new LayerRow(
              layers.get(row).layerName(),
              columnLayout.rows().get(row).stream().map(this::box).toList()));
    }
    return new GroupLine(
        itemGroup.id(),
        itemGroup.title(),
        itemGroup.technology(),
        unusedText(itemGroup),
        groupDangerText(itemGroup),
        columnLayout.columnCount(),
        rows);
  }

  private static String unusedText(ItemGroup itemGroup) {
    long unusedBytes =
        itemGroup.items().stream()
            .filter(item -> item.role() == Role.UNUSED_SPACE)
            .mapToLong(Item::sizeBytes)
            .sum();
    return unusedBytes == 0 ? "" : SizeText.of(unusedBytes) + " not used";
  }

  private String groupDangerText(ItemGroup itemGroup) {
    List<String> dangers = new ArrayList<>();
    for (Item item : itemGroup.items()) {
      fullGauge(item)
          .ifPresent(
              gauge ->
                  dangers.add(
                      displayName(item) + " is almost full: " + knownPercent(gauge) + "%"));
    }
    return String.join(", ", dangers);
  }

  private MapBox box(Cell cell) {
    Item item = itemGraph.item(cell.itemId());
    boolean danger = fullGauge(item).isPresent();
    Set<String> connectedIds = new HashSet<>(itemGraph.allBelow(item.id()));
    connectedIds.addAll(itemGraph.allAbove(item.id()));
    String secondLine = secondLine(item);
    return new MapBox(
        item.id(),
        displayName(item),
        secondLine,
        item.role() == Role.UNUSED_SPACE,
        danger,
        cell.column(),
        cell.columnSpan(),
        connectedIds,
        joined(
            item.layerName(), displayName(item), secondLine, danger ? "almost full" : ""));
  }

  private static String secondLine(Item item) {
    Optional<Gauge> gauge = fullGauge(item).or(() -> mainGauge(item));
    if (gauge.isPresent() && gauge.get().usage() instanceof Fact.Known<Usage>(Usage usage)) {
      return usageText(usage);
    }
    if (item.problem().isPresent()) {
      return NOT_READ;
    }
    return item.shortText().isEmpty() && gauge.isPresent() ? UNLOCK_TO_SEE : item.shortText();
  }

  // Gauges

  private static Optional<Gauge> mainGauge(Item item) {
    return item.gauges().stream().findFirst();
  }

  private static Optional<Gauge> fullGauge(Item item) {
    return item.gauges().stream().filter(Gauge::almostFull).findFirst();
  }

  private static int knownPercent(Gauge gauge) {
    return gauge.usage() instanceof Fact.Known<Usage>(Usage usage) ? usage.percent() : 0;
  }

  private static String usageText(Usage usage) {
    return usage.percent() + "% of " + SizeText.of(usage.totalBytes());
  }

  private static Optional<UsageBar> usageBar(Item item) {
    return mainGauge(item)
        .flatMap(
            gauge ->
                gauge.usage() instanceof Fact.Known<Usage>(Usage usage)
                    ? Optional.of(
                        new UsageBar(
                            usage.totalBytes() == 0
                                ? 0
                                : (double) usage.usedBytes() / usage.totalBytes(),
                            usageText(usage),
                            gauge.almostFull()))
                    : Optional.empty());
  }

  private String longUsageText(Item item) {
    Optional<Gauge> gauge = mainGauge(item);
    if (gauge.isPresent()) {
      return switch (gauge.get().usage()) {
        case Fact.Known<Usage>(Usage usage) -> usageText(usage);
        case Fact.Locked<Usage> locked -> unlockText(gauge.get());
        case Fact.NotAvailable<Usage> notAvailable -> NOT_READ;
      };
    }
    if (!item.isPlace()) {
      return "";
    }
    return itemsBelow(item).stream()
        .flatMap(below -> below.gauges().stream())
        .flatMap(
            belowGauge ->
                belowGauge.usage() instanceof Fact.Known<Usage>(Usage usage)
                    ? Stream.of("Shares " + SizeText.of(usage.freeBytes()) + " of free space")
                    : Stream.empty())
        .findFirst()
        .orElse("");
  }

  private static String unlockText(Gauge gauge) {
    return "Unlock to see how full the " + gauge.subject() + " is";
  }

  /** Looks at the item first, and then at the layers below it. */
  private String dangerText(Item item) {
    return Stream.concat(Stream.of(item), itemsBelow(item).stream())
        .flatMap(candidate -> fullGauge(candidate).stream())
        .map(
            gauge ->
                "The " + gauge.subject() + " is almost full: " + knownPercent(gauge) + "%")
        .findFirst()
        .orElse("");
  }

  /** Says that the app does not know if a layer below the place is almost full. */
  private String lockedText(Item place) {
    for (Item below : itemsBelow(place)) {
      for (Gauge gauge : below.gauges()) {
        if (gauge.warningPercent() == Gauge.NEVER) {
          continue;
        }
        String text =
            switch (gauge.usage()) {
              case Fact.Known<Usage> known -> "";
              case Fact.Locked<Usage> locked -> unlockText(gauge);
              case Fact.NotAvailable<Usage> notAvailable ->
                  "The app could not read how full the " + gauge.subject() + " is";
            };
        if (!text.isEmpty()) {
          return text;
        }
      }
    }
    return "";
  }

  /** All layers below an item, from the top to the disk. */
  private List<Item> itemsBelow(Item item) {
    return itemGraph.allBelow(item.id()).stream()
        .map(itemGraph::item)
        .sorted(
            Comparator.<Item>comparingInt(below -> rowsMap.get(below.id()))
                .thenComparing(Item::id))
        .toList();
  }

  // Snapshots

  /** The item that holds the snapshots: the item itself, or the volume that carries it. */
  private Item snapshotHolder(Item item) {
    Item candidate = item;
    while (candidate.role() != Role.VOLUME && candidate.below().size() == 1) {
      Item below = itemGraph.item(candidate.below().getFirst());
      if (below.role() != Role.VOLUME && below.role() != Role.ENCRYPTION) {
        return item;
      }
      candidate = below;
    }
    return candidate.role() == Role.VOLUME ? candidate : item;
  }

  private static String snapshotCountText(Item holder) {
    return switch (holder.snapshots()) {
      case Fact.Known<List<String>>(List<String> names) when names.isEmpty() -> "no snapshots";
      case Fact.Known<List<String>>(List<String> names) when names.size() == 1 -> "1 snapshot";
      case Fact.Known<List<String>>(List<String> names) -> names.size() + " snapshots";
      case Fact.Locked<List<String>> locked -> "unlock to see snapshots";
      case Fact.NotAvailable<List<String>>(String reason) ->
          reason.equals(Item.NO_SNAPSHOTS) ? "no snapshots" : "snapshots not read";
    };
  }

  private static String snapshotsText(Item holder) {
    if (holder.snapshotOf().isPresent()) {
      return "This is a snapshot of " + holder.snapshotOf().get();
    }
    return switch (holder.snapshots()) {
      case Fact.Known<List<String>>(List<String> names) -> names.isEmpty() ? "No snapshots" : "";
      case Fact.Locked<List<String>> locked -> UNLOCK_TO_SEE;
      case Fact.NotAvailable<List<String>>(String reason) -> reason;
    };
  }

  // Places and pages

  private PlaceTile tile(Item place) {
    Item holder = snapshotHolder(place);
    String groupTitle = groupsMap.get(place.id()).title();
    String name = displayName(place);
    String mountPointsText = String.join(", ", PlaceNames.mountPoints(place));
    String usageText = longUsageText(place);
    String footer =
        groupTitle
            + ", "
            + (holder.snapshotOf().isPresent() ? "Snapshot" : snapshotCountText(holder));
    String dangerText = dangerText(place);
    String lockedText = lockedText(place);
    return new PlaceTile(
        place.id(),
        name,
        mountPointsText,
        usageBar(place),
        usageText,
        footer,
        dangerText,
        lockedText,
        joined(name, mountPointsText, usageText, footer, dangerText, lockedText));
  }

  private ItemPage page(Item item) {
    List<Mount> mounts = item.isPlace() ? PlaceNames.sortedMounts(item) : List.of();
    boolean showsSnapshots = item.isPlace() || item.role() == Role.VOLUME;
    Item holder = snapshotHolder(item);
    List<String> snapshotNames =
        showsSnapshots && holder.snapshots() instanceof Fact.Known<List<String>>(List<String> names)
            ? names
            : List.of();
    List<Item> builtFrom = new ArrayList<>(itemsBelow(item));
    if (item.isPlace()) {
      builtFrom.addFirst(item);
    }
    return new ItemPage(
        item.id(),
        title(item),
        joined(
            item.layerName(),
            item.isPlace() ? String.join(", ", PlaceNames.mountPoints(item)) : item.address()),
        usageBar(item),
        longUsageText(item),
        dangerText(item),
        mounts.size() < 2
            ? ""
            : "One %s, mounted in %d places"
                .formatted(item.layerName().toLowerCase(Locale.ROOT), mounts.size()),
        mounts,
        showsSnapshots ? snapshotsText(holder) : "",
        snapshotNames,
        item.isPlace() ? List.of() : detailLines(item),
        item.isPlace() ? List.of() : placesAbove(item),
        builtFrom.stream().map(this::layerSection).toList(),
        item.isPlace() ? item.placeKey() : "",
        item.problem());
  }

  private String title(Item item) {
    if (item.role() == Role.UNUSED_SPACE) {
      return SizeText.of(item.sizeBytes())
          + " on "
          + itemGraph.item(item.below().getFirst()).name();
    }
    return displayName(item);
  }

  private static List<DetailLine> detailLines(Item item) {
    return item.details().stream().map(ViewBuilder::detailLine).toList();
  }

  private static DetailLine detailLine(Detail detail) {
    return switch (detail.text()) {
      case Fact.Known<String>(String text) -> new DetailLine(detail.label(), text, false);
      case Fact.Locked<String> locked -> new DetailLine(detail.label(), UNLOCK_TO_SEE, true);
      case Fact.NotAvailable<String>(String reason) ->
          new DetailLine(detail.label(), reason, false);
    };
  }

  private List<PageLink> placesAbove(Item item) {
    return itemGraph.allAbove(item.id()).stream()
        .map(itemGraph::item)
        .filter(Item::isPlace)
        .sorted(placeNames.placeOrder())
        .map(place -> new PageLink(place.id(), displayName(place)))
        .toList();
  }

  private LayerSection layerSection(Item item) {
    String name = displayName(item);
    return new LayerSection(
        item.id(),
        item.layerName(),
        name.equals(item.layerName()) ? item.address() : name,
        secondLine(item),
        detailLines(item),
        item.problem());
  }
}
