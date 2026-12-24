package tech.overtondata.lantern.command;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** The only class that starts processes. In a Flatpak, it starts them outside the sandbox. */
public final class HostCommandRunner implements CommandRunner {
  private static final int LIMIT_SECONDS = 30;
  private static final boolean IN_FLATPAK = Files.exists(Path.of("/.flatpak-info"));
  private static final List<String> NO_ACCESS_TEXTS =
      List.of("Portal call failed", "org.freedesktop.DBus.Error.ServiceUnknown");

  private final Predicate<Command> permitted;
  private final RootPrompt rootPrompt;
  private final int limitSeconds;

  public HostCommandRunner(StorageAccess access, RootPrompt rootPrompt) {
    this(
        switch (access) {
          case READ_ONLY -> ReadCommands::permits;
        },
        rootPrompt,
        LIMIT_SECONDS);
  }

  /** For tests, which run other harmless commands. */
  HostCommandRunner(Predicate<Command> permitted, RootPrompt rootPrompt, int limitSeconds) {
    this.permitted = permitted;
    this.rootPrompt = rootPrompt;
    this.limitSeconds = limitSeconds;
  }

  private record ProcessEnd(int exitCode, String output, String errorText) {}

  @Override
  public CommandOutput run(Command command) throws InterruptedException {
    rejectUnlessPermitted(command);
    List<String> words = hostWords();
    words.addAll(
        List.of(
            "env", "LC_ALL=C", "timeout", "--kill-after=5", Integer.toString(limitSeconds)));
    words.addAll(command.words());
    ProcessEnd processEnd = start(words, ProcessBuilder.Redirect.from(new File("/dev/null")));
    return new CommandOutput(
        command, processEnd.exitCode(), processEnd.output(), processEnd.errorText());
  }

  @Override
  public List<CommandOutput> runAsRoot(List<Command> commands)
      throws InterruptedException, PromptCancelledException, RootFailedException {
    commands.forEach(this::rejectUnlessPermitted);
    List<String> words = hostWords();
    words.addAll(rootPrompt.prefixWords());
    words.addAll(
        List.of("sh", "-c", unlockScript(), "lantern", Integer.toString(limitSeconds)));
    for (Command command : commands) {
      words.add(Integer.toString(command.words().size()));
      words.addAll(command.words());
    }
    // The process inherits the standard input, because sudo reads the password from the terminal.
    ProcessEnd processEnd;
    try {
      processEnd = start(words, ProcessBuilder.Redirect.INHERIT);
    } catch (HostAccessException e) {
      // The app already read without root, so only the program for the prompt is missing.
      throw new RootFailedException(e.getMessage());
    }
    if (processEnd.exitCode() == rootPrompt.cancelledExitCode()) {
      throw new PromptCancelledException();
    }
    if (processEnd.exitCode() != 0) {
      throw new RootFailedException(processEnd.errorText());
    }
    return readUnlockLines(commands, processEnd);
  }

  private void rejectUnlessPermitted(Command command) {
    if (!permitted.test(command)) {
      throw new CommandRejectedException(command);
    }
  }

  private static List<String> hostWords() {
    return new ArrayList<>(IN_FLATPAK ? List.of("flatpak-spawn", "--host") : List.of());
  }

  private static List<CommandOutput> readUnlockLines(List<Command> commands, ProcessEnd processEnd)
      throws RootFailedException {
    List<String> lines = processEnd.output().lines().toList();
    if (lines.size() != commands.size()) {
      throw new RootFailedException(
          "Expected the output of %d commands, but got %d. %s"
              .formatted(commands.size(), lines.size(), processEnd.errorText()));
    }
    List<CommandOutput> commandOutputs = new ArrayList<>();
    for (int index = 0; index < lines.size(); index++) {
      String[] fields = lines.get(index).split(" ", -1);
      commandOutputs.add(
          new CommandOutput(
              commands.get(index),
              Integer.parseInt(fields[0]),
              decodeBase64(fields[1]),
              decodeBase64(fields[2])));
    }
    return commandOutputs;
  }

  private static String decodeBase64(String encodedText) {
    return new String(Base64.getDecoder().decode(encodedText), StandardCharsets.UTF_8);
  }

  private static ProcessEnd start(List<String> words, ProcessBuilder.Redirect standardInput)
      throws InterruptedException {
    Process process;
    try {
      process = new ProcessBuilder(words).redirectInput(standardInput).start();
    } catch (IOException e) {
      throw new HostAccessException("The app cannot start " + words.getFirst(), e);
    }
    try {
      // Reads both streams at the same time, so that a full pipe cannot block the process.
      CompletableFuture<String> output = readInBackground(process.getInputStream());
      CompletableFuture<String> errorText = readInBackground(process.getErrorStream());
      int exitCode = process.waitFor();
      ProcessEnd processEnd = new ProcessEnd(exitCode, output.join(), errorText.join());
      rejectMissingAccess(processEnd);
      return processEnd;
    } catch (InterruptedException e) {
      process.destroy();
      throw e;
    }
  }

  private static void rejectMissingAccess(ProcessEnd processEnd) {
    if (IN_FLATPAK
        && processEnd.exitCode() != 0
        && NO_ACCESS_TEXTS.stream().anyMatch(processEnd.errorText()::contains)) {
      throw new HostAccessException(processEnd.errorText());
    }
  }

  private static CompletableFuture<String> readInBackground(InputStream stream) {
    CompletableFuture<String> streamText = new CompletableFuture<>();
    Thread.ofVirtual()
        .start(
            () -> {
              try (stream) {
                streamText.complete(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
              } catch (IOException e) {
                streamText.completeExceptionally(e);
              }
            });
    return streamText;
  }

  private static String unlockScript() {
    try (InputStream script = HostCommandRunner.class.getResourceAsStream("unlock.sh")) {
      return new String(script.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
