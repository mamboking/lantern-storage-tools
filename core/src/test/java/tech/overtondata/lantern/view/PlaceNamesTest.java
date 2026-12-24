package tech.overtondata.lantern.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Role;

class PlaceNamesTest {
  private static Item place(String... mountPoints) {
    return Item.builder("fs" + String.join("", mountPoints), Role.FILESYSTEM, "Filesystem", "xfs")
        .mounts(Arrays.stream(mountPoints).map(mountPoint -> new Mount(mountPoint, "/")).toList())
        .placeKey("uuid:")
        .build();
  }

  private static String name(Item place) {
    return new PlaceNames(Map.of()).nameOf(place);
  }

  @Test
  void theUserNameWins() {
    assertEquals(
        "Archive", new PlaceNames(Map.of("uuid:", "Archive")).nameOf(place("/", "/home")));
  }

  @Test
  void usesTheFourRules() {
    assertEquals("System", name(place("/var", "/sysroot")));
    assertEquals("System", name(place("/")));
    assertEquals("Home", name(place("/var/home")));
    assertEquals("Home", name(place("/home")));
    assertEquals("media", name(place("/var/mnt/media/deep/copy", "/var/mnt/media")));
    assertEquals("my-data disk", name(place("/mnt/my-data disk")));
  }

  @Test
  void homeAndSystemComeFirstAndBootComesLast() {
    List<Item> places =
        new ArrayList<>(
            List.of(
                place("/boot"), place("/mnt/b"), place("/boot/efi"), place("/mnt/A"),
                place("/srv/b"), place("/"), place("/home")));
    PlaceNames placeNames = new PlaceNames(Map.of());
    places.sort(placeNames.placeOrder());
    assertEquals(
        List.of("/home", "/", "/mnt/A", "/mnt/b", "/srv/b", "/boot", "/boot/efi"),
        places.stream().map(place -> place.mounts().getFirst().mountPoint()).toList());
  }
}
