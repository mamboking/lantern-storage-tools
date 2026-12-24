package tech.overtondata.lantern.arrange;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import tech.overtondata.lantern.model.Item;

/** Works out the rows of a group from what sits on what. The files come first, the disk last. */
public final class LayerOrder {
  private final ItemGraph itemGraph;
  private final Map<String, LayerKey> layerKeysMap = new HashMap<>();
  private final Map<String, Integer> heightsMap = new HashMap<>();

  /**
   * Two items share a row if they have the same key.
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
    Map<LayerKey, Set<LayerKey>> keysAboveMap = new HashMap<>();
    itemsByKeyMap.keySet().forEach(layerKey -> keysAboveMap.put(layerKey, new HashSet<>()));
    for (Item item : items) {
      for (String belowId : item.below()) {
        keysAboveMap.get(layerKey(itemGraph.item(belowId))).add(layerKey(item));
      }
    }

    List<Layer> layers = new ArrayList<>();
    while (!keysAboveMap.isEmpty()) {
      LayerKey nextKey = nextKey(keysAboveMap, itemsByKeyMap);
      keysAboveMap.remove(nextKey);
      keysAboveMap.values().forEach(keysAbove -> keysAbove.remove(nextKey));
      layers.add(
          new Layer(
              nextKey.layerName(),
              itemsByKeyMap.get(nextKey).stream().sorted(new ItemOrder(itemGraph)).toList()));
    }
    return layers;
  }

  private LayerKey nextKey(
      Map<LayerKey, Set<LayerKey>> keysAboveMap, Map<LayerKey, List<Item>> itemsByKeyMap) {
    List<LayerKey> freeKeys =
        keysAboveMap.entrySet().stream()
            .filter(entry -> entry.getValue().isEmpty())
            .map(Map.Entry::getKey)
            .toList();
    if (freeKeys.isEmpty()) {
      // Two branches use the same layers in a different order, so no order is right for both.
      return highest(
          keysAboveMap.keySet(),
          layerKey ->
              itemsByKeyMap.get(layerKey).stream().mapToInt(this::height).average().orElse(0));
    }
    return highest(
        freeKeys,
        layerKey -> itemsByKeyMap.get(layerKey).stream().mapToInt(this::height).max().orElse(0));
  }

  private static LayerKey highest(
      Iterable<LayerKey> layerKeys, ToDoubleFunction<LayerKey> heightOfKey) {
    List<LayerKey> sortedKeys = new ArrayList<>();
    layerKeys.forEach(sortedKeys::add);
    sortedKeys.sort(
        Comparator.comparingDouble(heightOfKey)
            .reversed()
            .thenComparing(LayerKey::layerName)
            .thenComparing(Comparator.comparingInt(LayerKey::sameLayersBelow).reversed()));
    return sortedKeys.getFirst();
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
