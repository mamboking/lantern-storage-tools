package tech.overtondata.lantern.plugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.CommandOutput;

/** The output of all commands that ran until now. */
public final class CommandOutputs {
  private final Map<Command, CommandOutput> commandOutputsMap = new HashMap<>();

  public CommandOutputs(List<CommandOutput> commandOutputs) {
    for (CommandOutput commandOutput : commandOutputs) {
      commandOutputsMap.put(commandOutput.command(), commandOutput);
    }
  }

  /** Empty means that the details are locked and nobody ran the command yet. */
  public Optional<CommandOutput> of(Command command) {
    return Optional.ofNullable(commandOutputsMap.get(command));
  }
}
