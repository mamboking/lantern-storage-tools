package tech.overtondata.lantern.plugin;

import java.util.List;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.device.MountEntry;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Gauge;
import tech.overtondata.lantern.model.Mount;

/** What the mounts of a filesystem say about it. */
final class MountFacts {
  static final int FILESYSTEM_WARNING_PERCENT = 90;
  private static final String INTERNAL_FOLDER = "/sysroot/ostree/";

  private MountFacts() {}

  /** The text for a filesystem without mounts. */
  static String withoutMountsText(DeviceTable deviceTable) {
    return deviceTable.mountsProblem().isPresent() ? "Not read" : "Not mounted";
  }

  /** Leaves out an internal address of Silverblue if another mount shows the same folder. */
  static List<Mount> visibleMounts(List<MountEntry> mounts) {
    return mounts.stream()
        .filter(
            mount ->
                !mount.mountPoint().startsWith(INTERNAL_FOLDER)
                    || mounts.stream()
                        .noneMatch(
                            other ->
                                other.folder().equals(mount.folder())
                                    && !other.mountPoint().startsWith(INTERNAL_FOLDER)))
        .map(mount -> new Mount(mount.mountPoint(), mount.folder()))
        .distinct()
        .toList();
  }

  /** No gauge if nothing is mounted, because only a mounted filesystem says how full it is. */
  static List<Gauge> filesystemGauges(List<MountEntry> mounts) {
    return mounts.stream()
        .limit(1)
        .map(
            mount ->
                new Gauge(
                    "filesystem", new Fact.Known<>(mount.usage()), FILESYSTEM_WARNING_PERCENT))
        .toList();
  }
}
