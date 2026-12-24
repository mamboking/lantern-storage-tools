package tech.overtondata.lantern.view;

import java.util.List;

/** One row of the map. The boxes go from left to right. */
public record LayerRow(String layerName, List<MapBox> boxes) {}
