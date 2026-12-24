package tech.overtondata.lantern.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NameStoreTest {
  @TempDir Path folder;

  @Test
  void aNameStaysAfterARestart() throws Exception {
    Path namesFile = folder.resolve("lantern-storage/names.json");
    new NameStore(namesFile).saveName("uuid:home/my docs", "R&D <2026>");
    assertEquals(
        Map.of("uuid:home/my docs", "R&D <2026>"), new NameStore(namesFile).readNames());
  }

  @Test
  void anEmptyNameRemovesTheEntry() throws Exception {
    NameStore nameStore = new NameStore(folder.resolve("names.json"));
    nameStore.saveName("uuid:", "Archive");
    nameStore.saveName("uuid:", " ");
    assertEquals(Map.of(), nameStore.readNames());
  }

  @Test
  void aBrokenNamesFileIsKeptAside() throws Exception {
    Path namesFile = folder.resolve("names.json");
    Files.writeString(namesFile, "{broken");
    assertEquals(Map.of(), new NameStore(namesFile).readNames());
    assertFalse(Files.exists(namesFile));
    assertEquals("{broken", Files.readString(folder.resolve("names.json.broken")));
  }

  @Test
  void aFileWithOtherContentIsKeptAsideToo() throws Exception {
    Path namesFile = folder.resolve("names.json");
    Files.writeString(namesFile, "[1, 2]");
    assertEquals(Map.of(), new NameStore(namesFile).readNames());
    assertTrue(Files.exists(folder.resolve("names.json.broken")));
  }
}
