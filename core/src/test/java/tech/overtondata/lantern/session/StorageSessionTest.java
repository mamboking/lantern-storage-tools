package tech.overtondata.lantern.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tech.overtondata.lantern.command.Command;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.HostAccessException;
import tech.overtondata.lantern.command.PromptCancelledException;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.command.RootFailedException;
import tech.overtondata.lantern.sample.SampleRunner;
import tech.overtondata.lantern.view.PlaceTile;

class StorageSessionTest {
  private static final Path SAMPLE = Path.of("..", "samples", "this-computer");

  @TempDir Path folder;

  private final MovableClock clock = new MovableClock();
  private final PromptRunner promptRunner = new PromptRunner();
  private StorageSession session;

  private static final class MovableClock extends Clock {
    private Instant now = Instant.parse("2026-12-24T14:02:00Z");

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }

    void moveSeconds(long seconds) {
      now = now.plusSeconds(seconds);
    }
  }

  /** The sample of this computer, with a password prompt that a test controls. */
  private static final class PromptRunner extends SampleRunner {
    private final CountDownLatch promptOpened = new CountDownLatch(1);
    private volatile CountDownLatch answered = new CountDownLatch(0);
    private volatile boolean cancels;
    private volatile String failureText = "";
    private volatile boolean hasHostAccess = true;

    PromptRunner() {
      super(SAMPLE);
    }

    @Override
    public CommandOutput run(Command command) throws InterruptedException {
      if (!hasHostAccess) {
        throw new HostAccessException("Portal call failed");
      }
      return super.run(command);
    }

    @Override
    public List<CommandOutput> runAsRoot(List<Command> commands)
        throws InterruptedException, PromptCancelledException, RootFailedException {
      List<CommandOutput> rootOutputs = super.runAsRoot(commands);
      promptOpened.countDown();
      assertTrue(answered.await(10, TimeUnit.SECONDS));
      if (cancels) {
        throw new PromptCancelledException();
      }
      if (!failureText.isEmpty()) {
        throw new RootFailedException(failureText);
      }
      return rootOutputs;
    }
  }

  @BeforeEach
  void openSession() {
    session = new StorageSession(promptRunner, new NameStore(folder.resolve("names.json")), clock);
  }

  @AfterEach
  void closeSession() {
    session.close();
  }

  private static PlaceTile backup(SessionState sessionState) {
    return sessionState.storageView().places().stream()
        .filter(place -> place.name().equals("localbkup"))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void aRefreshKeepsTheUnlockedFacts() {
    SessionState unlocked = session.unlock().join();
    assertEquals(new UnlockOutcome.Unlocked(), unlocked.unlockOutcome());
    assertEquals(Optional.of(LocalTime.of(14, 2)), unlocked.unlockedAt());
    SessionState refreshed = session.refresh().join();
    assertEquals(1, promptRunner.rootCallCount());
    assertEquals("", backup(refreshed).lockedText());
    assertEquals(unlocked.unlockedAt(), refreshed.unlockedAt());
    assertEquals(new UnlockOutcome.NotAsked(), refreshed.unlockOutcome());
  }

  @Test
  void aCancelledPromptLeavesTheDetailsLocked() {
    promptRunner.cancels = true;
    SessionState cancelled = session.unlock().join();
    assertEquals(new UnlockOutcome.Cancelled(), cancelled.unlockOutcome());
    assertTrue(cancelled.unlockedAt().isEmpty());
    assertEquals("Unlock to see how full the pool is", backup(cancelled).lockedText());
  }

  @Test
  void aFailedUnlockKeepsTheOldFacts() {
    session.unlock().join();
    promptRunner.failureText = "broken";
    SessionState failed = session.unlock().join();
    assertEquals(new UnlockOutcome.Failed("broken"), failed.unlockOutcome());
    assertEquals("", backup(failed).lockedText());
    // The next answer does not report the same failure again.
    assertEquals(new UnlockOutcome.NotAsked(), session.refresh().join().unlockOutcome());
  }

  @Test
  void aSecondUnlockDuringThePromptAsksOnce() throws Exception {
    promptRunner.answered = new CountDownLatch(1);
    CompletableFuture<SessionState> first = session.unlock();
    CompletableFuture<SessionState> second = session.unlock();
    assertTrue(promptRunner.promptOpened.await(10, TimeUnit.SECONDS));
    promptRunner.answered.countDown();
    first.join();
    second.join();
    assertEquals(1, promptRunner.rootCallCount());
  }

  @Test
  void aRefreshWorksDuringThePrompt() throws Exception {
    promptRunner.answered = new CountDownLatch(1);
    CompletableFuture<SessionState> unlock = session.unlock();
    assertTrue(promptRunner.promptOpened.await(10, TimeUnit.SECONDS));
    SessionState refreshed = session.refresh().get(10, TimeUnit.SECONDS);
    assertEquals(7, refreshed.storageView().places().size());
    promptRunner.answered.countDown();
    assertEquals("", backup(unlock.join()).lockedText());
  }

  @Test
  void readAgainAsksAgain() {
    session.unlock().join();
    clock.moveSeconds(60);
    SessionState secondRead = session.unlock().join();
    assertEquals(2, promptRunner.rootCallCount());
    assertEquals(Optional.of(LocalTime.of(14, 3)), secondRead.unlockedAt());
  }

  @Test
  void anUnlockReadsTheDisksAgainFirst() {
    session.refresh().join();
    promptRunner.with(ReadCommands.LSBLK, 0, "{\"blockdevices\": []}", "");
    SessionState unlocked = session.unlock().join();
    assertTrue(unlocked.storageView().groups().isEmpty());
    assertEquals(0, promptRunner.rootCallCount());
  }

  @Test
  void aRecentReadIsNotRepeated() {
    SessionState first = session.refresh().join();
    clock.moveSeconds(4);
    assertSame(
        first.storageView(),
        session.refreshIfOlderThan(Duration.ofSeconds(5)).join().storageView());
    clock.moveSeconds(2);
    assertNotSame(
        first.storageView(),
        session.refreshIfOlderThan(Duration.ofSeconds(5)).join().storageView());
  }

  @Test
  void aRenameChangesThePictureWithoutANewRead() {
    SessionState first = session.refresh().join();
    String homeId = first.storageView().places().getFirst().itemId();
    String placeKey = first.storageView().pagesMap().get(homeId).placeKey();
    assertEquals(
        "R&D <2026>",
        session.rename(placeKey, "R&D <2026>").join().storageView().places().getFirst().name());
    assertEquals(
        "Home", session.rename(placeKey, "").join().storageView().places().getFirst().name());
  }

  @Test
  void missingAccessToTheComputerEndsTheRead() {
    promptRunner.hasHostAccess = false;
    CompletionException failure =
        assertThrows(CompletionException.class, () -> session.refresh().join());
    assertInstanceOf(HostAccessException.class, failure.getCause());
    // A later read works again.
    promptRunner.hasHostAccess = true;
    assertEquals(7, session.refresh().join().storageView().places().size());
  }

  @Test
  void theHintForMorePlacesDisappearsAfterTheUnlock() {
    StorageSession machineSession =
        new StorageSession(
            SampleRunner.of("virtual-machine"),
            new NameStore(folder.resolve("names.json")),
            clock);
    assertTrue(
        machineSession.refresh().join().storageView().morePlacesText().contains("btrfs"));
    assertEquals("", machineSession.unlock().join().storageView().morePlacesText());
    assertEquals("", session.refresh().join().storageView().morePlacesText());
    machineSession.close();
  }
}
