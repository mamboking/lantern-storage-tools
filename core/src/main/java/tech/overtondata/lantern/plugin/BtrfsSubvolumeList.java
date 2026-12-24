package tech.overtondata.lantern.plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;

/** Reads the text of {@code btrfs subvolume list -a -p -u -q}. */
final class BtrfsSubvolumeList {
  static final long TOP_LEVEL_ID = 5;
  private static final String ABSOLUTE_PREFIX = "<FS_TREE>/";
  private static final Pattern LINE =
      Pattern.compile(
          "ID (\\d+) gen \\d+ parent \\d+ top level (\\d+) parent_uuid (\\S+)\\s+uuid (\\S+)\\s+path"
              + " (.+)");

  private BtrfsSubvolumeList() {}

  static List<BtrfsSubvolume> parse(String listText) throws OutputNotUnderstoodException {
    Map<Long, Matcher> linesMap = new HashMap<>();
    List<Matcher> lines = new ArrayList<>();
    for (String lineText : listText.lines().filter(text -> !text.isBlank()).toList()) {
      Matcher line = LINE.matcher(lineText);
      if (!line.matches()) {
        throw new OutputNotUnderstoodException("Unknown line: " + lineText);
      }
      lines.add(line);
      linesMap.put(Long.valueOf(line.group(1)), line);
    }
    List<BtrfsSubvolume> subvolumes = new ArrayList<>();
    for (Matcher line : lines) {
      String originUuid = line.group(3).equals("-") ? "" : line.group(3);
      subvolumes.add(
          new BtrfsSubvolume(
              Long.parseLong(line.group(1)),
              fullPath(line, linesMap, lines.size()),
              line.group(4),
              originUuid));
    }
    return subvolumes;
  }

  /** A path without the prefix starts at the subvolume that the line names as its top level. */
  private static String fullPath(Matcher line, Map<Long, Matcher> linesMap, int stepsLeft)
      throws OutputNotUnderstoodException {
    String path = line.group(5);
    long topLevelId = Long.parseLong(line.group(2));
    if (path.startsWith(ABSOLUTE_PREFIX)) {
      return path.substring(ABSOLUTE_PREFIX.length());
    }
    if (topLevelId == TOP_LEVEL_ID) {
      return path;
    }
    Matcher topLevelLine = linesMap.get(topLevelId);
    if (topLevelLine == null || stepsLeft == 0) {
      throw new OutputNotUnderstoodException("Unknown top level: " + line.group());
    }
    return fullPath(topLevelLine, linesMap, stepsLeft - 1) + "/" + path;
  }
}
