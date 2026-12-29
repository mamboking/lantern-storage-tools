package tech.overtondata.lantern.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PreferenceStoreTest {
  private static final Preferences DEFAULTS = new Preferences(Theme.SYSTEM, Zoom.PERCENT_100);
  private static final Preferences DARK_AND_LARGE = new Preferences(Theme.DARK, Zoom.PERCENT_125);

  @TempDir Path folder;

  private Preferences preferencesFrom(String fileJson) throws IOException {
    Path preferencesFile = folder.resolve("preferences.json");
    Files.writeString(preferencesFile, fileJson);
    return new PreferenceStore(preferencesFile).read();
  }

  @Test
  void aMissingFileGivesTheDefaults() {
    assertEquals(DEFAULTS, new PreferenceStore(folder.resolve("preferences.json")).read());
  }

  @Test
  void theChoicesStayAfterARestart() throws Exception {
    Path preferencesFile = folder.resolve("lantern-storage/preferences.json");
    new PreferenceStore(preferencesFile).save(DARK_AND_LARGE);
    assertEquals(DARK_AND_LARGE, new PreferenceStore(preferencesFile).read());
  }

  @Test
  void theFileIsEasyToRead() throws Exception {
    Path preferencesFile = folder.resolve("preferences.json");
    new PreferenceStore(preferencesFile).save(DARK_AND_LARGE);
    ObjectMapper objectMapper = new ObjectMapper();
    assertEquals(
        objectMapper.readTree("{\"theme\":\"dark\",\"zoomPercent\":125}"),
        objectMapper.readTree(preferencesFile.toFile()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "{broken", "null", "[1, 2]", "7"})
  void aDamagedFileGivesTheDefaults(String fileJson) throws Exception {
    assertEquals(DEFAULTS, preferencesFrom(fileJson));
  }

  @Test
  void anUnknownZoomKeepsTheTheme() throws Exception {
    assertEquals(
        new Preferences(Theme.DARK, Zoom.PERCENT_100),
        preferencesFrom("{\"theme\":\"dark\",\"zoomPercent\":5000}"));
  }

  @Test
  void anUnknownThemeKeepsTheZoom() throws Exception {
    assertEquals(
        new Preferences(Theme.SYSTEM, Zoom.PERCENT_150),
        preferencesFrom("{\"theme\":\"pink\",\"zoomPercent\":150}"));
  }

  @Test
  void aTextIsNotAZoom() throws Exception {
    assertEquals(DEFAULTS, preferencesFrom("{\"theme\":3,\"zoomPercent\":\"150\"}"));
  }

  @Test
  void aDamagedFileCanBeReplaced() throws Exception {
    Path preferencesFile = folder.resolve("preferences.json");
    Files.writeString(preferencesFile, "{broken");
    new PreferenceStore(preferencesFile).save(DARK_AND_LARGE);
    assertEquals(DARK_AND_LARGE, new PreferenceStore(preferencesFile).read());
  }

  @Test
  void aFailedSaveIsReported() throws Exception {
    Path normalFile = Files.writeString(folder.resolve("normal-file"), "");
    PreferenceStore preferenceStore = new PreferenceStore(normalFile.resolve("preferences.json"));
    assertThrows(IOException.class, () -> preferenceStore.save(DARK_AND_LARGE));
  }

  @Test
  void usesTheConfigurationFolder() {
    assertEquals(
        Path.of("/x/config"), PreferenceStore.configurationFolder("/x/config", "/home/me"));
    Path usualFolder = Path.of("/home/me/.config");
    assertEquals(usualFolder, PreferenceStore.configurationFolder(null, "/home/me"));
    assertEquals(usualFolder, PreferenceStore.configurationFolder("", "/home/me"));
    assertEquals(usualFolder, PreferenceStore.configurationFolder("relative", "/home/me"));
  }
}
