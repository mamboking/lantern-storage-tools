package tech.overtondata.lantern.session;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Optional;

/** Keeps the preferences of the user in one JSON file. */
public final class PreferenceStore {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String THEME = "theme";
  private static final String ZOOM_PERCENT = "zoomPercent";

  private final Path preferencesFile;

  public PreferenceStore(Path preferencesFile) {
    this.preferencesFile = preferencesFile;
  }

  /** Uses the configuration folder of the user. In a Flatpak, this is the folder of the app. */
  public static PreferenceStore inConfigurationFolder() {
    Path configurationFolder =
        configurationFolder(System.getenv("XDG_CONFIG_HOME"), System.getProperty("user.home"));
    return new PreferenceStore(
        configurationFolder.resolve("lantern-storage").resolve("preferences.json"));
  }

  /** The desktop standard says: ignore a relative path in the variable. */
  static Path configurationFolder(String configHome, String userHome) {
    return configHome == null || !Path.of(configHome).isAbsolute()
        ? Path.of(userHome, ".config")
        : Path.of(configHome);
  }

  /** A missing file, a damaged file or an unknown value gives the default. */
  public Preferences read() {
    JsonNode preferencesJson;
    try {
      preferencesJson = JSON.readTree(Files.readAllBytes(preferencesFile));
    } catch (IOException e) {
      return Preferences.DEFAULT;
    }
    return new Preferences(
        theme(preferencesJson.path(THEME)).orElse(Preferences.DEFAULT.theme()),
        zoom(preferencesJson.path(ZOOM_PERCENT)).orElse(Preferences.DEFAULT.zoom()));
  }

  private static Optional<Theme> theme(JsonNode themeJson) {
    return Arrays.stream(Theme.values())
        .filter(theme -> theme.fileName().equals(themeJson.textValue()))
        .findFirst();
  }

  private static Optional<Zoom> zoom(JsonNode zoomJson) {
    return zoomJson.isInt() ? Zoom.ofPercent(zoomJson.intValue()) : Optional.empty();
  }

  public void save(Preferences preferences) throws IOException {
    ObjectNode preferencesJson =
        JSON.createObjectNode()
            .put(THEME, preferences.theme().fileName())
            .put(ZOOM_PERCENT, preferences.zoom().percent());
    Files.createDirectories(preferencesFile.getParent());
    Path newFile = Files.createTempFile(preferencesFile.getParent(), "preferences", ".json");
    try {
      JSON.writerWithDefaultPrettyPrinter().writeValue(newFile.toFile(), preferencesJson);
      Files.move(
          newFile,
          preferencesFile,
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(newFile);
    }
  }
}
