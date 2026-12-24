package tech.overtondata.lantern.view;

import java.util.List;
import java.util.Map;
import tech.overtondata.lantern.model.Problem;

/** All that the screens show. An empty text means: do not draw this part. */
public record StorageView(
    List<PlaceTile> places,
    List<GroupLine> groups,
    Map<String, ItemPage> pagesMap,
    boolean canUnlock,
    String morePlacesText,
    List<Problem> problems) {}
