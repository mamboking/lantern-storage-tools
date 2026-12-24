package tech.overtondata.lantern.plugin;

/**
 * A subvolume of a btrfs filesystem.
 *
 * @param path the path from the top level of the filesystem, without a slash at the start
 * @param originUuid the UUID of the subvolume that a snapshot came from, and otherwise empty
 */
record BtrfsSubvolume(long id, String path, String uuid, String originUuid) {
  boolean isSnapshot() {
    return !originUuid.isEmpty();
  }

  String lastFolder() {
    return path.substring(path.lastIndexOf('/') + 1);
  }

  /** The folder that contains this subvolume, in the form that findmnt uses. */
  String parentFolder() {
    int lastSlash = path.lastIndexOf('/');
    return lastSlash < 0 ? "/" : "/" + path.substring(0, lastSlash);
  }
}
