package tech.overtondata.lantern.plugin;

import static tech.overtondata.lantern.plugin.BasicPlugin.known;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import tech.overtondata.lantern.command.ReadCommands;
import tech.overtondata.lantern.device.Device;
import tech.overtondata.lantern.device.DeviceTable;
import tech.overtondata.lantern.model.Detail;
import tech.overtondata.lantern.model.Fact;
import tech.overtondata.lantern.model.Gauge;
import tech.overtondata.lantern.model.Item;
import tech.overtondata.lantern.model.Problem;
import tech.overtondata.lantern.model.Role;
import tech.overtondata.lantern.model.Usage;
import tech.overtondata.lantern.plugin.LvmReport.GroupRow;
import tech.overtondata.lantern.plugin.LvmReport.MemberRow;
import tech.overtondata.lantern.plugin.LvmReport.VolumeRow;
import tech.overtondata.lantern.view.SizeText;

/**
 * Builds the LVM part of one picture.
 *
 * <p>The device list says what exists now. The reports of the root commands can be older, so they
 * only add facts to groups that the device list still has.
 */
final class LvmPicture {
  private static final int POOL_WARNING_PERCENT = 80;
  private static final String VOLUME_LAYER = "Logical volume";
  private static final String POOL_LAYER = "Thin pool";

  private final DeviceTable deviceTable;
  private final PictureDraft draft;
  private final LvmReport<VolumeRow> volumeReport;
  private final LvmReport<GroupRow> groupReport;
  private final LvmReport<MemberRow> memberReport;

  private final Map<String, Device> devicesMap = new HashMap<>();

  /** The devices of the physical volumes of each group, by the name of the group. */
  private final Map<String, Set<String>> memberPathsMap = new LinkedHashMap<>();

  LvmPicture(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft) {
    this.deviceTable = deviceTable;
    this.draft = draft;
    volumeReport = LvmReport.volumes(outputs, ReadCommands.LVS, draft);
    groupReport = LvmReport.groups(outputs, ReadCommands.VGS, draft);
    memberReport = LvmReport.members(outputs, ReadCommands.PVS, draft);
    deviceTable.devices().forEach(device -> devicesMap.put(device.path(), device));
  }

  void addItems() {
    findGroups();
    for (Device device : deviceTable.devices()) {
      if (isMember(device)) {
        draft.claimContent(device.path());
        draft.add(member(device));
      }
    }
    memberPathsMap.keySet().forEach(groupName -> draft.add(group(groupName)));
    for (Device device : deviceTable.devices()) {
      if (device.type().equals("lvm")) {
        addVolumeOrPool(device);
      }
    }
    volumeReport.knownRows().forEach(this::addInactiveVolume);
    groupReport.knownRows().forEach(this::addUnusedSpace);
  }

  private void findGroups() {
    for (Device device : deviceTable.devices()) {
      if (device.type().equals("lvm")) {
        Set<String> memberPaths =
            memberPathsMap.computeIfAbsent(
                LvmDeviceName.parse(device.name()).groupName(), newGroup -> new LinkedHashSet<>());
        collectMembers(device, memberPaths);
      }
    }
    for (MemberRow memberRow : memberReport.knownRows()) {
      Device device = devicesMap.get(memberRow.devicePath());
      if (device != null && isMember(device) && !memberRow.groupName().isEmpty()) {
        memberPathsMap
            .computeIfAbsent(memberRow.groupName(), newGroup -> new LinkedHashSet<>())
            .add(device.path());
      }
    }
  }

  private static boolean isMember(Device device) {
    return device.contentType().equals(LvmPlugin.MEMBER_CONTENT);
  }

  /** Follows the internal devices of LVM down to the physical volumes. */
  private void collectMembers(Device device, Set<String> memberPaths) {
    for (Device parent : parents(device)) {
      if (isMember(parent)) {
        memberPaths.add(parent.path());
      } else if (parent.type().equals("lvm")) {
        collectMembers(parent, memberPaths);
      }
    }
  }

  private List<Device> parents(Device device) {
    return device.parentPaths().stream().map(devicesMap::get).toList();
  }

  private static String groupId(String groupName) {
    return "lvm-group:" + groupName;
  }

  private static String memberId(String devicePath) {
    return "lvm-member:" + devicePath;
  }

  private Item member(Device device) {
    Optional<String> groupName =
        memberPathsMap.entrySet().stream()
            .filter(entry -> entry.getValue().contains(device.path()))
            .map(Map.Entry::getKey)
            .findFirst();
    Fact<String> groupFact =
        groupName
            .<Fact<String>>map(Fact.Known::new)
            .orElseGet(() -> memberReport.rows().map(noRow -> "None"));
    List<Detail> details = new ArrayList<>(BasicPlugin.addressAndSize(device));
    details.add(new Detail("Volume group", groupFact));
    return Item.builder(
            memberId(device.path()), Role.POOL_MEMBER, "Physical volume", "Physical volume")
        .address(device.path())
        .sizeBytes(device.sizeBytes())
        .below(List.of(device.path()))
        .details(details)
        .shortText(SizeText.of(device.sizeBytes()))
        .problem(groupName.isPresent() ? Optional.empty() : memberReport.problem())
        .build();
  }

  private Item group(String groupName) {
    Set<String> memberPaths = memberPathsMap.get(groupName);
    Optional<GroupRow> groupRow =
        groupReport.knownRows().stream()
            .filter(row -> row.groupName().equals(groupName))
            .findFirst();
    Fact<Usage> usage =
        rowFact(
            groupReport,
            groupRow,
            row ->
                new Fact.Known<>(
                    new Usage(
                        row.sizeBytes() - row.freeBytes(), row.sizeBytes(), row.freeBytes())));
    return Item.builder(groupId(groupName), Role.POOL, "Volume group", groupName)
        .technology("LVM")
        .sizeBytes(groupRow.map(GroupRow::sizeBytes).orElse(0L))
        .below(memberPaths.stream().map(LvmPicture::memberId).toList())
        .gauges(List.of(new Gauge("volume group", usage, Gauge.NEVER)))
        .details(
            List.of(
                new Detail("Size", usage.map(known -> SizeText.of(known.totalBytes()))),
                new Detail("Not used", usage.map(known -> SizeText.of(known.freeBytes()))),
                known("Physical volumes", Integer.toString(memberPaths.size()))))
        .problem(groupReport.problem())
        .build();
  }

  private interface RowChange<R, T> {
    Fact<T> from(R row);
  }

  /** The fact from the row. If the report is known but has no such row, the row is too new. */
  private static <R, T> Fact<T> rowFact(
      LvmReport<R> report, Optional<R> row, RowChange<R, T> change) {
    if (row.isPresent()) {
      return change.from(row.get());
    }
    return switch (report.rows()) {
      case Fact.Known<List<R>> known -> new Fact.NotAvailable<>(LvmReport.NOT_READ);
      case Fact.Locked<List<R>> locked -> new Fact.Locked<>();
      case Fact.NotAvailable<List<R>>(String reason) -> new Fact.NotAvailable<>(reason);
    };
  }

  private void addVolumeOrPool(Device device) {
    LvmDeviceName deviceName = LvmDeviceName.parse(device.name());
    if (deviceName.helper()) {
      draft.claimDevice(device.path());
      if (isPoolHelper(device)) {
        addPool(poolPath(device), deviceName, device.sizeBytes());
      }
    } else if (isPoolDevice(device)) {
      addPool(device.path(), deviceName, device.sizeBytes());
    } else {
      draft.add(volume(device, deviceName));
    }
  }

  private static boolean isPoolHelper(Device device) {
    return device.name().endsWith("-tpool");
  }

  /** The device that carries the name of a pool. It sits on a helper device of the same pool. */
  private static boolean isPoolDevice(Device device) {
    String poolHelperPath = device.path() + "-tpool";
    String poolDataPath = device.path() + "_tdata";
    return device.parentPaths().contains(poolHelperPath)
        || device.parentPaths().contains(poolDataPath);
  }

  private static String poolPath(Device poolHelper) {
    return poolHelper.path().substring(0, poolHelper.path().length() - "-tpool".length());
  }

  private Optional<VolumeRow> volumeRow(String devicePath) {
    return volumeReport.knownRows().stream()
        .filter(row -> row.devicePath().equals(devicePath))
        .findFirst();
  }

  private void addPool(String poolPath, LvmDeviceName deviceName, long sizeBytes) {
    if (draft.contains(poolPath)) {
      return;
    }
    Optional<VolumeRow> poolRow = volumeRow(poolPath);
    draft.add(
        pool(
            poolPath,
            deviceName.groupName(),
            deviceName.volumeName(),
            sizeBytes,
            rowFact(volumeReport, poolRow, VolumeRow::dataUsage),
            rowFact(volumeReport, poolRow, VolumeRow::metadataUsage)));
  }

  private Item pool(
      String poolPath,
      String groupName,
      String poolName,
      long sizeBytes,
      Fact<Usage> dataUsage,
      Fact<Usage> metadataUsage) {
    return Item.builder(poolPath, Role.POOL, POOL_LAYER, poolName)
        .address(groupName + "/" + poolName)
        .technology("Thin LVM")
        .sizeBytes(sizeBytes)
        .below(List.of(groupId(groupName)))
        .gauges(
            List.of(
                new Gauge("pool", dataUsage, POOL_WARNING_PERCENT),
                new Gauge("pool metadata", metadataUsage, POOL_WARNING_PERCENT)))
        .details(
            List.of(
                known("Address", groupName + "/" + poolName),
                known("Size", SizeText.of(sizeBytes)),
                new Detail("Data", dataUsage.map(LvmPicture::percentText)),
                new Detail("Metadata", metadataUsage.map(LvmPicture::percentText))))
        .shortText(SizeText.of(sizeBytes))
        .problem(volumeReport.problem())
        .build();
  }

  private static String percentText(Usage usage) {
    return usage.percent() + "% of " + SizeText.of(usage.totalBytes());
  }

  private Item volume(Device device, LvmDeviceName deviceName) {
    Optional<String> poolPath = findPoolPath(device);
    return volume(
        device.path(),
        deviceName.groupName(),
        deviceName.volumeName(),
        device.sizeBytes(),
        poolPath,
        volumeRow(device.path()));
  }

  /** The thin pool below the volume. Empty for an ordinary volume. */
  private Optional<String> findPoolPath(Device device) {
    for (Device parent : parents(device)) {
      if (!parent.type().equals("lvm") || isMember(parent)) {
        continue;
      }
      if (isPoolHelper(parent)) {
        return Optional.of(poolPath(parent));
      }
      if (LvmDeviceName.parse(parent.name()).helper()) {
        Optional<String> poolPath = findPoolPath(parent);
        if (poolPath.isPresent()) {
          return poolPath;
        }
      }
    }
    return Optional.empty();
  }

  private Item volume(
      String volumePath,
      String groupName,
      String volumeName,
      long sizeBytes,
      Optional<String> poolPath,
      Optional<VolumeRow> volumeRow) {
    boolean thin = poolPath.isPresent();
    List<Detail> details = new ArrayList<>();
    details.add(known("Address", groupName + "/" + volumeName));
    details.add(known(thin ? "Promised size" : "Size", SizeText.of(sizeBytes)));
    if (thin) {
      Fact<Usage> realUsage = rowFact(volumeReport, volumeRow, VolumeRow::dataUsage);
      details.add(
          new Detail("Real size", realUsage.map(usage -> SizeText.of(usage.usedBytes()))));
    }
    details.add(known("Type", thin ? "Thin" : "Ordinary, not thin"));
    boolean inactive = volumeRow.isPresent() && !volumeRow.get().active();
    return Item.builder(volumePath, Role.VOLUME, VOLUME_LAYER, volumeName)
        .address(groupName + "/" + volumeName)
        .sizeBytes(sizeBytes)
        .below(List.of(poolPath.orElse(groupId(groupName))))
        .details(details)
        .snapshots(
            volumeReport.rows().map(volumeRows -> snapshotNames(volumeRows, groupName, volumeName)))
        .snapshotOf(volumeRow.map(VolumeRow::originName).filter(origin -> !origin.isEmpty()))
        .shortText(SizeText.of(sizeBytes) + (inactive ? ", not active" : ""))
        .problem(volumeReport.problem())
        .build();
  }

  private static List<String> snapshotNames(
      List<VolumeRow> volumeRows, String groupName, String volumeName) {
    return volumeRows.stream()
        .filter(row -> row.groupName().equals(groupName) && row.originName().equals(volumeName))
        .map(VolumeRow::volumeName)
        .sorted()
        .toList();
  }

  /** An active volume that the device list does not have was removed after the report. */
  private void addInactiveVolume(VolumeRow volumeRow) {
    if (volumeRow.active()
        || draft.contains(volumeRow.devicePath())
        || !memberPathsMap.containsKey(volumeRow.groupName())) {
      return;
    }
    if (volumeRow.isThinPool()) {
      addPool(
          volumeRow.devicePath(),
          new LvmDeviceName(volumeRow.groupName(), volumeRow.volumeName(), false),
          volumeRow.sizeBytes());
      return;
    }
    Optional<VolumeRow> poolRow =
        volumeReport.knownRows().stream()
            .filter(
                row ->
                    row.isThinPool()
                        && row.groupName().equals(volumeRow.groupName())
                        && row.volumeName().equals(volumeRow.poolName()))
            .findFirst();
    poolRow.filter(row -> !row.active()).ifPresent(this::addInactiveVolume);
    Optional<String> poolPath = poolRow.map(VolumeRow::devicePath);
    if (poolPath.isEmpty() || draft.contains(poolPath.get())) {
      draft.add(
          volume(
              volumeRow.devicePath(),
              volumeRow.groupName(),
              volumeRow.volumeName(),
              volumeRow.sizeBytes(),
              poolPath,
              Optional.of(volumeRow)));
    }
  }

  private void addUnusedSpace(GroupRow groupRow) {
    if (!memberPathsMap.containsKey(groupRow.groupName())
        || groupRow.freeBytes() < BasicPlugin.SMALLEST_GAP_BYTES) {
      return;
    }
    String belowId = groupId(groupRow.groupName());
    boolean hasPool =
        draft.items().stream()
            .anyMatch(item -> item.role() == Role.POOL && item.below().contains(belowId));
    draft.add(
        Item.builder(
                "unused:" + belowId,
                Role.UNUSED_SPACE,
                hasPool ? POOL_LAYER : VOLUME_LAYER,
                "Not used")
            .address("In " + groupRow.groupName())
            .sizeBytes(groupRow.freeBytes())
            .below(List.of(belowId))
            .details(List.of(known("Size", SizeText.of(groupRow.freeBytes()))))
            .shortText(SizeText.of(groupRow.freeBytes()))
            .build());
  }
}
