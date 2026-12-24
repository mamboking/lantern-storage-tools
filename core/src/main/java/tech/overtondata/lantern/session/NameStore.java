package tech.overtondata.lantern.session;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;

/** Keeps the names that the user gave to places, in one JSON file. */
public final class NameStore {
  private static final ObjectMapper JSON = new ObjectMapper();

  private final Path namesFile;

  public NameStore(Path namesFile) {
    this.namesFile = namesFile;
  }

  /** Uses the data folder of the user. In a Flatpak, this is the data folder of the app. */
  public static NameStore inDataFolder() {
    String dataHome = System.getenv("XDG_DATA_HOME");
    Path dataFolder =
        dataHome == null || dataHome.isEmpty()
            ? Path.of(System.getProperty("user.home"), ".local", "share")
            : Path.of(dataHome);
    return new NameStore(dataFolder.resolve("lantern-storage").resolve("names.json"));
  }

  /** The names by place key. If the file is unreadable, all places have their automatic names. */
  public synchronized Map<String, String> readNames() {
    try {
      return load();
    } catch (IOException e) {
      return Map.of();
    }
  }

  /** Saves a name. An empty name removes the entry. */
  public synchronized void saveName(String placeKey, String userName) throws IOException {
    Map<String, String> namesMap = load();
    if (userName.isBlank()) {
      namesMap.remove(placeKey);
    } else {
      namesMap.put(placeKey, userName.strip());
    }
    Files.createDirectories(namesFile.getParent());
    Path newFile = Files.createTempFile(namesFile.getParent(), "names", ".json");
    try {
      JSON.writerWithDefaultPrettyPrinter().writeValue(newFile.toFile(), namesMap);
      Files.move(
          newFile, namesFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(newFile);
    }
  }

  private Map<String, String> load() throws IOException {
    if (!Files.exists(namesFile)) {
      return new TreeMap<>();
    }
    try {
      return JSON.readValue(namesFile.toFile(), new TypeReference<TreeMap<String, String>>() {});
    } catch (JsonProcessingException e) {
      Files.move(
          namesFile,
          namesFile.resolveSibling(namesFile.getFileName() + ".broken"),
          StandardCopyOption.REPLACE_EXISTING);
      return new TreeMap<>();
    }
  }
}
