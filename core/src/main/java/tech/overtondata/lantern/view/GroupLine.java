package tech.overtondata.lantern.view;

import java.util.List;

/** One line of "How it is put together", with the map of the group. */
public record GroupLine(
    String groupId,
    String title,
    String technology,
    String unusedText,
    String dangerText,
    int columnCount,
    List<LayerRow> rows) {}
