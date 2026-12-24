package tech.overtondata.lantern.command;

/** A tool printed something that the app cannot read. The app never guesses. */
public class OutputNotUnderstoodException extends Exception {
  public OutputNotUnderstoodException(String message) {
    super(message);
  }

  public OutputNotUnderstoodException(String message, Throwable cause) {
    super(message, cause);
  }
}
