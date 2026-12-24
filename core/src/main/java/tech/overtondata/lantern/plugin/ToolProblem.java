package tech.overtondata.lantern.plugin;

import java.util.Optional;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;
import tech.overtondata.lantern.model.Problem;

/** Explains to a person why the app could not use the output of a command. */
final class ToolProblem {
  private ToolProblem() {}

  /** Empty if the command succeeded. */
  static Optional<Problem> of(CommandOutput commandOutput) {
    if (commandOutput.succeeded()) {
      return Optional.empty();
    }
    String tool = commandOutput.command().tool();
    String message;
    if (commandOutput.toolMissing()) {
      message = "The tool \"%s\" is not installed.";
    } else if (commandOutput.timedOut()) {
      message = "The command \"%s\" took longer than 30 seconds.";
    } else {
      message = "The command \"%s\" failed.";
    }
    return Optional.of(new Problem(message.formatted(tool), commandOutput.errorText().strip()));
  }

  static Problem notUnderstood(CommandOutput commandOutput, OutputNotUnderstoodException reason) {
    return new Problem(
        "The app did not understand the output of \"%s\"."
            .formatted(commandOutput.command().tool()),
        reason.getMessage());
  }
}
