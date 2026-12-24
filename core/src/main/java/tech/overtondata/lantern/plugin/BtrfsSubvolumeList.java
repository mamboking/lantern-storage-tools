package tech.overtondata.lantern.plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;

/** Reads the text of {@code btrfs subvolume list -a -p -u -q}. */
final class BtrfsSubvolumeList {
  static final long TOP_LEVEL_ID = 5;
  private static final String ABSOLUTE_PREFIX = "<FS_TREE>/";
  private static final Pattern LINE =
      Pattern.compile(
          "ID (\\d+) gen \\d+ parent \\d+ top level \\d+ parent_uuid (\\S+)\\s+uuid (\\S+)\\s+path"
              + " (.+)");

  private BtrfsSubvolumeList() {}

  static List<BtrfsSubvolume> parse(String listText) throws OutputNotUnderstoodException {
    List<BtrfsSubvolume> subvolumes = new ArrayList<>();
    for (String lineText : listText.lines().filter(text -> !text.isBlank()).toList()) {
      Matcher line = LINE.matcher(lineText);
      if (!line.matches()) {
        throw new OutputNotUnderstoodException("Unknown line: " + lineText);
      }
      String originUuid = line.group(2).equals("-") ? "" : line.group(2);
      subvolumes.add(
          new BtrfsSubvolume(
              Long.parseLong(line.group(1)), fullPath(line.group(4)), line.group(3), originUuid));
    }
    return subvolumes;
  }

  /** Each path starts at the top level of the filesystem, with or without the prefix. */
  private static String fullPath(String listedPath) {
    return listedPath.startsWith(ABSOLUTE_PREFIX)
        ? listedPath.substring(ABSOLUTE_PREFIX.length())
        : listedPath;
  }
}
