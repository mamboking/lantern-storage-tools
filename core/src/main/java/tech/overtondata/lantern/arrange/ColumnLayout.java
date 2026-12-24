package tech.overtondata.lantern.arrange;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tech.overtondata.lantern.model.Item;

/**
 * Gives each item a place in a grid, so that an item covers the columns of everything above it.
 *
 * <p>The method looks for a pivot, which is an item that all other items sit on or below. The pivot
 * spans all columns. The items above it and below it then share the same columns. The cells of a row
 * go from left to right.
 */
public record ColumnLayout(int columnCount, List<List<Cell>> rows) {

  public static ColumnLayout of(List<Layer> layers, ItemGraph itemGraph) {
    return new Placement(layers, itemGraph).place();
  }

  private static final class Placement {
    private final List<Layer> layers;
    private final ItemGraph itemGraph;
    private final ItemOrder itemOrder;
    private final Map<String, Integer> rowsMap = new HashMap<>();
    private final Map<String, Cell> cellsMap = new HashMap<>();

    Placement(List<Layer> layers, ItemGraph itemGraph) {
      this.layers = layers;
      this.itemGraph = itemGraph;
      this.itemOrder = new ItemOrder(itemGraph);
      for (int row = 0; row < layers.size(); row++) {
        for (Item item : layers.get(row).items()) {
          rowsMap.put(item.id(), row);
        }
      }
    }

    ColumnLayout place() {
      List<Item> allItems = layers.stream().flatMap(layer -> layer.items().stream()).toList();
      int columnCount = width(allItems);
      place(allItems, 0, columnCount);
      return new ColumnLayout(
          columnCount,
          layers.stream()
              .map(
                  layer ->
                      layer.items().stream()
                          .map(item -> cellsMap.get(item.id()))
                          .sorted(Comparator.comparingInt(Cell::column))
                          .toList())
              .toList());
    }

    private int width(List<Item> part) {
      return orderedComponents(part).stream().mapToInt(this::componentWidth).sum();
    }

    private int componentWidth(List<Item> component) {
      Optional<Item> pivot = findPivot(component);
      if (pivot.isEmpty()) {
        return itemsByRow(component).values().stream().mapToInt(List::size).max().orElse(1);
      }
      return Math.max(
          1,
          Math.max(
              width(itemsAbove(pivot.get(), component)),
              width(itemsBelow(pivot.get(), component))));
    }

    private void place(List<Item> part, int firstColumn, int columnCount) {
      List<List<Item>> components = orderedComponents(part);
      int widthLeft = width(part);
      int column = firstColumn;
      int columnsLeft = columnCount;
      for (List<Item> component : components) {
        int componentWidth = componentWidth(component);
        int share = columnsLeft * componentWidth / widthLeft;
        placeComponent(component, column, share);
        column += share;
        columnsLeft -= share;
        widthLeft -= componentWidth;
      }
    }

    private void placeComponent(List<Item> component, int firstColumn, int columnCount) {
      Optional<Item> pivot = findPivot(component);
      if (pivot.isPresent()) {
        String pivotId = pivot.get().id();
        cellsMap.put(pivotId, new Cell(pivotId, firstColumn, columnCount));
        place(itemsAbove(pivot.get(), component), firstColumn, columnCount);
        place(itemsBelow(pivot.get(), component), firstColumn, columnCount);
        return;
      }
      for (List<Item> rowItems : itemsByRow(component).values()) {
        for (int index = 0; index < rowItems.size(); index++) {
          int start = columnCount * index / rowItems.size();
          int end = columnCount * (index + 1) / rowItems.size();
          String itemId = rowItems.get(index).id();
          cellsMap.put(itemId, new Cell(itemId, firstColumn + start, end - start));
        }
      }
    }

    private Optional<Item> findPivot(List<Item> component) {
      return component.stream()
          .filter(
              candidate ->
                  component.stream().allMatch(item -> itemGraph.connected(candidate, item)))
          .findFirst();
    }

    private List<Item> itemsAbove(Item pivot, List<Item> component) {
      return component.stream()
          .filter(item -> itemGraph.allAbove(pivot.id()).contains(item.id()))
          .toList();
    }

    private List<Item> itemsBelow(Item pivot, List<Item> component) {
      return component.stream()
          .filter(item -> itemGraph.allBelow(pivot.id()).contains(item.id()))
          .toList();
    }

    private List<List<Item>> orderedComponents(List<Item> part) {
      return ItemGraph.connectedParts(part).stream()
          .sorted(Comparator.comparing(itemOrder::first, itemOrder))
          .toList();
    }

    private Map<Integer, List<Item>> itemsByRow(List<Item> component) {
      Map<Integer, List<Item>> itemsMap = new HashMap<>();
      for (Item item : component) {
        itemsMap.computeIfAbsent(rowsMap.get(item.id()), newRow -> new ArrayList<>()).add(item);
      }
      itemsMap.values().forEach(items -> items.sort(itemOrder));
      return itemsMap;
    }
  }
}
