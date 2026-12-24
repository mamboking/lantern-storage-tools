package tech.overtondata.lantern.model;

import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

/** The storage of one computer: all items with the links between them. */
public record Picture(List<Item> items, List<Problem> problems) {
  public Picture {
    items = List.copyOf(items);
    problems = List.copyOf(problems);
    Set<String> itemIds = new HashSet<>();
    for (Item item : items) {
      if (!itemIds.add(item.id())) {
        throw new IllegalArgumentException("Two items have the ID " + item.id());
      }
    }
    for (Item item : items) {
      for (String belowId : item.below()) {
        if (!itemIds.contains(belowId)) {
          throw new IllegalArgumentException(item.id() + " sits on the unknown item " + belowId);
        }
      }
    }
  }

  public Item item(String id) {
    return items.stream()
        .filter(item -> item.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new NoSuchElementException("No item has the ID " + id));
  }
}
