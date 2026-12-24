package tech.overtondata.lantern.command;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReadCommandsTest {
  @Test
  void permitsEachListedCommand() {
    List<Command> listedCommands =
        List.of(
            ReadCommands.LSBLK,
            ReadCommands.FINDMNT,
            ReadCommands.LVS,
            ReadCommands.VGS,
            ReadCommands.PVS,
            ReadCommands.btrfsSubvolumes("/mnt/my data"),
            ReadCommands.btrfsUsage("/mnt/my data"));
    for (Command command : listedCommands) {
      assertTrue(ReadCommands.permits(command), command.toString());
    }
  }

  @Test
  void rejectsACommandThatChangesStorage() {
    assertFalse(ReadCommands.permits(Command.of("lvremove", "x")));
    assertFalse(ReadCommands.permits(Command.of("btrfs", "subvolume", "delete", "/mnt")));
    assertFalse(ReadCommands.permits(Command.of("mkfs.xfs", "/dev/sda")));
  }

  @Test
  void rejectsAnExtraWord() {
    List<String> words = new ArrayList<>(ReadCommands.LVS.words());
    words.add("--config=x");
    assertFalse(ReadCommands.permits(new Command(words)));
  }

  @Test
  void rejectsAMountThatLooksLikeAnOption() {
    assertFalse(
        ReadCommands.permits(Command.of("btrfs", "filesystem", "usage", "--raw", "--help")));
  }

  /** A dead network share blocks each program that asks how full it is. */
  @Test
  void leavesOutNetworkFolders() {
    int typesPosition = ReadCommands.FINDMNT.words().indexOf("--types");
    String filesystemTypes = ReadCommands.FINDMNT.words().get(typesPosition + 1);
    assertTrue(filesystemTypes.startsWith("no"));
    assertTrue(List.of(filesystemTypes.substring(2).split(",")).containsAll(List.of("nfs", "nfs4", "cifs")));
  }
}
