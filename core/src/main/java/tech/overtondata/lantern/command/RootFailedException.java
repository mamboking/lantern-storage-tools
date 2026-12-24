package tech.overtondata.lantern.command;

/** The commands that need root did not run. The message has the error text. */
public class RootFailedException extends Exception {
  public RootFailedException(String message) {
    super(message);
  }
}
