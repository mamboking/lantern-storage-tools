package tech.overtondata.lantern.arrange;

import java.util.List;
import tech.overtondata.lantern.model.Item;

/** One row of the map. */
public record Layer(String layerName, List<Item> items) {}
