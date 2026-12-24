package tech.overtondata.lantern.arrange;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tech.overtondata.lantern.model.Item;

/** Works out the rows of a group from what sits on what. The files come first, the disk last. */
public final class LayerOrder {
  private final ItemGraph itemGraph;
  private final Map<String, LayerKey> layerKeysMap = new HashMap<>();
  private final Map<String, Integer> heightsMap = new HashMap<>();

  /**
   * Two items share a row if they have the same key and no item above them waits for a row.
   *
   * @param sameLayersBelow 1 for encryption that sits, through other layers, on encryption
   */
  private record LayerKey(String layerName, int sameLayersBelow) {}

  private LayerOrder(ItemGraph itemGraph) {
    this.itemGraph = itemGraph;
  }

  public static List<Layer> layers(ItemGroup itemGroup, ItemGraph itemGraph) {
    return new LayerOrder(itemGraph).order(itemGroup.items());
  }

  private List<Layer> order(List<Item> items) {
    Map<LayerKey, List<Item>> itemsByKeyMap = new HashMap<>();
    for (Item item : items) {
      itemsByKeyMap.computeIfAbsent(layerKey(item), newKey -> new ArrayList<>()).add(item);
    }
    Set<String> waitingIds = new HashSet<>(items.stream().map(Item::id).toList());
    List<Layer> layers = new ArrayList<>();
    while (!itemsByKeyMap.isEmpty()) {
      LayerKey nextKey = nextKey(itemsByKeyMap, waitingIds);
      List<Item> layerItems = freeItems(itemsByKeyMap.get(nextKey), waitingIds);
      layers.add(
          new Layer(
              nextKey.layerName(), layerItems.stream().sorted(new ItemOrder(itemGraph)).toList()));
      layerItems.forEach(item -> waitingIds.remove(item.id()));
      itemsByKeyMap.get(nextKey).removeAll(layerItems);
      itemsByKeyMap.values().removeIf(List::isEmpty);
    }
    return layers;
  }

  /** The items that can have a row now, because all items above them have a row. */
  private List<Item> freeItems(List<Item> items, Set<String> waitingIds) {
    return items.stream()
        .filter(item -> Collections.disjoint(itemGraph.allAbove(item.id()), waitingIds))
        .toList();
  }

  private boolean isComplete(List<Item> items, Set<String> waitingIds) {
    return freeItems(items, waitingIds).size() == items.size();
  }

  private LayerKey nextKey(Map<LayerKey, List<Item>> itemsByKeyMap, Set<String> waitingIds) {
    List<LayerKey> completeKeys =
        itemsByKeyMap.keySet().stream()
            .filter(layerKey -> isComplete(itemsByKeyMap.get(layerKey), waitingIds))
            .toList();
    if (!completeKeys.isEmpty()) {
      return highest(completeKeys, itemsByKeyMap);
    }
    // Two branches use the same layers in a different order, so one layer needs two rows. The best
    // layer to split is one that completes another layer.
    List<LayerKey> partlyFreeKeys =
        itemsByKeyMap.keySet().stream()
            .filter(layerKey -> !freeItems(itemsByKeyMap.get(layerKey), waitingIds).isEmpty())
            .toList();
    List<LayerKey> helpfulKeys =
        partlyFreeKeys.stream()
            .filter(layerKey -> completesAnotherLayer(layerKey, itemsByKeyMap, waitingIds))
            .toList();
    return highest(helpfulKeys.isEmpty() ? partlyFreeKeys : helpfulKeys, itemsByKeyMap);
  }

  private boolean completesAnotherLayer(
      LayerKey splitKey, Map<LayerKey, List<Item>> itemsByKeyMap, Set<String> waitingIds) {
    Set<String> stillWaitingIds = new HashSet<>(waitingIds);
    freeItems(itemsByKeyMap.get(splitKey), waitingIds)
        .forEach(item -> stillWaitingIds.remove(item.id()));
    return itemsByKeyMap.entrySet().stream()
        .anyMatch(
            entry ->
                !entry.getKey().equals(splitKey) && isComplete(entry.getValue(), stillWaitingIds));
  }

  private LayerKey highest(
      List<LayerKey> layerKeys, Map<LayerKey, List<Item>> itemsByKeyMap) {
    return layerKeys.stream()
        .min(
            Comparator.<LayerKey>comparingInt(
                    layerKey ->
                        itemsByKeyMap.get(layerKey).stream().mapToInt(this::height).max().orElse(0))
                .reversed()
                .thenComparing(LayerKey::layerName)
                .thenComparing(Comparator.comparingInt(LayerKey::sameLayersBelow).reversed()))
        .orElseThrow();
  }

  private LayerKey layerKey(Item item) {
    LayerKey knownKey = layerKeysMap.get(item.id());
    if (knownKey != null) {
      return knownKey;
    }
    int sameLayersBelow =
        itemGraph.allBelow(item.id()).stream()
            .map(itemGraph::item)
            .filter(belowItem -> belowItem.layerName().equals(item.layerName()))
            .mapToInt(belowItem -> layerKey(belowItem).sameLayersBelow() + 1)
            .max()
            .orElse(0);
    LayerKey layerKey = new LayerKey(item.layerName(), sameLayersBelow);
    layerKeysMap.put(item.id(), layerKey);
    return layerKey;
  }

  /** The number of layers on the longest path below an item. */
  private int height(Item item) {
    Integer knownHeight = heightsMap.get(item.id());
    if (knownHeight != null) {
      return knownHeight;
    }
    int height =
        item.below().stream()
            .mapToInt(belowId -> height(itemGraph.item(belowId)) + 1)
            .max()
            .orElse(0);
    heightsMap.put(item.id(), height);
    return height;
  }
}
