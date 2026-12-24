package tech.overtondata.lantern.command;

import java.util.List;

/**
 * How the front end gets root.
 *
 * @param prefixWords the words in front of the command that needs root
 * @param cancelledExitCode the exit code if the user closes the password prompt
 */
public record RootPrompt(List<String> prefixWords, int cancelledExitCode) {
  public static final RootPrompt PKEXEC = new RootPrompt(List.of("pkexec"), 126);
  public static final RootPrompt SUDO = new RootPrompt(List.of("sudo"), 1);

  public RootPrompt {
    prefixWords = List.copyOf(prefixWords);
  }
}
