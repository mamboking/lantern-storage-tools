package tech.overtondata.lantern.view;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Mount;

/** Chooses the friendly name and the position of each place. */
final class PlaceNames {
  private static final Set<String> SYSTEM_FOLDERS = Set.of("/", "/sysroot");
  private static final Set<String> HOME_FOLDERS = Set.of("/home", "/var/home");
  private static final Comparator<String> SHORTEST_FIRST =
      Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder());

  private final Map<String, String> userNamesMap;

  /** The user names have the place key as their key. */
  PlaceNames(Map<String, String> userNamesMap) {
    this.userNamesMap = userNamesMap;
  }

  String nameOf(Item place) {
    String userName = userNamesMap.getOrDefault(place.placeKey(), "");
    if (!userName.isEmpty()) {
      return userName;
    }
    if (isSystem(place)) {
      return "System";
    }
    if (isHome(place)) {
      return "Home";
    }
    String mountPoint = mountPoints(place).getFirst();
    return mountPoint.substring(mountPoint.lastIndexOf('/') + 1);
  }

  /** Home, System, the others by name, and then everything that starts the computer. */
  Comparator<Item> placeOrder() {
    return Comparator.comparingInt(PlaceNames::position)
        .thenComparing(this::nameOf, String.CASE_INSENSITIVE_ORDER)
        .thenComparing(place -> mountPoints(place).getFirst());
  }

  /** The mounts of a place, with the shortest mount point first. */
  static List<Mount> sortedMounts(Item place) {
    return place.mounts().stream()
        .sorted(Comparator.comparing(Mount::mountPoint, SHORTEST_FIRST))
        .toList();
  }

  static List<String> mountPoints(Item place) {
    return sortedMounts(place).stream().map(Mount::mountPoint).toList();
  }

  private static int position(Item place) {
    if (isSystem(place)) {
      return 1;
    }
    if (isHome(place)) {
      return 0;
    }
    boolean startsTheComputer =
        mountPoints(place).stream()
            .anyMatch(mountPoint -> mountPoint.equals("/boot") || mountPoint.startsWith("/boot/"));
    return startsTheComputer ? 3 : 2;
  }

  private static boolean isSystem(Item place) {
    return mountPoints(place).stream().anyMatch(SYSTEM_FOLDERS::contains);
  }

  private static boolean isHome(Item place) {
    return mountPoints(place).stream().anyMatch(HOME_FOLDERS::contains);
  }
}
