package tech.overtondata.lantern.plugin;

import java.util.List;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.DeviceTable;

/** Shows ordinary and thin LVM. */
public final class LvmPlugin implements StoragePlugin {
  static final String MEMBER_CONTENT = "LVM2_member";

  @Override
  public List<Command> commands() {
    return List.of();
  }

  @Override
  public List<Command> rootCommands(DeviceTable deviceTable) {
    boolean usesLvm =
        deviceTable.devices().stream()
            .anyMatch(device -> device.contentType().equals(MEMBER_CONTENT));
    return usesLvm
        ? List.of(ReadCommands.LVS, ReadCommands.VGS, ReadCommands.PVS)
        : List.of();
  }

  @Override
  public void addItems(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft) {
    new LvmPicture(deviceTable, outputs, draft).addItems();
  }
}
