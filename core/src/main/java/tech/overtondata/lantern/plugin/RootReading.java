package tech.overtondata.lantern.plugin;

import java.util.List;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.device.DeviceTable;

/**
 * Everything that the app read with root.
 *
 * @param deviceTable the devices and mounts at that time, which can change later
 */
public record RootReading(DeviceTable deviceTable, List<CommandOutput> commandOutputs) {
  public RootReading {
    commandOutputs = List.copyOf(commandOutputs);
  }
}
