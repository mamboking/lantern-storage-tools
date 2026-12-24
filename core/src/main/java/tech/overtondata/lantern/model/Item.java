package tech.overtondata.lantern.model;

import java.util.List;
import java.util.Optional;

/**
 * One box in the picture, for example a disk, a volume group or a filesystem.
 *
 * @param id unique in the picture. A block device has its device path as ID.
 * @param layerName the native name of the layer, for example "Volume group"
 * @param technology empty unless the item is a pool, an array or unsupported
 * @param below the IDs of the items that this item sits on
 * @param mounts an item with mounts is a place
 * @param snapshotOf the name of the origin, if this item is a snapshot
 * @param placeKey the UUID of the filesystem, a colon, and the path of the subvolume
 * @param shortText the second line of the box in the map
 */
public record Item(
    String id,
    Role role,
    String layerName,
    String name,
    String address,
    String technology,
    long sizeBytes,
    List<String> below,
    List<Gauge> gauges,
    List<Detail> details,
    List<Mount> mounts,
    Fact<List<String>> snapshots,
    Optional<String> snapshotOf,
    String placeKey,
    String shortText,
    Optional<Problem> problem) {

  /** The reason of an item that cannot have snapshots. Any other reason means: not read. */
  public static final String NO_SNAPSHOTS = "No snapshots";

  public Item {
    below = List.copyOf(below);
    gauges = List.copyOf(gauges);
    details = List.copyOf(details);
    mounts = List.copyOf(mounts);
  }

  public boolean isPlace() {
    return !mounts.isEmpty();
  }

  /** The same item, but it sits on another item instead of the old one. */
  public Item withBelowReplaced(String oldId, String newId) {
    return toBuilder()
        .below(below.stream().map(id -> id.equals(oldId) ? newId : id).toList())
        .build();
  }

  /** A builder that starts with all facts of this item. */
  public Builder toBuilder() {
    return builder(id, role, layerName, name)
        .address(address)
        .technology(technology)
        .sizeBytes(sizeBytes)
        .below(below)
        .gauges(gauges)
        .details(details)
        .mounts(mounts)
        .snapshots(snapshots)
        .snapshotOf(snapshotOf)
        .placeKey(placeKey)
        .shortText(shortText)
        .problem(problem);
  }

  public static Builder builder(String id, Role role, String layerName, String name) {
    return new Builder(id, role, layerName, name);
  }

  public static final class Builder {
    private final String id;
    private final Role role;
    private final String layerName;
    private final String name;
    private String address = "";
    private String technology = "";
    private long sizeBytes;
    private List<String> below = List.of();
    private List<Gauge> gauges = List.of();
    private List<Detail> details = List.of();
    private List<Mount> mounts = List.of();
    private Fact<List<String>> snapshots = new Fact.NotAvailable<>(NO_SNAPSHOTS);
    private Optional<String> snapshotOf = Optional.empty();
    private String placeKey = "";
    private String shortText = "";
    private Optional<Problem> problem = Optional.empty();

    private Builder(String id, Role role, String layerName, String name) {
      this.id = id;
      this.role = role;
      this.layerName = layerName;
      this.name = name;
    }

    public Builder address(String address) {
      this.address = address;
      return this;
    }

    public Builder technology(String technology) {
      this.technology = technology;
      return this;
    }

    public Builder sizeBytes(long sizeBytes) {
      this.sizeBytes = sizeBytes;
      return this;
    }

    public Builder below(List<String> below) {
      this.below = below;
      return this;
    }

    public Builder gauges(List<Gauge> gauges) {
      this.gauges = gauges;
      return this;
    }

    public Builder details(List<Detail> details) {
      this.details = details;
      return this;
    }

    public Builder mounts(List<Mount> mounts) {
      this.mounts = mounts;
      return this;
    }

    public Builder snapshots(Fact<List<String>> snapshots) {
      this.snapshots = snapshots;
      return this;
    }

    public Builder snapshotOf(Optional<String> snapshotOf) {
      this.snapshotOf = snapshotOf;
      return this;
    }

    public Builder placeKey(String placeKey) {
      this.placeKey = placeKey;
      return this;
    }

    public Builder shortText(String shortText) {
      this.shortText = shortText;
      return this;
    }

    public Builder problem(Optional<Problem> problem) {
      this.problem = problem;
      return this;
    }

    public Item build() {
      return new Item(
          id,
          role,
          layerName,
          name,
          address,
          technology,
          sizeBytes,
          below,
          gauges,
          details,
          mounts,
          snapshots,
          snapshotOf,
          placeKey,
          shortText,
          problem);
    }
  }
}
