package tech.overtondata.lantern.command;

import java.util.List;

/** A tool with its arguments. Each word goes to the tool as it is, without a shell. */
public record Command(List<String> words) {
  public Command {
    words = List.copyOf(words);
    if (words.isEmpty()) {
      throw new IllegalArgumentException("A command needs at least the name of a tool");
    }
  }

  public static Command of(String... words) {
    return new Command(List.of(words));
  }

  public String tool() {
    return words.getFirst();
  }

  @Override
  public String toString() {
    return String.join(" ", words);
  }
}
