package tech.overtondata.lantern.plugin;

import java.util.List;
import java.util.Optional;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.sample.SampleRunner;

/** Short ways to make a picture and to look into it. */
public final class PictureTesting {
  private PictureTesting() {}

  public static Picture lockedPicture(String setup) {
    return lockedPicture(SampleRunner.of(setup));
  }

  public static Picture lockedPicture(SampleRunner sampleRunner) {
    try {
      StorageReader storageReader = StorageReader.withAllPlugins(sampleRunner);
      return storageReader.assemble(storageReader.readBase(), Optional.empty());
    } catch (InterruptedException e) {
      throw new AssertionError(e);
    }
  }

  public static Picture unlockedPicture(String setup) {
    return unlockedPicture(SampleRunner.of(setup));
  }

  public static Picture unlockedPicture(SampleRunner sampleRunner) {
    try {
      StorageReader storageReader = StorageReader.withAllPlugins(sampleRunner);
      BaseReading baseReading = storageReader.readBase();
      return storageReader.assemble(baseReading, Optional.of(storageReader.readAsRoot(baseReading)));
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  /** The picture of devices that a test writes by hand. An empty text means: nothing is mounted. */
  static Picture basicPicture(String lsblkJson, String findmntJson) {
    return lockedPicture(
        SampleRunner.of("this-computer")
            .with(ReadCommands.LSBLK, 0, lsblkJson, "")
            .with(ReadCommands.FINDMNT, findmntJson.isEmpty() ? 1 : 0, findmntJson, ""));
  }

  static List<Item> itemsWithRole(Picture picture, Role role) {
    return picture.items().stream().filter(item -> item.role() == role).toList();
  }

  static List<Item> itemsAbove(Picture picture, String belowId, Role role) {
    return itemsWithRole(picture, role).stream()
        .filter(item -> item.below().contains(belowId))
        .toList();
  }

  /** The known text of a detail, or the state of the fact, for example "Locked[]". */
  static String detail(Picture picture, String itemId, String label) {
    return picture.item(itemId).details().stream()
        .filter(detail -> detail.label().equals(label))
        .map(
            detail ->
                detail.text() instanceof Fact.Known<String>(String text)
                    ? text
                    : detail.text().toString())
        .findFirst()
        .orElseThrow(() -> new AssertionError(itemId + " has no detail " + label));
  }
}
