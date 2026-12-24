package tech.overtondata.lantern.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;

class BtrfsSubvolumeListTest {
  private static List<String> paths(String listText) throws Exception {
    return BtrfsSubvolumeList.parse(listText).stream().map(BtrfsSubvolume::path).toList();
  }

  /** Real output for a filesystem that is mounted with "subvol=/root". */
  @Test
  void eachPathStartsAtTheTopLevel() throws Exception {
    assertEquals(
        List.of("root", "root/srv/nested", "root/srv/nested/deeper", "root/srv/nested-1"),
        paths(
            """
            ID 256 gen 31 parent 5 top level 5 parent_uuid -    uuid u1 path <FS_TREE>/root
            ID 260 gen 31 parent 256 top level 256 parent_uuid -    uuid u2 path root/srv/nested
            ID 261 gen 31 parent 260 top level 260 parent_uuid -    uuid u3 path <FS_TREE>/root/srv/nested/deeper
            ID 263 gen 31 parent 256 top level 256 parent_uuid u2 uuid u4 path root/srv/nested-1
            """));
  }

  @Test
  void keepsSpacesInAPath() throws Exception {
    assertEquals(
        List.of("my photos 2026"),
        paths("ID 256 gen 8 parent 5 top level 5 parent_uuid - uuid u1 path my photos 2026\n"));
  }

  @Test
  void readsTheOriginOfASnapshot() throws Exception {
    BtrfsSubvolume snapshot =
        BtrfsSubvolumeList.parse(
                "ID 260 gen 9 parent 5 top level 5 parent_uuid u1 uuid u2 path .snapshots/a-1")
            .getFirst();
    assertEquals(new BtrfsSubvolume(260, ".snapshots/a-1", "u2", "u1"), snapshot);
  }

  @Test
  void rejectsALineItDoesNotKnow() {
    assertThrows(
        OutputNotUnderstoodException.class, () -> BtrfsSubvolumeList.parse("ERROR: something"));
  }
}
