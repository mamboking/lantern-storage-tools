package tech.overtondata.lantern.plugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Problem;

/** The picture while the plug-ins add their items. */
public final class PictureDraft {
  private final Map<String, Item> itemsMap = new LinkedHashMap<>();
  private final List<Problem> problems = new ArrayList<>();
  private final Set<String> claimedDevicePaths = new HashSet<>();
  private final Set<String> claimedContentPaths = new HashSet<>();

  public void add(Item item) {
    if (itemsMap.putIfAbsent(item.id(), item) != null) {
      throw new IllegalArgumentException("The picture already has the item " + item.id());
    }
  }

  public void replace(Item item) {
    if (itemsMap.replace(item.id(), item) == null) {
      throw new IllegalArgumentException("The picture does not have the item " + item.id());
    }
  }

  public boolean contains(String id) {
    return itemsMap.containsKey(id);
  }

  public Optional<Item> find(String id) {
    return Optional.ofNullable(itemsMap.get(id));
  }

  List<Item> items() {
    return List.copyOf(itemsMap.values());
  }

  public void addProblem(Problem problem) {
    if (!problems.contains(problem)) {
      problems.add(problem);
    }
  }

  /** Says that a plug-in knows this device. An item with the device path as ID does the same. */
  public void claimDevice(String devicePath) {
    claimedDevicePaths.add(devicePath);
  }

  /** Says that a plug-in shows what is on this device, for example its filesystem. */
  public void claimContent(String devicePath) {
    claimedContentPaths.add(devicePath);
  }

  public boolean deviceClaimed(String devicePath) {
    return claimedDevicePaths.contains(devicePath) || contains(devicePath);
  }

  public boolean contentClaimed(String devicePath) {
    return claimedContentPaths.contains(devicePath);
  }

  public Picture finish() {
    return new Picture(List.copyOf(itemsMap.values()), problems);
  }
}
