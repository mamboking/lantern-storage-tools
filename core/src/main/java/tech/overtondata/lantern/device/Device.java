package tech.overtondata.lantern.device;

import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;

/**
 * A block device from {@code lsblk}. A missing text is empty.
 *
 * @param type for example disk, part, crypt or lvm
 * @param contentType what the device contains, for example xfs or LVM2_member
 * @param deviceNumber the major and minor number, for example 8:1
 * @param parentPaths the paths of the devices that this device sits on
 */
public record Device(
    String path,
    String name,
    String type,
    long sizeBytes,
    OptionalLong startBytes,
    String contentType,
    String uuid,
    String label,
    OptionalInt partitionNumber,
    String partitionType,
    String partitionTableType,
    String model,
    String vendor,
    String connection,
    String deviceNumber,
    List<String> parentPaths) {

  /** The same device, without the links to these parents. */
  public Device withoutParents(Set<String> removedPaths) {
    return new Device(
        path,
        name,
        type,
        sizeBytes,
        startBytes,
        contentType,
        uuid,
        label,
        partitionNumber,
        partitionType,
        partitionTableType,
        model,
        vendor,
        connection,
        deviceNumber,
        parentPaths.stream().filter(parentPath -> !removedPaths.contains(parentPath)).toList());
  }
}
