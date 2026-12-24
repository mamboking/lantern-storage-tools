package tech.overtondata.lantern.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs harmless commands without root. The prefix "env" stands for a prompt that grants root. */
class HostCommandRunnerTest {
  private static final RootPrompt GRANTED = new RootPrompt(List.of("env"), 126);

  private final HostCommandRunner readOnlyRunner =
      new HostCommandRunner(StorageAccess.READ_ONLY, GRANTED);

  private static HostCommandRunner openRunner(RootPrompt rootPrompt, int limitSeconds) {
    return new HostCommandRunner(command -> true, rootPrompt, limitSeconds);
  }

  @Test
  void aReadOnlyRunnerRejectsAnUnlistedCommand() {
    assertThrows(
        CommandRejectedException.class,
        () -> readOnlyRunner.run(Command.of("lvremove", "vg0/home")));
  }

  @Test
  void aRootCallRejectsTheWholeListBeforeThePrompt(@TempDir Path folder) {
    Path startedFile = folder.resolve("prompt-started");
    RootPrompt fakePrompt =
        new RootPrompt(List.of("sh", "-c", "touch \"$0\"", startedFile.toString()), 126);
    HostCommandRunner runner = new HostCommandRunner(StorageAccess.READ_ONLY, fakePrompt);
    assertThrows(
        CommandRejectedException.class,
        () -> runner.runAsRoot(List.of(ReadCommands.LVS, Command.of("lvremove", "vg0/home"))));
    assertFalse(Files.exists(startedFile));
  }

  @Test
  void readsTheRealDisksOfThisComputer() throws Exception {
    CommandOutput disks = readOnlyRunner.run(ReadCommands.LSBLK);
    assertTrue(disks.succeeded(), disks.errorText());
    assertTrue(disks.output().contains("blockdevices"));
  }

  @Test
  void returnsTheOutputOfEachRootCommand() throws Exception {
    List<CommandOutput> commandOutputs =
        openRunner(GRANTED, 30)
            .runAsRoot(
                List.of(
                    Command.of("printf", "%s|", "two words", "$(id)"),
                    Command.of("printf", "%s", "Bücher\nsecond line"),
                    Command.of("false"),
                    Command.of("no-such-tool")));
    assertEquals(
        List.of("two words|$(id)|", "Bücher\nsecond line", "", ""),
        commandOutputs.stream().map(CommandOutput::output).toList());
    assertEquals(
        List.of(0, 0, 1, 127), commandOutputs.stream().map(CommandOutput::exitCode).toList());
    assertTrue(commandOutputs.get(3).toolMissing());
    assertTrue(commandOutputs.get(3).errorText().contains("no-such-tool"));
  }

  @Test
  void aCancelledPromptIsNotAnError() {
    RootPrompt cancelledPrompt = new RootPrompt(List.of("sh", "-c", "exit 126"), 126);
    assertThrows(
        PromptCancelledException.class,
        () -> openRunner(cancelledPrompt, 30).runAsRoot(List.of(Command.of("true"))));
  }

  @Test
  void aFailedRootCallCarriesTheErrorText() {
    RootPrompt brokenPrompt = new RootPrompt(List.of("sh", "-c", "echo broken >&2; exit 3"), 126);
    RootFailedException failure =
        assertThrows(
            RootFailedException.class,
            () -> openRunner(brokenPrompt, 30).runAsRoot(List.of(Command.of("true"))));
    assertTrue(failure.getMessage().contains("broken"));
  }

  @Test
  void aMissingPromptProgramIsAFailedUnlock() {
    RootPrompt missingPrompt = new RootPrompt(List.of("no-such-prompt"), 126);
    RootFailedException failure =
        assertThrows(
            RootFailedException.class,
            () -> openRunner(missingPrompt, 30).runAsRoot(List.of(Command.of("true"))));
    assertTrue(failure.getMessage().contains("no-such-prompt"));
  }

  @Test
  void aSlowCommandStopsAfterTheLimit() throws Exception {
    assertTrue(openRunner(GRANTED, 1).run(Command.of("sleep", "5")).timedOut());
  }

  @Test
  void aLongOutputDoesNotBlock() throws Exception {
    CommandOutput longOutput =
        openRunner(GRANTED, 30)
            .run(Command.of("sh", "-c", "head -c 300000 /dev/zero >&2; head -c 300000 /dev/zero"));
    assertEquals(300000, longOutput.output().length());
    assertEquals(300000, longOutput.errorText().length());
  }
}
