package tech.overtondata.lantern.view;

import java.util.Set;

/** One box of the map. The first column is 0. */
public record MapBox(
    String itemId,
    String name,
    String secondLine,
    boolean unusedSpace,
    boolean danger,
    int column,
    int columnSpan,
    Set<String> connectedIds,
    String accessibleText) {}
