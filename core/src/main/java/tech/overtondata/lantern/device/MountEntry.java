package tech.overtondata.lantern.device;

import tech.overtondata.lantern.model.Usage;

/**
 * A mounted filesystem from {@code findmnt}.
 *
 * @param source the device path, without the folder that can follow it in brackets
 * @param folder the folder of the filesystem that appears at the mount point
 */
public record MountEntry(
    String mountPoint,
    String source,
    String filesystemType,
    String uuid,
    String folder,
    String options,
    Usage usage,
    String deviceNumber) {}
