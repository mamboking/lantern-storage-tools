package tech.overtondata.lantern.command;

/** The app cannot start commands on this computer. */
public class HostAccessException extends RuntimeException {
  public HostAccessException(String message) {
    super(message);
  }

  public HostAccessException(String message, Throwable cause) {
    super(message, cause);
  }
}
