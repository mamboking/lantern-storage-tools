package tech.overtondata.lantern.sample;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.CommandRunner;
import tech.overtondata.lantern.command.PromptCancelledException;
import tech.overtondata.lantern.command.RootFailedException;

/** Answers each command with the saved output of a real computer. */
public class SampleRunner implements CommandRunner {
  private final Map<Command, CommandOutput> normalOutputsMap = new HashMap<>();
  private final Map<Command, CommandOutput> rootOutputsMap = new HashMap<>();
  private final AtomicInteger rootCallCount = new AtomicInteger();

  public SampleRunner(Path folder) {
    try {
      JsonNode indexJson = new ObjectMapper().readTree(folder.resolve("index.json").toFile());
      for (JsonNode entryJson : indexJson) {
        List<String> words = new ArrayList<>();
        entryJson.get("words").forEach(wordJson -> words.add(wordJson.asText()));
        Command command = new Command(words);
        CommandOutput commandOutput =
            new CommandOutput(
                command,
                entryJson.get("exitCode").asInt(),
                Files.readString(folder.resolve(entryJson.get("outputFile").asText())),
                entryJson.get("errorText").asText());
        outputsMap(entryJson.get("root").asBoolean()).put(command, commandOutput);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** For tests, which run in the folder of a Maven module. */
  public static SampleRunner of(String setup) {
    return new SampleRunner(Path.of("..", "samples", setup));
  }

  /** Replaces the answer to one command that the sample already has. */
  public SampleRunner with(Command command, int exitCode, String output, String errorText) {
    Map<Command, CommandOutput> changedMap = outputsMap(rootOutputsMap.containsKey(command));
    answer(changedMap, command);
    changedMap.put(command, new CommandOutput(command, exitCode, output, errorText));
    return this;
  }

  public int rootCallCount() {
    return rootCallCount.get();
  }

  @Override
  public CommandOutput run(Command command) throws InterruptedException {
    return answer(normalOutputsMap, command);
  }

  @Override
  public List<CommandOutput> runAsRoot(List<Command> commands)
      throws InterruptedException, PromptCancelledException, RootFailedException {
    rootCallCount.incrementAndGet();
    return commands.stream().map(command -> answer(rootOutputsMap, command)).toList();
  }

  private Map<Command, CommandOutput> outputsMap(boolean root) {
    return root ? rootOutputsMap : normalOutputsMap;
  }

  private static CommandOutput answer(Map<Command, CommandOutput> outputsMap, Command command) {
    CommandOutput commandOutput = outputsMap.get(command);
    if (commandOutput == null) {
      throw new AssertionError("The sample does not have the command: " + command);
    }
    return commandOutput;
  }
}
