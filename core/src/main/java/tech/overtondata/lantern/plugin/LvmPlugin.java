package tech.overtondata.lantern.plugin;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.Device;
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

  /** The reports name the devices by path, so each path must still have the same content. */
  @Override
  public List<Command> stillValid(DeviceTable whenRead, DeviceTable now) {
    return uuidsByPathMap(whenRead).entrySet().containsAll(uuidsByPathMap(now).entrySet())
        ? rootCommands(now)
        : List.of();
  }

  private static Map<String, String> uuidsByPathMap(DeviceTable deviceTable) {
    return deviceTable.devices().stream()
        .filter(device -> device.contentType().equals(MEMBER_CONTENT))
        .collect(Collectors.toMap(Device::path, Device::uuid));
  }

  @Override
  public void addItems(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft) {
    new LvmPicture(deviceTable, outputs, draft).addItems();
  }
}
