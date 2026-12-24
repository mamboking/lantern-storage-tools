package tech.overtondata.lantern.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.sample.SampleRunner;

class StorageReaderTest {
  @Test
  void namesAMissingTool() {
    Picture picture =
        PictureTesting.lockedPicture(
            SampleRunner.of("this-computer")
                .with(ReadCommands.FINDMNT, 127, "", "env: 'findmnt': No such file or directory"));
    assertEquals(4, PictureTesting.itemsWithRole(picture, Role.DISK).size());
    assertEquals(
        List.of("The tool \"findmnt\" is not installed."),
        picture.problems().stream().map(Problem::message).toList());
    Item home = picture.item("filesystem:/dev/mapper/vg0-home");
    assertEquals("xfs, Not read", home.shortText());
    assertEquals(picture.problems(), home.problem().stream().toList());
  }

  @Test
  void reportsBrokenOutput() {
    Picture picture =
        PictureTesting.lockedPicture(
            SampleRunner.of("this-computer").with(ReadCommands.LSBLK, 0, "{", ""));
    assertTrue(picture.items().isEmpty());
    assertEquals(
        List.of("The app did not understand the output of \"lsblk\"."),
        picture.problems().stream().map(Problem::message).toList());
  }

  @Test
  void reportsAFailedAndASlowCommand() {
    Picture picture =
        PictureTesting.lockedPicture(
            SampleRunner.of("this-computer")
                .with(ReadCommands.LSBLK, 124, "", "")
                .with(ReadCommands.FINDMNT, 2, "", "broken"));
    assertEquals(
        List.of(
            new Problem("The command \"lsblk\" took longer than 30 seconds.", ""),
            new Problem("The command \"findmnt\" failed.", "broken")),
        picture.problems());
  }

  @Test
  void aCompleteReadHasNoProblems() {
    for (String setup : List.of("this-computer", "virtual-machine")) {
      assertEquals(List.of(), PictureTesting.lockedPicture(setup).problems());
      assertEquals(List.of(), PictureTesting.unlockedPicture(setup).problems());
    }
  }

  @Test
  void knowsIfThereIsSomethingToUnlock() throws Exception {
    assertTrue(StorageReader.withAllPlugins(SampleRunner.of("this-computer")).readBase().hasRootCommands());
    SampleRunner withoutLvm =
        SampleRunner.of("this-computer")
            .with(ReadCommands.LSBLK, 0, "{\"blockdevices\": []}", "")
            .with(ReadCommands.FINDMNT, 1, "", "");
    assertFalse(StorageReader.withAllPlugins(withoutLvm).readBase().hasRootCommands());
  }
}
