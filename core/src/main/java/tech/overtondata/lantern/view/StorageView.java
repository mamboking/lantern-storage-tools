package tech.overtondata.lantern.view;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import tech.overtondata.lantern.model.Problem;

/** All that the screens show. An empty text means: do not draw this part. */
public record StorageView(
    List<PlaceTile> places,
    List<GroupLine> groups,
    Map<String, ItemPage> pagesMap,
    boolean canUnlock,
    String morePlacesText,
    List<Problem> problems) {

  /** The group that has a box for this item in its map. */
  public Optional<GroupLine> groupOf(String itemId) {
    return groups.stream()
        .filter(
            group ->
                group.rows().stream()
                    .flatMap(row -> row.boxes().stream())
                    .anyMatch(box -> box.itemId().equals(itemId)))
        .findFirst();
  }
}
