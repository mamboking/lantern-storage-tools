package tech.overtondata.lantern.command;

/** The user closed the password prompt. */
public class PromptCancelledException extends Exception {
  public PromptCancelledException() {
    super("The user closed the password prompt");
  }
}
