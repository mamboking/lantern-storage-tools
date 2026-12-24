package tech.overtondata.lantern.plugin;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;

/**
 * Reads the text of {@code btrfs filesystem usage --raw}.
 *
 * @param dataProfile how btrfs stores the data, for example raid1
 * @param usedBytesByDeviceMap the bytes that btrfs reserved on each device
 */
record BtrfsUsage(String dataProfile, Map<String, Long> usedBytesByDeviceMap) {
  private static final Pattern SECTION = Pattern.compile("([A-Za-z+]+),(\\S+): Size:.*");
  private static final Pattern DEVICE_LINE = Pattern.compile("\\s+(.+?)\\s+(\\d+)");

  static BtrfsUsage parse(String usageText) throws OutputNotUnderstoodException {
    String dataProfile = "";
    Map<String, Long> usedBytesMap = new LinkedHashMap<>();
    boolean inSection = false;
    for (String lineText : usageText.lines().toList()) {
      Matcher section = SECTION.matcher(lineText);
      Matcher deviceLine = DEVICE_LINE.matcher(lineText);
      if (section.matches()) {
        inSection = true;
        if (section.group(1).startsWith("Data") && dataProfile.isEmpty()) {
          dataProfile = section.group(2).toLowerCase(Locale.ROOT);
        }
      } else if (inSection && deviceLine.matches()) {
        usedBytesMap.merge(deviceLine.group(1), Long.valueOf(deviceLine.group(2)), Long::sum);
      } else {
        inSection = false;
      }
    }
    if (dataProfile.isEmpty()) {
      throw new OutputNotUnderstoodException("The text has no section for the data");
    }
    return new BtrfsUsage(dataProfile, usedBytesMap);
  }
}
