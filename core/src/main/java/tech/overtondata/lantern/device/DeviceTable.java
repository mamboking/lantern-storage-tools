package tech.overtondata.lantern.device;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import tech.overtondata.lantern.command.OutputNotUnderstoodException;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.model.Usage;

/**
 * All block devices and all mounted filesystems of the computer.
 *
 * @param mountsProblem the reason why the app does not know what is mounted, and otherwise empty
 */
public record DeviceTable(
    List<Device> devices, List<MountEntry> mounts, Optional<Problem> mountsProblem) {
  private static final ObjectMapper JSON_READER = new ObjectMapper();
  private static final int START_UNIT_BYTES = 512;

  public DeviceTable {
    devices = List.copyOf(devices);
    mounts = List.copyOf(mounts);
  }

  public DeviceTable(List<Device> devices, List<MountEntry> mounts) {
    this(devices, mounts, Optional.empty());
  }

  /** Reads the output of {@code lsblk}, which repeats a device below each of its parents. */
  public static List<Device> parseDevices(String lsblkJson) throws OutputNotUnderstoodException {
    Map<String, JsonNode> deviceJsonMap = new LinkedHashMap<>();
    Map<String, Set<String>> parentPathsMap = new LinkedHashMap<>();
    for (JsonNode diskJson : readList(lsblkJson, "blockdevices")) {
      collectDevices(diskJson, "", deviceJsonMap, parentPathsMap);
    }
    List<Device> devices = new ArrayList<>();
    deviceJsonMap.forEach(
        (path, deviceJson) ->
            devices.add(readDevice(deviceJson, List.copyOf(parentPathsMap.get(path)))));
    return devices;
  }

  /** Reads the output of {@code findmnt}, which is empty if nothing is mounted. */
  public static List<MountEntry> parseMounts(String findmntJson)
      throws OutputNotUnderstoodException {
    List<MountEntry> mounts = new ArrayList<>();
    if (!findmntJson.isBlank()) {
      for (JsonNode mountJson : readList(findmntJson, "filesystems")) {
        collectMounts(mountJson, mounts);
      }
    }
    return mounts;
  }

  /** The devices that sit directly on this one. */
  public List<Device> children(String path) {
    return devices.stream().filter(device -> device.parentPaths().contains(path)).toList();
  }

  /** The mounts whose source is this device. If a source is unknown, the device number decides. */
  public List<MountEntry> mountsOf(Device device) {
    return mounts.stream()
        .filter(
            mount ->
                hasDevice(mount.source())
                    ? mount.source().equals(device.path())
                    : !mount.deviceNumber().isEmpty()
                        && mount.deviceNumber().equals(device.deviceNumber()))
        .toList();
  }

  private boolean hasDevice(String path) {
    return devices.stream().anyMatch(device -> device.path().equals(path));
  }

  private static JsonNode readList(String toolJson, String listName)
      throws OutputNotUnderstoodException {
    try {
      JsonNode listJson = JSON_READER.readTree(toolJson).path(listName);
      if (!listJson.isArray()) {
        throw new OutputNotUnderstoodException("The output has no list \"" + listName + "\"");
      }
      return listJson;
    } catch (JsonProcessingException e) {
      throw new OutputNotUnderstoodException("The output is not correct JSON", e);
    }
  }

  private static void collectDevices(
      JsonNode deviceJson,
      String parentPath,
      Map<String, JsonNode> deviceJsonMap,
      Map<String, Set<String>> parentPathsMap)
      throws OutputNotUnderstoodException {
    String path = text(deviceJson, "path");
    if (path.isEmpty()) {
      throw new OutputNotUnderstoodException("A device has no path");
    }
    deviceJsonMap.putIfAbsent(path, deviceJson);
    Set<String> parentPaths = parentPathsMap.computeIfAbsent(path, newPath -> new LinkedHashSet<>());
    if (!parentPath.isEmpty()) {
      parentPaths.add(parentPath);
    }
    for (JsonNode childJson : deviceJson.path("children")) {
      collectDevices(childJson, path, deviceJsonMap, parentPathsMap);
    }
  }

  private static Device readDevice(JsonNode deviceJson, List<String> parentPaths) {
    return new Device(
        text(deviceJson, "path"),
        text(deviceJson, "name"),
        text(deviceJson, "type"),
        deviceJson.path("size").asLong(),
        deviceJson.hasNonNull("start")
            ? OptionalLong.of(deviceJson.get("start").asLong() * START_UNIT_BYTES)
            : OptionalLong.empty(),
        text(deviceJson, "fstype"),
        text(deviceJson, "uuid"),
        text(deviceJson, "label"),
        deviceJson.hasNonNull("partn")
            ? OptionalInt.of(deviceJson.get("partn").asInt())
            : OptionalInt.empty(),
        text(deviceJson, "parttype"),
        text(deviceJson, "pttype"),
        text(deviceJson, "model").strip(),
        text(deviceJson, "vendor").strip(),
        text(deviceJson, "tran"),
        text(deviceJson, "maj:min").strip(),
        parentPaths);
  }

  private static void collectMounts(JsonNode mountJson, List<MountEntry> mounts) {
    mounts.add(
        new MountEntry(
            text(mountJson, "target"),
            text(mountJson, "source").replaceFirst("\\[.*]$", ""),
            text(mountJson, "fstype"),
            text(mountJson, "uuid"),
            text(mountJson, "fsroot"),
            text(mountJson, "options"),
            new Usage(
                mountJson.path("used").asLong(),
                mountJson.path("size").asLong(),
                mountJson.path("avail").asLong()),
            text(mountJson, "maj:min").strip()));
    for (JsonNode childJson : mountJson.path("children")) {
      collectMounts(childJson, mounts);
    }
  }

  private static String text(JsonNode itemJson, String fieldName) {
    return itemJson.hasNonNull(fieldName) ? itemJson.get(fieldName).asText() : "";
  }
}
