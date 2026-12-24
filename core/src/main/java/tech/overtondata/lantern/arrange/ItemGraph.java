package tech.overtondata.lantern.arrange;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Picture;

/** Answers what is above and what is below an item, through any number of layers. */
public final class ItemGraph {
  private final Map<String, Item> itemsMap = new LinkedHashMap<>();
  private final Map<String, Integer> positionsMap = new HashMap<>();
  private final Map<String, Set<String>> allBelowMap = new HashMap<>();
  private final Map<String, Set<String>> allAboveMap = new HashMap<>();

  public ItemGraph(Picture picture) {
    for (Item item : picture.items()) {
      positionsMap.put(item.id(), itemsMap.size());
      itemsMap.put(item.id(), item);
      allAboveMap.put(item.id(), new HashSet<>());
    }
    for (Item item : picture.items()) {
      collectBelow(item.id(), new HashSet<>());
    }
    allBelowMap.forEach(
        (itemId, belowIds) ->
            belowIds.forEach(belowId -> allAboveMap.get(belowId).add(itemId)));
  }

  private Set<String> collectBelow(String itemId, Set<String> openIds) {
    Set<String> knownIds = allBelowMap.get(itemId);
    if (knownIds != null) {
      return knownIds;
    }
    if (!openIds.add(itemId)) {
      throw new IllegalArgumentException("The item " + itemId + " sits on itself");
    }
    Set<String> belowIds = new HashSet<>();
    for (String belowId : itemsMap.get(itemId).below()) {
      belowIds.add(belowId);
      belowIds.addAll(collectBelow(belowId, openIds));
    }
    openIds.remove(itemId);
    allBelowMap.put(itemId, belowIds);
    return belowIds;
  }

  public Item item(String itemId) {
    return itemsMap.get(itemId);
  }

  /** The position of the item in the picture, which follows the order of the devices. */
  int position(String itemId) {
    return positionsMap.get(itemId);
  }

  public Set<String> allBelow(String itemId) {
    return Set.copyOf(allBelowMap.get(itemId));
  }

  public Set<String> allAbove(String itemId) {
    return Set.copyOf(allAboveMap.get(itemId));
  }

  /** True if one of the two items sits on the other, or if they are the same item. */
  boolean connected(Item first, Item second) {
    return first.equals(second)
        || allBelowMap.get(first.id()).contains(second.id())
        || allAboveMap.get(first.id()).contains(second.id());
  }

  /** Splits items into parts, so that no item of one part sits directly on an item of another. */
  static List<List<Item>> connectedParts(List<Item> items) {
    Map<String, List<Item>> partsMap = new LinkedHashMap<>();
    Map<String, String> partIdsMap = new HashMap<>();
    for (Item item : items) {
      partIdsMap.put(item.id(), item.id());
      partsMap.put(item.id(), List.of(item));
    }
    for (Item item : items) {
      for (String belowId : item.below()) {
        if (partIdsMap.containsKey(belowId)) {
          joinParts(partIdsMap.get(item.id()), partIdsMap.get(belowId), partsMap, partIdsMap);
        }
      }
    }
    // Keeps the order that the items had before the split.
    return partsMap.keySet().stream()
        .map(
            partId ->
                items.stream().filter(item -> partIdsMap.get(item.id()).equals(partId)).toList())
        .toList();
  }

  private static void joinParts(
      String firstPartId,
      String secondPartId,
      Map<String, List<Item>> partsMap,
      Map<String, String> partIdsMap) {
    if (firstPartId.equals(secondPartId)) {
      return;
    }
    List<Item> movedItems = partsMap.remove(secondPartId);
    movedItems.forEach(item -> partIdsMap.put(item.id(), firstPartId));
    List<Item> joinedItems = new ArrayList<>(partsMap.get(firstPartId));
    joinedItems.addAll(movedItems);
    partsMap.put(firstPartId, joinedItems);
  }
}
