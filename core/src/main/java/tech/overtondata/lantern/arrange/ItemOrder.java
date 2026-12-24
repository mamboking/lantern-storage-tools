package tech.overtondata.lantern.arrange;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Role;

/** The order from left to right: by disk, then unused space last, then by partition and name. */
final class ItemOrder implements Comparator<Item> {
  private static final int NO_PARTITION = -1;

  private final ItemGraph itemGraph;
  private final Comparator<Item> comparator;

  ItemOrder(ItemGraph itemGraph) {
    this.itemGraph = itemGraph;
    comparator =
        Comparator.comparing(this::firstDisk)
            .thenComparing(item -> item.role() == Role.UNUSED_SPACE)
            .thenComparing(this::firstPartition)
            .thenComparing(Item::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Item::id);
  }

  @Override
  public int compare(Item first, Item second) {
    return comparator.compare(first, second);
  }

  private String firstDisk(Item item) {
    return itemAndBelow(item, Role.DISK).map(Item::id).sorted().findFirst().orElse("");
  }

  private int firstPartition(Item item) {
    return itemAndBelow(item, Role.PARTITION)
        .mapToInt(partition -> itemGraph.position(partition.id()))
        .min()
        .orElse(NO_PARTITION);
  }

  private Stream<Item> itemAndBelow(Item item, Role role) {
    return Stream.concat(
            Stream.of(item), itemGraph.allBelow(item.id()).stream().map(itemGraph::item))
        .filter(candidate -> candidate.role() == role);
  }

  Item first(List<Item> items) {
    return items.stream().min(this).orElseThrow();
  }
}
