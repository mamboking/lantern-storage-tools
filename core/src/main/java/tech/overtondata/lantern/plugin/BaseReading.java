package tech.overtondata.lantern.plugin;

import java.util.List;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.model.Problem;

/** Everything that the app read without root. */
public record BaseReading(
    List<CommandOutput> commandOutputs,
    DeviceTable deviceTable,
    List<Problem> problems,
    boolean hasRootCommands) {}
