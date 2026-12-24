package tech.overtondata.lantern.command;

/** The storage access of the runner does not permit this command. */
public class CommandRejectedException extends RuntimeException {
  public CommandRejectedException(Command command) {
    super("The app is not allowed to run this command: " + command);
  }
}
