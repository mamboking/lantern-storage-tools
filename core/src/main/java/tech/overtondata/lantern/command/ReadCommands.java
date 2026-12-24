package tech.overtondata.lantern.command;

import java.util.List;

/** The complete list of permitted commands. A new plug-in adds its commands here. */
public final class ReadCommands {
  public static final Command LSBLK =
      Command.of(
          "lsblk",
          "--json",
          "--bytes",
          "--output",
          "NAME,PATH,TYPE,SIZE,START,FSTYPE,UUID,LABEL,PARTN,PARTTYPE,PTTYPE,MODEL,VENDOR,TRAN,MAJ:MIN");

  /**
   * All filesystems that are not on the network. A network share is never on a disk of this
   * computer, and a dead one blocks each program that asks how full it is.
   */
  private static final String LOCAL_FILESYSTEMS =
      "nonfs,nfs4,cifs,smb3,smbfs,ceph,glusterfs,9p,afs,davfs,fuse.sshfs,fuse.rclone,fuse.s3fs,"
          + "fuse.ceph,fuse.glusterfs,fuse.davfs";

  public static final Command FINDMNT =
      Command.of(
          "findmnt",
          "--json",
          "--bytes",
          "--real",
          "--types",
          LOCAL_FILESYSTEMS,
          "--output",
          "TARGET,SOURCE,FSTYPE,UUID,FSROOT,OPTIONS,SIZE,USED,AVAIL,MAJ:MIN");

  public static final Command LVS =
      lvmReport(
          "lvs",
          "vg_name,lv_name,lv_dm_path,lv_size,segtype,pool_lv,origin,data_percent,metadata_percent,"
              + "lv_metadata_size,lv_active");

  public static final Command VGS = lvmReport("vgs", "vg_name,vg_size,vg_free");

  public static final Command PVS = lvmReport("pvs", "pv_name,vg_name,pv_size,pv_free");

  private static final List<Command> FIXED_COMMANDS = List.of(LSBLK, FINDMNT, LVS, VGS, PVS);

  private ReadCommands() {}

  public static Command btrfsSubvolumes(String mountPoint) {
    return Command.of("btrfs", "subvolume", "list", "-a", "-p", "-u", "-q", mountPoint);
  }

  public static Command btrfsUsage(String mountPoint) {
    return Command.of("btrfs", "filesystem", "usage", "--raw", mountPoint);
  }

  public static boolean permits(Command command) {
    if (FIXED_COMMANDS.contains(command)) {
      return true;
    }
    String lastWord = command.words().getLast();
    return lastWord.startsWith("/")
        && (command.equals(btrfsSubvolumes(lastWord)) || command.equals(btrfsUsage(lastWord)));
  }

  private static Command lvmReport(String tool, String columns) {
    return Command.of(
        tool, "--reportformat", "json", "--units", "b", "--nosuffix", "--options", columns);
  }
}
