package tech.overtondata.lantern.arrange;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Role;

/** Splits a picture into its groups. */
public final class Grouping {
  private Grouping() {}

  /** The groups with a place come first. */
  public static List<ItemGroup> groups(Picture picture, ItemGraph itemGraph) {
    return ItemGraph.connectedParts(picture.items()).stream()
        .map(items -> group(items, itemGraph))
        .sorted(
            Comparator.<ItemGroup, Boolean>comparing(
                    itemGroup -> itemGroup.items().stream().noneMatch(Item::isPlace))
                .thenComparing(ItemGroup::title, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ItemGroup::id))
        .toList();
  }

  private static ItemGroup group(List<Item> items, ItemGraph itemGraph) {
    List<Item> disks =
        items.stream()
            .filter(item -> item.role() == Role.DISK)
            .sorted(Comparator.comparing(Item::id))
            .toList();
    String groupId =
        disks.isEmpty()
            ? items.stream().map(Item::id).sorted().findFirst().orElseThrow()
            : disks.getFirst().id();
    return new ItemGroup(
        groupId, title(items, disks, itemGraph), technology(items, disks.size(), itemGraph), items);
  }

  private static String title(List<Item> items, List<Item> disks, ItemGraph itemGraph) {
    if (disks.size() == 1) {
      return disks.getFirst().name();
    }
    if (disks.isEmpty()) {
      return items.getFirst().name();
    }
    Predicate<Item> hasNoPoolBelow =
        item ->
            itemGraph.allBelow(item.id()).stream()
                .noneMatch(belowId -> itemGraph.item(belowId).role() == Role.POOL);
    return Stream.of(
            withRole(items, Role.POOL).filter(hasNoPoolBelow),
            withRole(items, Role.ARRAY),
            withRole(items, Role.UNSUPPORTED),
            disks.stream())
        .flatMap(candidates -> candidates)
        .findFirst()
        .orElseThrow()
        .name();
  }

  private static Stream<Item> withRole(List<Item> items, Role role) {
    return items.stream().filter(item -> item.role() == role);
  }

  /** The highest technology of each branch, for example "Thin LVM" and not also "LVM". */
  private static String technology(List<Item> items, int diskCount, ItemGraph itemGraph) {
    List<String> technologies =
        items.stream()
            .filter(item -> !item.technology().isEmpty())
            .filter(
                item ->
                    itemGraph.allAbove(item.id()).stream()
                        .allMatch(aboveId -> itemGraph.item(aboveId).technology().isEmpty()))
            .map(Item::technology)
            .distinct()
            .sorted()
            .toList();
    String text = technologies.isEmpty() ? "No pool" : String.join(", ", technologies);
    return diskCount > 1 ? text + " on " + diskCount + " disks" : text;
  }
}
