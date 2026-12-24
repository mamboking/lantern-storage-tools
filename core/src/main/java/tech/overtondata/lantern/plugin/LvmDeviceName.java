package tech.overtondata.lantern.plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The parts of a device name such as {@code vg1--localbkup-localbkup}. LVM doubles each hyphen
 * that belongs to a name, and puts a single hyphen between the names.
 *
 * @param helper true for an internal device, for example the data of a thin pool
 */
record LvmDeviceName(String groupName, String volumeName, boolean helper) {
  private static final Pattern HELPER_ENDING =
      Pattern.compile(
          ".+_(tmeta|tdata|[rm]image_\\d+|rmeta_\\d+|mlog|[wi]?corig|iorig|imeta|cdata|cmeta|cvol"
              + "|cpool|pmspare|vdata)");

  static LvmDeviceName parse(String mapperName) {
    List<String> parts = new ArrayList<>();
    StringBuilder part = new StringBuilder();
    for (int position = 0; position < mapperName.length(); position++) {
      char character = mapperName.charAt(position);
      if (character != '-') {
        part.append(character);
      } else if (position + 1 < mapperName.length() && mapperName.charAt(position + 1) == '-') {
        part.append('-');
        position++;
      } else {
        parts.add(part.toString());
        part.setLength(0);
      }
    }
    parts.add(part.toString());
    String volumeName = parts.size() > 1 ? parts.get(1) : "";
    return new LvmDeviceName(
        parts.getFirst(),
        volumeName,
        parts.size() > 2 || HELPER_ENDING.matcher(volumeName).matches());
  }
}
