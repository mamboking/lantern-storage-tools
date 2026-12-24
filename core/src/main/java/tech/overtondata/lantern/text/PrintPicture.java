package tech.overtondata.lantern.text;

import java.time.Clock;
import java.util.List;
import tech.overtondata.lantern.command.HostCommandRunner;
import tech.overtondata.lantern.command.RootPrompt;
import tech.overtondata.lantern.command.StorageAccess;
import tech.overtondata.lantern.session.NameStore;
import tech.overtondata.lantern.session.SessionState;
import tech.overtondata.lantern.session.StorageSession;
import tech.overtondata.lantern.session.UnlockOutcome;

/** Prints the storage of this computer. The option --unlock asks for the password with sudo. */
public final class PrintPicture {
  private PrintPicture() {}

  public static void main(String[] arguments) {
    HostCommandRunner commandRunner =
        new HostCommandRunner(StorageAccess.READ_ONLY, RootPrompt.SUDO);
    try (StorageSession session =
        new StorageSession(commandRunner, NameStore.inDataFolder(), Clock.systemDefaultZone())) {
      boolean unlock = List.of(arguments).contains("--unlock");
      SessionState sessionState = (unlock ? session.unlock() : session.refresh()).join();
      System.out.print(PicturePrinter.print(sessionState.storageView()));
      if (sessionState.unlockOutcome() instanceof UnlockOutcome.Failed(String errorText)) {
        System.err.println("The app could not unlock the details. " + errorText);
      }
    }
  }
}
