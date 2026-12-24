package tech.overtondata.lantern.arrange;

import java.util.List;
import tech.overtondata.lantern.model.Item;

/** A set of connected items, for example one pool with its disks and its volumes. */
public record ItemGroup(String id, String title, String technology, List<Item> items) {}
