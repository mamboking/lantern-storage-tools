package tech.overtondata.lantern.plugin;

import java.util.List;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.device.DeviceTable;

/** Explains one storage technology. A plug-in names commands and reads text. It runs nothing. */
public interface StoragePlugin {
  /** The commands that work without root. */
  List<Command> commands();

  /** The commands that need root. Empty if the computer does not use this technology. */
  List<Command> rootCommands(DeviceTable deviceTable);

  void addItems(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft);

  /** The text below the places while the details are locked, if more places can exist. */
  default String lockedPlacesHint() {
    return "";
  }
}
