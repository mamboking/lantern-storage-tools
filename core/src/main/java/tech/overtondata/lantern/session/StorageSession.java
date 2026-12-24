package tech.overtondata.lantern.session;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import tech.overtondata.lantern.command.CommandOutput;
import tech.overtondata.lantern.command.CommandRunner;
import tech.overtondata.lantern.command.PromptCancelledException;
import tech.overtondata.lantern.command.RootFailedException;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.plugin.BaseReading;
import tech.overtondata.lantern.plugin.StorageReader;
import tech.overtondata.lantern.view.StorageView;
import tech.overtondata.lantern.view.ViewBuilder;

/**
 * The storage picture from the start to the end of a front end.
 *
 * <p>The session reads in the background, on its own threads. The front end moves each answer to
 * its own thread. If the app cannot run commands on this computer, an answer ends with a
 * {@link tech.overtondata.lantern.command.HostAccessException}.
 */
public final class StorageSession implements AutoCloseable {
  private final StorageReader storageReader;
  private final NameStore nameStore;
  private final Clock clock;
  private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

  // The lock of this object protects all fields below.
  private Optional<BaseReading> baseReading = Optional.empty();
  private Optional<List<CommandOutput>> rootOutputs = Optional.empty();
  private Optional<LocalTime> unlockedAt = Optional.empty();
  private Optional<Instant> readAt = Optional.empty();
  private Optional<SessionState> currentState = Optional.empty();
  private Optional<CompletableFuture<SessionState>> openRefresh = Optional.empty();
  private Optional<CompletableFuture<SessionState>> openUnlock = Optional.empty();

  public StorageSession(CommandRunner commandRunner, NameStore nameStore, Clock clock) {
    this.storageReader = StorageReader.withAllPlugins(commandRunner);
    this.nameStore = nameStore;
    this.clock = clock;
  }

  /** Reads the storage again, without a password. Facts from the last unlock stay. */
  public synchronized CompletableFuture<SessionState> refresh() {
    if (openRefresh.isEmpty()) {
      CompletableFuture<SessionState> refresh = new CompletableFuture<>();
      openRefresh = Optional.of(refresh);
      start(refresh, this::readBase, () -> openRefresh = Optional.empty());
    }
    return openRefresh.orElseThrow();
  }

  /** Gives the current picture if it is new enough, and otherwise reads again. */
  public synchronized CompletableFuture<SessionState> refreshIfOlderThan(Duration age) {
    boolean recent =
        readAt.isPresent() && Duration.between(readAt.get(), clock.instant()).compareTo(age) <= 0;
    return recent && currentState.isPresent()
        ? CompletableFuture.completedFuture(currentState.get())
        : refresh();
  }

  /** Asks for the password, and reads the locked details. During the prompt, it asks only once. */
  public synchronized CompletableFuture<SessionState> unlock() {
    if (openUnlock.isEmpty()) {
      CompletableFuture<SessionState> unlock = new CompletableFuture<>();
      openUnlock = Optional.of(unlock);
      start(unlock, this::readAsRoot, () -> openUnlock = Optional.empty());
    }
    return openUnlock.orElseThrow();
  }

  /** Changes the name of a place in this app only. An empty name brings the automatic name back. */
  public CompletableFuture<SessionState> rename(String placeKey, String userName) {
    CompletableFuture<SessionState> rename = new CompletableFuture<>();
    start(
        rename,
        () -> {
          try {
            nameStore.saveName(placeKey, userName);
          } catch (IOException e) {
            throw new UncheckedIOException("The app could not save the name", e);
          }
          return newState();
        },
        () -> {});
    return rename;
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }

  /** Runs the work in the background. The cleanup happens before a caller sees the answer. */
  private void start(
      CompletableFuture<SessionState> answer, Callable<SessionState> work, Runnable cleanup) {
    executor.submit(
        () -> {
          SessionState sessionState;
          try {
            sessionState = work.call();
          } catch (Throwable e) {
            synchronized (this) {
              cleanup.run();
            }
            answer.completeExceptionally(e);
            return;
          }
          synchronized (this) {
            cleanup.run();
          }
          answer.complete(sessionState);
        });
  }

  private SessionState readBase() throws InterruptedException {
    BaseReading newReading = storageReader.readBase();
    synchronized (this) {
      baseReading = Optional.of(newReading);
      readAt = Optional.of(clock.instant());
      return newState();
    }
  }

  private SessionState readAsRoot() throws InterruptedException {
    BaseReading usedReading;
    synchronized (this) {
      usedReading = baseReading.orElse(null);
    }
    if (usedReading == null) {
      readBase();
      synchronized (this) {
        usedReading = baseReading.orElseThrow();
      }
    }
    UnlockOutcome unlockOutcome;
    try {
      List<CommandOutput> newOutputs = storageReader.readAsRoot(usedReading);
      synchronized (this) {
        rootOutputs = Optional.of(newOutputs);
        unlockedAt = Optional.of(LocalTime.now(clock));
      }
      unlockOutcome = new UnlockOutcome.Unlocked();
    } catch (PromptCancelledException e) {
      unlockOutcome = new UnlockOutcome.Cancelled();
    } catch (RootFailedException e) {
      unlockOutcome = new UnlockOutcome.Failed(e.getMessage());
    }
    SessionState sessionState = newState();
    return new SessionState(
        sessionState.storageView(), sessionState.unlockedAt(), unlockOutcome);
  }

  /** Builds the picture from the last readings. It never repeats the outcome of an old unlock. */
  private synchronized SessionState newState() {
    BaseReading usedReading = baseReading.orElseThrow();
    Picture picture = storageReader.assemble(usedReading, rootOutputs.orElse(List.of()));
    StorageView storageView =
        ViewBuilder.build(
            picture,
            nameStore.readNames(),
            usedReading.hasRootCommands(),
            rootOutputs.isPresent() ? "" : storageReader.lockedPlacesHint(usedReading));
    SessionState sessionState =
        new SessionState(storageView, unlockedAt, new UnlockOutcome.NotAsked());
    currentState = Optional.of(sessionState);
    return sessionState;
  }
}
