package tech.overtondata.lantern.command;

/** What a command printed, and how it ended. */
public record CommandOutput(Command command, int exitCode, String output, String errorText) {
  private static final int TOOL_MISSING = 127;
  private static final int TIMED_OUT = 124;

  public boolean succeeded() {
    return exitCode == 0;
  }

  public boolean toolMissing() {
    return exitCode == TOOL_MISSING;
  }

  public boolean timedOut() {
    return exitCode == TIMED_OUT;
  }
}
