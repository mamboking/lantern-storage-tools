package tech.overtondata.lantern.plugin;

import java.util.List;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.DeviceTable;

/** Shows disks, partitions, LUKS encryption, ordinary filesystems and unused space. */
public final class BasicPlugin implements StoragePlugin {
  @Override
  public List<Command> commands() {
    return List.of(ReadCommands.LSBLK, ReadCommands.FINDMNT);
  }

  @Override
  public List<Command> rootCommands(DeviceTable deviceTable) {
    return List.of();
  }

  @Override
  public void addItems(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft) {}
}
