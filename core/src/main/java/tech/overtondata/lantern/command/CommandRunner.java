package tech.overtondata.lantern.command;

import java.util.List;

/** Runs commands on the computer whose storage the app shows. */
public interface CommandRunner {
  CommandOutput run(Command command) throws InterruptedException;

  /** Asks for the password once, and then runs all commands. The outputs have the same order. */
  List<CommandOutput> runAsRoot(List<Command> commands)
      throws InterruptedException, PromptCancelledException, RootFailedException;
}
