package tech.overtondata.lantern.sample;

import java.util.ArrayList;
import java.util.List;
import tech.overtondata.lantern.model.Detail;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Gauge;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Mount;
import tech.overtondata.lantern.model.Picture;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.model.Usage;

/** Pictures of setups that no plug-in can read yet. They prove the shape of the model. */
public final class HandmadePictures {
  private static final long GIB = 1L << 30;

  private final List<Item> items = new ArrayList<>();

  private HandmadePictures() {}

  public static List<Picture> all() {
    return List.of(
        stratis(),
        raid(),
        zfs(),
        encryptionOnBothSides(),
        encryptionInBothOrders(),
        bootAndBtrfsOnTwoDisks());
  }

  public static Picture stratis() {
    HandmadePictures draft = new HandmadePictures();
    draft.add("/dev/sda", Role.DISK, "Disk", "Disk sda");
    draft.add("/dev/sdb", Role.DISK, "Disk", "Disk sdb");
    draft.items.add(
        draft
            .item("tank", Role.POOL, "Stratis pool", "tank", "/dev/sda", "/dev/sdb")
            .technology("Stratis")
            .details(List.of(new Detail("Encrypted", new Fact.Known<>("Yes"))))
            .build());
    draft.addPlace("files", "Stratis filesystem", "/srv/files", "tank");
    draft.addPlace("music", "Stratis filesystem", "/srv/music", "tank");
    return draft.finish();
  }

  public static Picture raid() {
    HandmadePictures draft = new HandmadePictures();
    for (String disk : List.of("/dev/sda", "/dev/sdb")) {
      draft.add(disk, Role.DISK, "Disk", "Disk " + disk);
      draft.add(disk + "1", Role.PARTITION, "Partition", "Partition 1", disk);
      draft.add("raid:" + disk, Role.POOL_MEMBER, "RAID member", "RAID member", disk + "1");
    }
    draft.items.add(
        draft
            .item("md0", Role.ARRAY, "RAID array", "md0", "raid:/dev/sda", "raid:/dev/sdb")
            .technology("Software RAID")
            .build());
    draft.add("pv", Role.POOL_MEMBER, "Physical volume", "Physical volume", "md0");
    draft.items.add(
        draft.item("vg", Role.POOL, "Volume group", "vg", "pv").technology("LVM").build());
    draft.add("lv", Role.VOLUME, "Logical volume", "archive", "vg");
    draft.addPlace("xfs", "Filesystem", "/srv/archive", "lv");
    return draft.finish();
  }

  public static Picture zfs() {
    HandmadePictures draft = new HandmadePictures();
    draft.add("/dev/sda", Role.DISK, "Disk", "Disk sda");
    draft.add("/dev/sdb", Role.DISK, "Disk", "Disk sdb");
    draft.add("mirror-0", Role.ARRAY, "Mirror", "mirror-0", "/dev/sda", "/dev/sdb");
    draft.items.add(
        draft.item("tank", Role.POOL, "ZFS pool", "tank", "mirror-0").technology("ZFS").build());
    draft.add("tank/vm", Role.VOLUME, "ZFS volume", "vm", "tank");
    draft.addPlace("ext4", "Filesystem", "/srv/vm", "tank/vm");
    draft.addPlace("tank/files", "ZFS filesystem", "/tank/files", "tank");
    return draft.finish();
  }

  public static Picture encryptionOnBothSides() {
    HandmadePictures draft = new HandmadePictures();
    draft.add("/dev/sda", Role.DISK, "Disk", "Disk sda");
    draft.add("luks-disk", Role.ENCRYPTION, "Encryption", "LUKS encryption", "/dev/sda");
    draft.add("pv", Role.POOL_MEMBER, "Physical volume", "Physical volume", "luks-disk");
    draft.items.add(
        draft.item("vg", Role.POOL, "Volume group", "vg", "pv").technology("LVM").build());
    draft.add("lv", Role.VOLUME, "Logical volume", "secret", "vg");
    draft.add("luks-volume", Role.ENCRYPTION, "Encryption", "LUKS encryption", "lv");
    draft.addPlace("ext4", "Filesystem", "/srv/secret", "luks-volume");
    return draft.finish();
  }

  /** The first partition has LVM on encryption. The second one has encryption on LVM. */
  public static Picture encryptionInBothOrders() {
    HandmadePictures draft = new HandmadePictures();
    draft.add("/dev/sda", Role.DISK, "Disk", "Disk sda");
    draft.add("/dev/sda1", Role.PARTITION, "Partition", "Partition 1", "/dev/sda");
    draft.add("/dev/sda2", Role.PARTITION, "Partition", "Partition 2", "/dev/sda");
    draft.add("luks1", Role.ENCRYPTION, "Encryption", "LUKS encryption", "/dev/sda1");
    draft.add("pv1", Role.POOL_MEMBER, "Physical volume", "Physical volume", "luks1");
    draft.add("vg1", Role.POOL, "Volume group", "vg1", "pv1");
    draft.add("lv1", Role.VOLUME, "Logical volume", "lv1", "vg1");
    draft.addPlace("ext4", "Filesystem", "/srv/one", "lv1");
    draft.add("pv2", Role.POOL_MEMBER, "Physical volume", "Physical volume", "/dev/sda2");
    draft.add("vg2", Role.POOL, "Volume group", "vg2", "pv2");
    draft.add("lv2", Role.VOLUME, "Logical volume", "lv2", "vg2");
    draft.add("luks2", Role.ENCRYPTION, "Encryption", "LUKS encryption", "lv2");
    draft.addPlace("xfs", "Filesystem", "/srv/two", "luks2");
    return draft.finish();
  }

  public static Picture bootAndBtrfsOnTwoDisks() {
    HandmadePictures draft = new HandmadePictures();
    draft.add("/dev/sda", Role.DISK, "Disk", "Disk sda");
    draft.add("/dev/sdb", Role.DISK, "Disk", "Disk sdb");
    draft.add("/dev/sda1", Role.PARTITION, "Partition", "Partition 1", "/dev/sda");
    draft.add("/dev/sda2", Role.PARTITION, "Partition", "Partition 2", "/dev/sda");
    draft.add("/dev/sdb1", Role.PARTITION, "Partition", "Partition 1", "/dev/sdb");
    draft.addPlace("efi", "Filesystem", "/boot/efi", "/dev/sda1");
    draft.items.add(
        draft
            .item("btrfs", Role.POOL, "Btrfs filesystem", "data", "/dev/sda2", "/dev/sdb1")
            .technology("Btrfs")
            .build());
    draft.addPlace("home", "Subvolume", "/home", "btrfs");
    draft.addPlace("root", "Subvolume", "/", "btrfs");
    return draft.finish();
  }

  private Item.Builder item(
      String id, Role role, String layerName, String name, String... belowIds) {
    return Item.builder(id, role, layerName, name)
        .address(id)
        .sizeBytes(100 * GIB)
        .below(List.of(belowIds));
  }

  private void add(String id, Role role, String layerName, String name, String... belowIds) {
    items.add(item(id, role, layerName, name, belowIds).build());
  }

  private void addPlace(String id, String layerName, String mountPoint, String belowId) {
    Usage usage = new Usage(10 * GIB, 100 * GIB, 90 * GIB);
    items.add(
        item(id, Role.FILESYSTEM, layerName, id, belowId)
            .mounts(List.of(new Mount(mountPoint, "/")))
            .gauges(List.of(new Gauge("filesystem", new Fact.Known<>(usage), 90)))
            .placeKey(id + ":")
            .build());
  }

  private Picture finish() {
    return new Picture(items, List.of());
  }
}
