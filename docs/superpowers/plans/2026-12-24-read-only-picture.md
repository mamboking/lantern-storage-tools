# Read-only Picture Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the first version of Lantern Storage, a GNOME app that shows the storage of a Linux computer and never changes it.

**Architecture:** The `core` module runs a fixed list of read commands. Three plug-ins turn the output into one graph of items. `core` then prepares finished screen data, with all names, texts, order and columns. The `app` module only draws that data with GTK 4 and libadwaita.

**Tech Stack:** Java 25, Maven, Jackson 2.23.1, JUnit 6.1.3, Java-GI 1.0.0-RC3 (`org.java-gi:adw`), Flatpak on `org.gnome.Platform` 51.

**Spec:** `docs/superpowers/specs/2026-12-24-read-only-picture-design.md`. Read it together with this plan. The approved screen is `docs/mockups/opening-screen/a-places.html`.

## Global Constraints

- Work on the branch `build/read-only-picture`, which starts at `design/first-version`. Do not push, merge or commit on `main`.
- The branch `spike/java-gi` is throwaway code. Read it for patterns. Do not copy it as it is.
- Maven group and Java package root: `tech.overtondata.lantern`. Application ID: `tech.overtondata.LanternStorage`. App name: `Lantern Storage`. License: `GPL-3.0-or-later`.
- Before each `mvn` command, run `export JAVA_HOME="$(mise where java@temurin-25.0.4+101.0.LTS)"`.
- `core` has no GNOME dependency. `app` contains no layer name of any technology (LVM, Btrfs, LUKS and so on).
- No code, test or script changes storage on this computer. Only `vm/setup-storage.sh` changes storage, and only inside the virtual machine.
- Only `HostCommandRunner` starts processes in the product code.
- Before you commit a sample, replace all UUIDs and serial numbers in it.
- Naming: name a thing for what it is. Do not use `out`, `result`, `found`, `node`, `value` or single letters. JSON trees and JSON text end in `Json`. Maps end in `Map`.
- Methods that only tests call are package-private.
- Screen text and documents: plain English, short sentences, active voice.
- Commit messages: plain English, and end with `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.
- Thresholds: thin pool data or metadata 80%, filesystem 90%, smallest gap 1 GiB, command limit 30 seconds, focus refresh after 5 seconds.
- Create GTK widgets only after `onActivate`. An earlier call crashes the whole JVM.

## Facts that we proved before this plan

- `Accessible.updateProperty(property, text)` is broken in Java-GI 1.0.0-RC3 and logs `Gtk-CRITICAL`. `updatePropertyValue` with a string `Value` works. Task 11 shows the code.
- An app can photograph its own window: `WidgetPaintable`, `Snapshot.toNode()`, `window.getRenderer().renderTexture(renderNode, null).saveToPng(path)`.
- `Gtk.styleContextAddProviderForDisplay` loads our CSS.
- The unlock script in Task 2 keeps spaces and `$(…)` in arguments as plain text, and returns the output of each command.
- `env` and `timeout` return 127 if a tool is missing. `timeout` returns 124 after the limit.
- QEMU 11 runs from the Virtual Machine Manager Flatpak without its window: `flatpak run --command=qemu-system-x86_64 org.virt_manager.virt-manager`. It has `/dev/kvm`, user networking and UEFI firmware.
- The Maven plug-in versions in Task 1 build and test with Java 25 and Maven 3.10.2.

## Decisions in this plan

These points refine the design. They do not change what a person sees.

- `Role` is an enum and `Fact` is a sealed type. The compiler rejects a `switch` expression that forgets a case for both. The rule is: no `default` branch in a switch over either one.
- `core` works out the order of the layers from what sits on what. A plug-in gives the layer names and the links. A fixed order cannot show both "LVM on encryption" and "encryption on LVM".
- A plug-in has no separate list of tools. The first word of each command names the tool, and exit code 127 shows that it is missing.
- All percentages round down. A place at 89.6% shows 89%, so a text of 90% always comes with the warning.
- Loop devices are hidden, because they are files and not disks.
- A mounted ZFS dataset has no block device in `lsblk`. It appears as a place in a group of its own, with the technology "Not supported yet".

## Review Focus

1. A btrfs subvolume that is mounted through several folders (Silverblue on btrfs) is one place, not several. Test in Task 7.
2. A disk that the user unplugs after "Unlock details" disappears at the next read. Old unlocked data does not bring it back. Test in Task 6.
3. A second activation of "Unlock details" or "Refresh" during the password prompt does not open a second prompt. Test in Task 10.
4. A computer with encryption on top of LVM, or both orders at once, shows each layer on the correct side. Test in Task 8.
5. Names such as `R&D <2026>` or `my-data disk` appear exactly as written. Tests in Tasks 6 and 11.

## File Structure

```
pom.xml                         parent: versions of plug-ins and libraries
core/src/main/java/tech/overtondata/lantern/
  model/                        Role, Fact, Usage, Gauge, Detail, Mount, Item, Problem, Picture
  command/                      Command, CommandOutput, CommandRunner, HostCommandRunner,
                                ReadCommands, StorageAccess, RootPrompt, exceptions
  device/                       Device, MountEntry, DeviceTable (reads lsblk and findmnt)
  plugin/                       StoragePlugin, CommandOutputs, PictureDraft,
                                BasicPlugin, LvmPlugin, LvmDeviceName, BtrfsPlugin,
                                BtrfsSubvolumeList, BtrfsUsage, StorageReader
  arrange/                      ItemGraph, Grouping, LayerOrder, ColumnLayout
  view/                         StorageView and its records, ViewBuilder, PlaceNames, SizeText
  session/                      StorageSession, NameStore
  text/                         PicturePrinter, PrintPicture (main class)
core/src/main/resources/tech/overtondata/lantern/command/unlock.sh
core/src/test/java/…            tests, SampleRunner, SampleRecorder (shared as a test jar)
samples/<setup>/                saved output of real tools, with index.json
app/src/main/java/tech/overtondata/lantern/app/
  LanternApp, MainWindow, OpeningPage, PlaceTileButton, GroupMap, ItemPageView,
  RenameDialog, MessagePage, Screen (thread and label helpers)
app/src/main/resources/tech/overtondata/lantern/app/lantern.css
app/src/test/java/…/SampleApp   opens the app on a saved sample; not in the package
vm/                             start.sh, setup-storage.sh, stop.sh, record.sh, README.md
flatpak/                        build.sh, desktop file, metainfo, icons
README.md, LICENSE
```

---

### Task 1: Project skeleton and model

**Files:**
- Create: `pom.xml`, `core/pom.xml`, `LICENSE` (full GPL 3 text), all files of `core/.../model/`
- Test: `core/src/test/java/tech/overtondata/lantern/model/GaugeTest.java`, `PictureTest.java`

**Interfaces:**
- Produces:

```java
public enum Role { DISK, PARTITION, ENCRYPTION, ARRAY, POOL_MEMBER, POOL, VOLUME, FILESYSTEM, UNUSED_SPACE, UNSUPPORTED }

public sealed interface Fact<T> {
  record Known<T>(T content) implements Fact<T> {}
  record Locked<T>() implements Fact<T> {}
  record NotAvailable<T>(String reason) implements Fact<T> {}
  <R> Fact<R> map(Function<T, R> change);   // Locked and NotAvailable stay as they are
}
public record Usage(long usedBytes, long totalBytes, long freeBytes) {
  int percent();                            // rounds down; 0 if totalBytes is 0
}
/** Something that can fill up. The subject completes "The … is almost full". */
public record Gauge(String subject, Fact<Usage> usage, int warningPercent) {
  static final int NEVER = 101;
  boolean almostFull();                     // false if the usage is not Known
}
public record Detail(String label, Fact<String> text) {}
public record Mount(String mountPoint, String folder) {}
public record Problem(String message, String errorText) {}

public record Item(
    String id, Role role, String layerName, String name, String address, String technology,
    long sizeBytes, List<String> below, List<Gauge> gauges, List<Detail> details,
    List<Mount> mounts, Fact<List<String>> snapshots, Optional<String> snapshotOf,
    String placeKey, String shortText, Optional<Problem> problem) {
  static Builder builder(String id, Role role, String layerName, String name);
}
public record Picture(List<Item> items, List<Problem> problems) {
  Item item(String id);                     // NoSuchElementException if unknown
}
```

- Rules for `Item`: `below` lists the IDs that it sits on. A block device item has its device path as ID. An item with mounts is a place. `placeKey` is `<filesystem UUID>:<subvolume path>`, with an empty path for an ordinary filesystem. `technology` is empty unless the item is a pool, an array or unsupported. `shortText` is the second line of the box in the map, for example `xfs` or `unlocked`.
- `Item.Builder` has one method for each remaining component, with the same name. Defaults: empty text, 0, empty list, empty `Optional`, and `NotAvailable("No snapshots")` for `snapshots`.
- The `Picture` constructor rejects duplicate IDs and `below` links to unknown IDs with `IllegalArgumentException`.

- [ ] **Step 1: Create the branch and the Maven files**

```bash
git switch -c build/read-only-picture design/first-version
```

`pom.xml`: `tech.overtondata.lantern:lantern-storage:0.1.0`, packaging `pom`, module `core`, `maven.compiler.release` 25, UTF-8. Pin these plug-ins: compiler 3.16.0, surefire 3.7.0, jar 3.5.0, dependency 3.11.0, assembly 3.8.0. `core/pom.xml`: Jackson `jackson-databind` 2.23.1, `junit-jupiter` 6.1.3 with test scope, a `test-jar` execution of the jar plug-in, and a `copy-dependencies` execution that puts the runtime jars in `target/lib`. Add `.idea/` to `.gitignore`.

- [ ] **Step 2: Write the failing tests**

```java
@Test void aPercentageRoundsDown() {
  assertEquals(89, new Usage(896, 1000, 104).percent());
}
@Test void aGaugeWarnsAtItsThreshold() {
  assertTrue(new Gauge("pool", new Known<>(new Usage(80, 100, 20)), 80).almostFull());
  assertFalse(new Gauge("pool", new Known<>(new Usage(799, 1000, 201)), 80).almostFull());
}
@Test void aLockedGaugeDoesNotClaimAnything() {
  assertFalse(new Gauge("pool", new Locked<>(), 80).almostFull());
}
@Test void aPictureRejectsALinkToAnUnknownItem() {
  Item volume = Item.builder("a", Role.VOLUME, "Logical volume", "a").below(List.of("b")).build();
  assertThrows(IllegalArgumentException.class, () -> new Picture(List.of(volume), List.of()));
}
```

- [ ] **Step 3: Run `mvn -B -q test`.** Expected: compilation failure, because the model does not exist.
- [ ] **Step 4: Write the model with the signatures above.**
- [ ] **Step 5: Run `mvn -B test`.** Expected: `BUILD SUCCESS`, 4 tests.
- [ ] **Step 6: Commit** with the message `Add the project skeleton and the storage model`.

---

### Task 2: The command runner

**Files:**
- Create: all files of `core/.../command/`, `core/src/main/resources/tech/overtondata/lantern/command/unlock.sh`
- Test: `core/src/test/java/tech/overtondata/lantern/command/ReadCommandsTest.java`, `HostCommandRunnerTest.java`

**Interfaces:**
- Produces:

```java
public record Command(List<String> words) { static Command of(String... words); String tool(); }
public record CommandOutput(Command command, int exitCode, String output, String errorText) {
  boolean succeeded(); boolean toolMissing(); /* 127 */ boolean timedOut(); /* 124 */
}
public enum StorageAccess { READ_ONLY }
/** How the front end gets root. */
public record RootPrompt(List<String> prefixWords, int cancelledExitCode) {
  static final RootPrompt PKEXEC;   // pkexec, 126
  static final RootPrompt SUDO;     // sudo, 1
}
public interface CommandRunner {
  CommandOutput run(Command command) throws InterruptedException;
  List<CommandOutput> runAsRoot(List<Command> commands) throws InterruptedException, PromptCancelledException, RootFailedException;
}
public final class HostCommandRunner implements CommandRunner {
  public HostCommandRunner(StorageAccess access, RootPrompt rootPrompt);
}
/** The complete list of permitted commands. A new plug-in adds its commands here. */
public final class ReadCommands {
  public static final Command LSBLK, FINDMNT, LVS, VGS, PVS;
  public static Command btrfsSubvolumes(String mountPoint);
  public static Command btrfsUsage(String mountPoint);
  public static boolean permits(Command command);
}
```

- `CommandRejectedException` and `HostAccessException` are unchecked. `PromptCancelledException` and `RootFailedException` are checked.

- [ ] **Step 1: Write the failing tests**

`ReadCommands` permits exactly these commands. `<mount>` is one word that starts with `/`.

```java
public static final Command LSBLK = Command.of("lsblk", "--json", "--bytes", "--output",
    "NAME,PATH,TYPE,SIZE,START,FSTYPE,UUID,LABEL,PARTN,PARTTYPE,PTTYPE,MODEL,VENDOR,TRAN,MAJ:MIN");
public static final Command FINDMNT = Command.of("findmnt", "--json", "--bytes", "--real", "--output",
    "TARGET,SOURCE,FSTYPE,UUID,FSROOT,OPTIONS,SIZE,USED,AVAIL,MAJ:MIN");
public static final Command LVS = Command.of("lvs", "--reportformat", "json", "--units", "b", "--nosuffix", "--options",
    "vg_name,lv_name,lv_dm_path,lv_size,segtype,pool_lv,origin,data_percent,metadata_percent,lv_metadata_size,lv_active");
public static final Command VGS = Command.of("vgs", "--reportformat", "json", "--units", "b", "--nosuffix", "--options", "vg_name,vg_size,vg_free");
public static final Command PVS = Command.of("pvs", "--reportformat", "json", "--units", "b", "--nosuffix", "--options", "pv_name,vg_name,pv_size,pv_free");
// btrfs subvolume list -a -p -u -q <mount>
// btrfs filesystem usage --raw <mount>
```

```java
@Test void permitsEachListedCommand()            // all seven, with "/mnt/my data" as <mount>
@Test void rejectsACommandThatChangesStorage()   // lvremove x; btrfs subvolume delete /mnt; mkfs.xfs /dev/sda
@Test void rejectsAnExtraWord()                  // LVS plus "--config=x"
@Test void rejectsAMountThatLooksLikeAnOption()  // btrfs filesystem usage --raw --help

@Test void aReadOnlyRunnerRejectsAnUnlistedCommand() {
  assertThrows(CommandRejectedException.class, () -> runner.run(Command.of("lvremove", "vg0/home")));
}
@Test void aRootCallRejectsTheWholeListBeforeThePrompt()
  // [LVS, lvremove vg0/home] throws, and the fake prompt did not start
@Test void readsTheRealDisksOfThisComputer()     // run(LSBLK) succeeds, output contains "blockdevices"
@Test void returnsTheOutputOfEachRootCommand()
  // two printf commands with a space and $(id) in an argument, one false, one no-such-tool:
  // exact texts, exit codes 0, 0, 1, 127
@Test void aCancelledPromptIsNotAnError()        // a prefix of sh -c 'exit 126' gives PromptCancelledException
@Test void aSlowCommandStopsAfterTheLimit()      // sleep 5 with a limit of 1 second gives timedOut()
```

For the last four tests, use a package-private constructor `HostCommandRunner(Predicate<Command> permitted, RootPrompt rootPrompt, int limitSeconds)`. The prefix `List.of("env")` stands for a prompt that grants root. The tests run harmless commands without root.

- [ ] **Step 2: Run `mvn -B test`.** Expected: compilation failure.
- [ ] **Step 3: Add `unlock.sh`, exactly as tested**

```sh
# Arguments: the limit in seconds, and then for each command its number of words and its words.
# Prints one line for each command: exit code, output and error text, both in base64.
limitSeconds=$1
shift
folder=$(mktemp -d) || exit 1
trap 'rm -rf "$folder"' EXIT
while [ "$#" -gt 0 ]; do
  wordCount=$1
  shift
  (
    rotated=0
    while [ "$rotated" -lt "$wordCount" ]; do
      set -- "$@" "$1"
      shift
      rotated=$((rotated + 1))
    done
    shift $(($# - wordCount))
    exec env LC_ALL=C timeout --kill-after=5 "$limitSeconds" "$@"
  ) >"$folder/output" 2>"$folder/error" </dev/null
  printf '%s %s %s\n' "$?" "$(base64 -w0 <"$folder/output")" "$(base64 -w0 <"$folder/error")"
  shift "$wordCount"
done
```

- [ ] **Step 4: Write the runner**

A normal call starts `[flatpak-spawn --host] env LC_ALL=C timeout --kill-after=5 30 <words>`. A root call starts `[flatpak-spawn --host] <prefixWords> sh -c <text of unlock.sh> lantern 30 <count> <words> …`. Add the Flatpak words only if `/.flatpak-info` exists. Close the standard input of a normal call. For a root call, let the process inherit it, because `sudo` needs it. Read output and error text at the same time, so that a full pipe cannot block.

If the error text contains `Portal call failed` or `org.freedesktop.DBus.Error.ServiceUnknown`, throw `HostAccessException`. A root call that ends with `cancelledExitCode` throws `PromptCancelledException`. Any other exit code that is not 0 throws `RootFailedException` with the error text. A number of lines that differs from the number of commands does the same.

- [ ] **Step 5: Run `mvn -B test`.** Expected: all pass, and no password prompt appears.
- [ ] **Step 6: Commit** with the message `Add a command runner that can only read`.

---

### Task 3: Devices, plug-in commands and the sample recorder

**Files:**
- Create: all files of `core/.../device/`; `StoragePlugin`, `CommandOutputs`, `PictureDraft`, `BasicPlugin`, `LvmPlugin`, `BtrfsPlugin` in `core/.../plugin/` (commands only)
- Create: `core/src/test/java/tech/overtondata/lantern/sample/SampleRunner.java`, `SampleRecorder.java`, `samples/this-computer/`
- Test: `core/src/test/java/tech/overtondata/lantern/device/DeviceTableTest.java`, `core/src/test/java/tech/overtondata/lantern/plugin/PluginCommandsTest.java`, `core/src/test/java/tech/overtondata/lantern/sample/SampleRecorderTest.java`

**Interfaces:**
- Consumes: Task 2 types.
- Produces:

```java
public record Device(String path, String name, String type, long sizeBytes, OptionalLong startBytes,
    String contentType, String uuid, String label, OptionalInt partitionNumber, String partitionType,
    String partitionTableType, String model, String vendor, String connection, String deviceNumber,
    List<String> parentPaths) {}          // missing text is ""; contentType is FSTYPE
public record MountEntry(String mountPoint, String source, String filesystemType, String uuid, String folder,
    String options, Usage usage, String deviceNumber) {}
public record DeviceTable(List<Device> devices, List<MountEntry> mounts) {
  static List<Device> parseDevices(String lsblkJson) throws OutputNotUnderstoodException;
  static List<MountEntry> parseMounts(String findmntJson) throws OutputNotUnderstoodException;
  List<Device> children(String path);
  List<MountEntry> mountsOf(Device device);
}
public interface StoragePlugin {
  List<Command> commands();                                   // without root
  List<Command> rootCommands(DeviceTable deviceTable);        // empty if the technology is not present
  void addItems(DeviceTable deviceTable, CommandOutputs outputs, PictureDraft draft);
  default String lockedPlacesHint() { return ""; }            // text below the tiles while details are locked
}
public final class CommandOutputs {                           // by command
  CommandOutputs(List<CommandOutput> commandOutputs);
  Optional<CommandOutput> of(Command command);                // empty means: locked, not read yet
}
public final class PictureDraft {
  void add(Item item); void replace(Item item); boolean contains(String id); Optional<Item> find(String id);
  void addProblem(Problem problem); void claimDevice(String devicePath); void claimContent(String devicePath);
  boolean deviceClaimed(String devicePath); boolean contentClaimed(String devicePath);
  Picture finish();
}
```

- Rules: `lsblk` repeats a device under each parent, so join the copies by path and collect the parents. `START` counts units of 512 bytes. `source` loses a suffix such as `[/ostree/deploy]`. A mount belongs to a device if the source is its path. If no path matches, it belongs to the device with the same `MAJ:MIN`. Broken JSON, or JSON without `blockdevices` or `filesystems`, throws `OutputNotUnderstoodException`. `findmnt` returns 1 with no output if nothing is mounted, and that is an empty list.
- `LvmPlugin.rootCommands` returns `LVS`, `VGS`, `PVS` if a device has the content `LVM2_member`. `BtrfsPlugin.rootCommands` returns both btrfs commands for each mounted btrfs filesystem, once for each UUID. It uses the shortest mount point.
- Sample format: `samples/<setup>/index.json` is a list of `{"words": […], "root": false, "exitCode": 0, "outputFile": "01-lsblk.txt", "errorText": ""}`. `SampleRunner(Path folder)` implements `CommandRunner`. It throws `AssertionError` for a command that the sample does not have. It can replace one answer: `with(Command command, int exitCode, String output, String errorText)`. It counts prompts: `rootCallCount()`.
- `SampleRecorder` is a main class: `SampleRecorder <folder> [--pkexec|--sudo]`. Without an option, it records only commands without root. It replaces each UUID with `00000000-0000-4000-8000-<12-digit counter>`, each LVM UUID with `lvmuid-0000-0000-0000-0000-0000-<6-digit counter>`, and each short vfat ID in a `uuid` field with `0000-<4-digit counter>`. The same input always gets the same replacement, also inside names such as `luks-<UUID>`.

- [ ] **Step 1: Write the failing tests**

```java
@Test void joinsADeviceThatHasSeveralParents()   // two parents that share one child: 1 device, 2 parentPaths
@Test void convertsTheStartToBytes()             // start 34 gives 17408
@Test void findsAMountThroughItsSourceFolder()   // source "/dev/mapper/vg0-root[/ostree/x]" belongs to vg0-root
@Test void rejectsBrokenJson()
@Test void readsNoMountsFromEmptyText()
@Test void eachPluginUsesOnlyPermittedCommands() // commands() and rootCommands() of all three, on a table with LVM and btrfs
@Test void asksForNoRootCommandWithoutLvmAndBtrfs()
@Test void readsABtrfsFilesystemOnTwoMountsOnce()
@Test void replacesTheSameUuidInTheSameWay()     // plain, inside luks-<UUID>, and in a second file
@Test void replacesAnLvmUuidAndAVfatId()
```

- [ ] **Step 2: Run `mvn -B test`.** Expected: compilation failure.
- [ ] **Step 3: Write the classes.** `addItems` stays empty in all three plug-ins until Tasks 5 to 7.
- [ ] **Step 4: Run `mvn -B test`.** Expected: all pass.
- [ ] **Step 5: Record this computer.** Tell the user first, because one password prompt appears.

```bash
mvn -B -q package
"$JAVA_HOME/bin/java" --class-path "core/target/classes:core/target/test-classes:core/target/lib/*" \
  tech.overtondata.lantern.sample.SampleRecorder samples/this-computer --pkexec
grep -rhoiE '[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}' samples | sort -u
```

Expected: every UUID in the list starts with `00000000-0000-4000-8000-`. Read all sample files before you commit them.

- [ ] **Step 6: Commit** with the message `Read devices and record samples of the real tools`.

---

### Task 4: The virtual machine and its samples

**Files:**
- Create: `vm/start.sh`, `vm/setup-storage.sh`, `vm/record.sh`, `vm/stop.sh`, `vm/README.md`, `samples/virtual-machine/`

**Interfaces:**
- Consumes: `SampleRecorder` with `--sudo`.
- Produces: SSH access on `127.0.0.1:2222` as the user `lantern`, and the sample `virtual-machine` that Tasks 5 to 9 read. A test for the locked state uses the same sample without its root outputs.

- [ ] **Step 1: Ask the user to approve the download.** The image has 607 MB: `Fedora-Cloud-Base-Generic-45-1.4.x86_64.qcow2` from `dl.fedoraproject.org`. If the user already approved it, continue.
- [ ] **Step 2: Write `vm/start.sh`**

All large files go to `~/.var/app/org.virt_manager.virt-manager/data/lantern-test/`, because the Flatpak cannot read the project folder. The script does these steps:

1. Download the image if it is not there. Compare it with SHA-256 `50bdc5e70f6a24f540932d15411c1c6ae9fcfa40fb990d876d83c5cc823b2ad0`. Stop if they differ.
2. Create a qcow2 overlay on the image, so that each start is clean.
3. Create an SSH key only for this machine, in the same folder. Write a cloud-init seed with `xorriso` (volume name `cidata`). It creates the user `lantern` with that key and with `sudo` without a password.
4. Create seven empty qcow2 disks of 4 GiB. Attach each one as `virtio-blk-pci` with the serial number `LANTERN-1` to `LANTERN-7`. Attach them after the system disk and in this order, so that they become `vdb` to `vdh`. Attach the cloud-init seed as a CD-ROM.
5. Start `qemu-system-x86_64` through `flatpak run --command=…` in the background: `-enable-kvm -cpu host -smp 4 -m 4096 -display none -nic user,hostfwd=tcp:127.0.0.1:2222-:22`, with a log file for the serial console and a `-pidfile`.
6. Try SSH every 2 seconds, for at most 120 seconds. If it fails, print the last 30 lines of the serial log.
7. Install `lvm2 btrfs-progs cryptsetup mdadm xfsprogs` with `dnf`.

`vm/stop.sh` runs `sudo poweroff` through SSH and waits for the end of the QEMU process that `start.sh` started. It touches no other virtual machine.

- [ ] **Step 3: Write `vm/setup-storage.sh`, which runs inside the machine**

It starts with these protections, and `set -euo pipefail`:

```bash
systemd-detect-virt --vm --quiet || { echo "This script runs only in a virtual machine." >&2; exit 1; }
diskPath() {
  local link="/dev/disk/by-id/virtio-LANTERN-$1"
  [ -b "$link" ] || { echo "The test disk LANTERN-$1 is missing." >&2; exit 1; }
  readlink -f "$link"
}
```

It gets every disk through `diskPath`, and creates this storage:

| Disks | Setup |
|---|---|
| 1, 2 | One partition each, LUKS, btrfs `raid1`, label `data`, mounted at `/mnt/data`. Subvolumes `documents`, `photos`, `projects`. Read-only snapshots `.snapshots/documents-1`, `.snapshots/documents-2`, `.snapshots/photos-1`. A subvolume `photos/raw/2026` below ordinary folders. `photos` is also mounted at `/srv/photos` with `subvol=photos`. |
| 3, 4 | Physical volumes without partitions, volume group `test-work`, thin pool `pool` of 4 GiB. Thin volumes `projects` (ext4, 3 GiB, `/srv/projects`) and `machines` (xfs, 6 GiB, `/srv/machines`). Snapshots `projects-1`, `projects-2`, `machines-1`. Random data fills the pool to between 81% and 88%. An ordinary volume `plain` (1 GiB) holds LUKS, and ext4 on it at `/srv/plain`. |
| 5 | One partition of 2 GiB with LUKS that is locked. The rest is unused. |
| 6 | Empty, without a partition table. |
| 7 | Two partitions in a software RAID 1, with xfs at `/srv/array`. |

The script reads each LUKS passphrase from standard input (`--key-file -`). At the end it prints `lsblk`, `lvs -a` and `btrfs subvolume list -a -p -u -q /mnt/data`.

- [ ] **Step 4: Prove the protection on this computer**

Run: `bash vm/setup-storage.sh; echo "exit $?"`
Expected: `This script runs only in a virtual machine.` and `exit 1`. This is safe, because the test is the first command and it changes nothing.

- [ ] **Step 5: Start the machine and prepare the storage**

`vm/record.sh` copies the test classes, the Jackson jars and a small Java runtime into the machine. Build that runtime with `jlink --add-modules java.base,java.logging,java.xml,java.sql,java.desktop,jdk.unsupported`. The script runs `SampleRecorder` with `--sudo` and copies the folder back.

```bash
vm/start.sh
sshOptions="-p 2222 -i $HOME/.var/app/org.virt_manager.virt-manager/data/lantern-test/ssh-key -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null"
ssh $sshOptions lantern@127.0.0.1 sudo bash -s < vm/setup-storage.sh
vm/record.sh
```

Expected: the sample folder exists, and `pool` is between 81% and 88% full in the `lvs` file.

The system disk `vda` of the machine also has btrfs. Tests for the btrfs setup look only at the filesystem with the label `data`.

- [ ] **Step 6: Read the btrfs samples.** Compare them with the format in Task 7. If they differ, correct Task 7 in this plan before you continue, and say so in the commit message.
- [ ] **Step 7: Write `vm/README.md`** with the start, setup, record and stop commands. Then run `vm/stop.sh`.
- [ ] **Step 8: Commit** with the message `Add a virtual machine with test disks and its samples`.

---

### Task 5: The basic plug-in and the storage reader

**Files:**
- Modify: `core/.../plugin/BasicPlugin.java`
- Create: `core/.../plugin/StorageReader.java`
- Test: `core/src/test/java/tech/overtondata/lantern/plugin/BasicPluginTest.java`, `StorageReaderTest.java`

**Interfaces:**
- Consumes: Task 3 types, all samples.
- Produces:

```java
public final class StorageReader {
  public StorageReader(CommandRunner commandRunner, List<StoragePlugin> plugins);  // the basic plug-in comes first
  public static StorageReader withAllPlugins(CommandRunner commandRunner);
  public BaseReading readBase() throws InterruptedException;                       // runs the commands at the same time
  public List<CommandOutput> readAsRoot(BaseReading baseReading) throws InterruptedException, PromptCancelledException, RootFailedException;
  public Picture assemble(BaseReading baseReading, List<CommandOutput> rootOutputs);
}
public record BaseReading(List<CommandOutput> commandOutputs, DeviceTable deviceTable, List<Problem> problems, boolean hasRootCommands) {}
```

What `BasicPlugin` adds:

| Device | Item |
|---|---|
| Type `disk` | `DISK`, layer `Disk`. Name: vendor and model. Leave out the vendor if it is `ATA` or if the model starts with it. Without a model: `Disk vda`. Details: Address, Size, Connection (`NVMe`, `SATA`, `USB`, or the name in capitals). Short text: size and connection. |
| Type `part` | `PARTITION`, layer `Partition`, name `Partition 3`. Short text: size. |
| Type `crypt`, and content `crypto_LUKS` without a child of type `crypt` | `ENCRYPTION`, layer `Encryption`, name `LUKS encryption`. Short text `unlocked` or `Locked`. A locked one has the ID `locked:<path>`. |
| Any device with filesystem content | `FILESYSTEM`, layer `Filesystem`, ID `filesystem:<path>`. Gauge `filesystem` at 90%. Detail `Encrypted`: `Yes` if an encryption item is below it, and otherwise `No`. Short text: filesystem type. Not mounted: short text `<type>, Not mounted`. |
| Content `swap` | `FILESYSTEM`, layer `Swap`, name `Swap`, without a gauge and without mounts |
| A gap of 1 GiB or more on a disk, or an empty disk | `UNUSED_SPACE`, layer `Partition`, name `Not used`, ID `unused:<disk path>:<start>` |

- Hidden: types `rom` and `loop`, size 0, names that start with `zram`, and MBR containers (partition types `0x5`, `0xf`, `0x85`). A disk is empty if it has no children, no content and no partition table, or a partition table without partitions.
- Filesystem content is a fixed set: `ext2 ext3 ext4 xfs vfat exfat ntfs f2fs jfs reiserfs iso9660 hfsplus udf`.
- Mounts: leave out a mount point below `/sysroot/ostree/` if another mount point shows the same folder.
- A mount of the type `zfs` has no device. It becomes a `FILESYSTEM` item with the ID `filesystem:<source>` and the technology `Not supported yet`.
- After all plug-ins ran, `StorageReader` handles the rest. Each device without an item or a claim becomes `UNSUPPORTED`, layer `Not supported yet`, with its type as name. Each device with content that nobody claimed gets such an item above it, with the ID `content:<path>` and the content type as name. If a parent of a device has such a content item, the device sits on that item. Hidden devices are claimed, so they never appear.
- If the output of a plug-in's command failed or was not understood, `StorageReader` adds a `Problem`. Messages: `The tool "lvs" is not installed.`, `The command "lvs" failed.`, `The command "lvs" took longer than 30 seconds.`, `The app did not understand the output of "lvs".`

- [ ] **Step 1: Write the failing tests**

```java
// this-computer
@Test void namesTheDisksOfThisComputer()        // 4 disks, one named "WD Blue SA510 2.5 1TB"
@Test void findsTheUnusedSpaceOnTheSamsungDisk()// one gap; its size rounds to 428 GiB or 429 GiB
@Test void hidesAMountWithTheSameFolder()       // System has /sysroot, /etc, /var and no /sysroot/ostree/deploy/fedora/var
@Test void hidesTheCompressedMemorySwap()
// virtual-machine, without root outputs
@Test void showsALockedLuksDevice()             // test disk 5: "Locked", nothing above it
@Test void showsAnEmptyDiskAsUnusedSpace()      // 4 GiB
@Test void showsRaidAsNotSupportedYet()         // an UNSUPPORTED item, with xfs above it and partitions below it
// built by hand
@Test void ignoresASmallGap()                   // 1 GiB minus 1 byte: no item
@Test void hidesTheContainerOfLogicalPartitions()
@Test void showsAMountedZfsDataset()
@Test void namesAMissingTool()                  // findmnt with 127: disks stay, problem message names findmnt
@Test void reportsBrokenOutput()                // lsblk gives "{": no items, one problem
```

- [ ] **Step 2: Run `mvn -B test`.** Expected: the new tests fail.
- [ ] **Step 3: Write `BasicPlugin.addItems` and `StorageReader`.**
- [ ] **Step 4: Run `mvn -B test`.** Expected: all pass.
- [ ] **Step 5: Commit** with the message `Show disks, partitions, encryption and unused space`.

---

### Task 6: The LVM plug-in

**Files:**
- Modify: `core/.../plugin/LvmPlugin.java`
- Create: `core/.../plugin/LvmDeviceName.java`
- Test: `core/src/test/java/tech/overtondata/lantern/plugin/LvmPluginTest.java`, `LvmDeviceNameTest.java`

**Interfaces:**
- Produces: `record LvmDeviceName(String groupName, String volumeName, boolean helper) { static LvmDeviceName parse(String mapperName); }`
- Item IDs: volume and thin pool `/dev/mapper/<mapper name>`, volume group `lvm-group:<name>`, physical volume `lvm-member:<device path>`.

Rules:

- A single hyphen separates parts, and a double hyphen is a hyphen in a name. The first part is the group, the second is the volume. A third part (`tpool`, `real`, `cow`) marks a helper. The volume endings `_tmeta _tdata _rimage_N _rmeta_N _mimage_N _mlog _corig _cdata _cmeta _cvol _cpool _pmspare _vdata` also mark a helper.
- Physical volume: `POOL_MEMBER`, layer `Physical volume`. Volume group: `POOL`, layer `Volume group`, technology `LVM`. Thin pool: `POOL`, layer `Thin pool`, technology `Thin LVM`. Logical volume: `VOLUME`, layer `Logical volume`.
- Without root, the names come from `lsblk`. A `-tpool` helper gives the thin pool. The volumes below that helper sit on the pool. Every other volume sits on the group. A physical volume with no active volume has the detail `Volume group`: `Locked`.
- Gauges of a thin pool: `pool` at 80% and `pool metadata` at 80%. Bytes come from size times percent. Without root, both are `Locked`. The volume group has the gauge `volume group` with `Gauge.NEVER`.
- With root, `lvs` also adds inactive volumes. `vg_free` of 1 GiB or more becomes `UNUSED_SPACE`, name `Not used`, address `In <group>`. Its layer is `Thin pool` if the group has one, and otherwise `Logical volume`.
- `snapshots` of a volume: names of the volumes with this `origin`. `Locked` without root. A snapshot volume has `snapshotOf`.
- Details of a volume: Address `<group>/<volume>`, Size (`Promised size` for a thin volume), `Real size` for a thin volume, Type (`Ordinary, not thin` or `Thin`).
- Root output is older than the device list. Use a row only if `pv_name` or the group is still in the device list.
- If a root command failed, its facts are `NotAvailable("Not read")`, and the affected items have the `problem`.

- [ ] **Step 1: Write the failing tests**

```java
@Test void readsADoubledHyphen()       // vg1--localbkup-localbkup → vg1-localbkup, localbkup, not a helper
@Test void aVolumeNamedRealIsNotAHelper()     // vg-real → vg, real, false; vg-home-real → vg, home, true
// this-computer, without root outputs
@Test void showsThePoolButNotItsFullness()    // thinbkup_pool gauge is Locked; localbkup sits on it
@Test void hidesTheHelperDevices()            // no item name contains _tmeta, _tdata or tpool
// this-computer, with root outputs
@Test void readsTheFullnessOfThePool()        // data 34%, metadata 21%
@Test void showsAFullGroupWithoutUnusedSpace()// vg0: no UNUSED_SPACE; vg1-localbkup: 231 GiB
// virtual-machine
@Test void anAlmostFullPoolWarns()
@Test void listsTheSnapshotsOfAVolume()       // projects: [projects-1, projects-2]
@Test void aGroupSitsOnBothDisks()            // test-work is below nothing but two members
// changed samples
@Test void aRemovedDiskDoesNotComeBack()      // sda missing in lsblk, old root outputs: no vg1-localbkup item
@Test void aFailedReportIsNotEmptySpace()     // lvs exit 5: gauges NotAvailable("Not read"), problem on the pool
```

- [ ] **Step 2: Run `mvn -B test`.** Expected: the new tests fail.
- [ ] **Step 3: Write the plug-in.**
- [ ] **Step 4: Run `mvn -B test`.** Expected: all pass.
- [ ] **Step 5: Commit** with the message `Show ordinary and thin LVM`.

---

### Task 7: The btrfs plug-in

**Files:**
- Modify: `core/.../plugin/BtrfsPlugin.java`
- Create: `core/.../plugin/BtrfsSubvolumeList.java`, `BtrfsUsage.java`
- Test: `core/src/test/java/tech/overtondata/lantern/plugin/BtrfsPluginTest.java`, `BtrfsSubvolumeListTest.java`, `BtrfsUsageTest.java`

**Interfaces:**
- Produces:

```java
record BtrfsSubvolume(long id, String path, String uuid, String originUuid) {}   // originUuid "" if none
final class BtrfsSubvolumeList { static List<BtrfsSubvolume> parse(String listText) throws OutputNotUnderstoodException; }
record BtrfsUsage(String dataProfile, Map<String, Long> usedBytesByDeviceMap) { static BtrfsUsage parse(String usageText) throws OutputNotUnderstoodException; }
```

- Item IDs: filesystem `btrfs:<UUID>`, subvolume `btrfs-subvolume:<UUID>:<subvolume ID>`, the combined box `btrfs-others:<UUID>`.

Rules:

- A line has this form. Any other line that is not empty throws `OutputNotUnderstoodException`:

```
ID 258 gen 12 parent 5 top level 5 parent_uuid -   uuid 1f…   path <FS_TREE>/documents
```

- The path has three cases. With the prefix `<FS_TREE>/`, remove the prefix. With top level 5, use the path as it is. Otherwise, put the path of the subvolume `top level` in front of it.
- The usage text has one section for each block group type, for example `Data,RAID1: Size:…, Used:…`, and then one line for each device. `dataProfile` is `raid1`. Add the bytes of all sections for each device. Leave out the section `Unallocated`.
- The filesystem is a `POOL`, layer `Btrfs filesystem`, technology `Btrfs`. Its name is the label, or `Btrfs filesystem` without a label. It sits on every device with this UUID. Its gauge is `filesystem` at 90%, from `findmnt`. Details: Used, Disks, Profile and `Use of <device>`. The last two are `Locked` without root.
- A filesystem that is not mounted has the short text `Not mounted` and no subvolumes.
- Group the mounts by the option `subvolid`. The subvolume path is the text after `subvol=`, up to the end of the options. One subvolume is one item, with all its mounts. The subvolume with the ID 5 has the name `Top level`.
- With root, a subvolume is a place if its parent folder is the root of a mounted subvolume, and if it is not a snapshot. Its mount point is `<mount point>/<name>`. All others go into one box: `4 other subvolumes`, or `1 other subvolume`. Its detail `Snapshots` gives the number of snapshots in the box.
- Snapshots: match `originUuid` with `uuid`. The list of an origin has the last folder of each snapshot path. A mounted snapshot is a place with `snapshotOf`.
- Each subvolume has the short text `no snapshots`, `1 snapshot` or `3 snapshots`, or `Unlock to see` without root. It has no gauge.

- [ ] **Step 1: Write the failing tests**

```java
@Test void readsTheThreeKindsOfPath()
  // "<FS_TREE>/a" → a; top level 5 "b" → b; top level 258 (documents) "c/d" → documents/c/d
@Test void keepsSpacesInAPath()                  // "path my photos 2026"
@Test void rejectsALineItDoesNotKnow()           // "ERROR: something"
@Test void readsTheProfile()                     // raid1, two devices, both more than 0
// virtual-machine, without root outputs
@Test void joinsBothDisksByUuid()                // the filesystem sits on two encryption items
@Test void showsOnlyMountedSubvolumesBeforeTheUnlock()   // Top level and photos; snapshots Locked
// virtual-machine
@Test void showsSubvolumesInsideAMountedFolder() // documents, photos, projects are places
@Test void photosIsOnePlaceWithTwoMountPoints()  // /srv/photos and /mnt/data/photos
@Test void putsTheRestInOneBox()                 // 3 snapshots, .snapshots is an ordinary folder, photos/raw/2026: "4 other subvolumes"
@Test void countsTheSnapshots()                  // documents 2, photos 1, projects 0
// built by hand
@Test void severalFoldersOfOneSubvolumeAreOnePlace()
  // Silverblue: subvolid=256 at /sysroot, /var (folder /root/ostree/deploy/fedora/var), /etc: 1 item, 3 mounts
@Test void aFailedListKeepsTheMountedSubvolumes()// list exit 1: snapshots NotAvailable("Not read")
```

- [ ] **Step 2: Run `mvn -B test`.** Expected: the new tests fail.
- [ ] **Step 3: Write the plug-in.**
- [ ] **Step 4: Run `mvn -B test`.** Expected: all pass.
- [ ] **Step 5: Commit** with the message `Show btrfs filesystems, subvolumes and snapshots`.

---

### Task 8: Groups, layer order and columns

**Files:**
- Create: all files of `core/.../arrange/`
- Test: `core/src/test/java/tech/overtondata/lantern/arrange/ArrangeTest.java`, `core/src/test/java/tech/overtondata/lantern/sample/HandmadePictures.java`

**Interfaces:**
- Consumes: `Picture`, `Item`.
- Produces:

```java
public final class ItemGraph {
  public ItemGraph(Picture picture);
  Set<String> allBelow(String itemId); Set<String> allAbove(String itemId);
}
public record ItemGroup(String id, String title, String technology, List<Item> items) {}
public final class Grouping { public static List<ItemGroup> groups(Picture picture, ItemGraph itemGraph); }
public record Layer(String layerName, List<Item> items) {}
public final class LayerOrder { public static List<Layer> layers(ItemGroup itemGroup, ItemGraph itemGraph); } // files first
public record Cell(String itemId, int column, int columnSpan) {}
public record ColumnLayout(int columnCount, List<List<Cell>> rows) {
  public static ColumnLayout of(List<Layer> layers, ItemGraph itemGraph);
}
```

Rules:

- A group is one connected part of the graph. Its ID is the smallest disk path in it, or the smallest item ID if it has no disk.
- Title with one disk: the disk name. With several disks: the name of a `POOL` that has no `POOL` below it, then of an `ARRAY`, then of an `UNSUPPORTED` item, then of the first disk. Without a disk: the name of the first item.
- Technology: collect it from the items that have one, if no item above them has one. Join different texts with `, `. Without any: `No pool`. With more than one disk, add ` on 2 disks`.
- Order of groups: groups with a place first, then by title.
- Layer order: the key of an item is its layer name and the number of items with the same layer name on the longest path below it. Key A is above key B if an item of A sits directly on an item of B. Sort from the top. If several keys are free, take the one with the longest path to the bottom, and then the first by name. If a circle remains, take the key with the greatest average height. A layer that occurs twice becomes two rows.
- Items in a row: by the smallest disk path below them, then by the start of the lowest partition, and then by name. Unused space comes last among the items with the same disk.

The column layout uses this method. The order of the items in a row stays the same.

```
width(part):  split the part into connected components, and add their widths.
              For one component: find a pivot, an item that every other item is above or below.
              With a pivot: max(1, width(items above it), width(items below it)).
              Without a pivot: the largest number of items in one row.
place(part, first column, column count):
              Give each component a share of the columns in proportion to its width.
              The last component gets the remainder.
              With a pivot: the pivot spans all columns of the share. Then place the items
              above it and the items below it, each in all columns of the share.
              Without a pivot: in each row, divide the columns of the share evenly.
```

- [ ] **Step 1: Build the pictures by hand in `HandmadePictures`**

Static methods that return a `Picture`: `stratis()` (2 disks, pool `tank`, 2 filesystems with mounts, encryption as a detail of the pool), `raid()` (2 disks, 2 partitions, 2 pool members, array `md0`, LVM on it, xfs), `zfs()` (2 disks, array `mirror-0`, pool `tank`, one volume with ext4, one mounted filesystem), `encryptionOnBothSides()` (disk, LUKS, PV, VG, LV, LUKS, ext4), and `bootAndBtrfsOnTwoDisks()` (disk 1 with an EFI filesystem and a btrfs partition, disk 2 with a btrfs partition).

- [ ] **Step 2: Write the failing tests**

```java
@Test void stratisHasItsThreeLayers()      // [Stratis filesystem, Stratis pool, Disk], title "tank"
@Test void raidCarriesLvm()                // [Filesystem, Logical volume, Volume group, Physical volume, RAID array, RAID member, Partition, Disk]
@Test void zfsCarriesAnOrdinaryFilesystem()// Filesystem above ZFS volume above ZFS pool above Mirror above Disk
@Test void encryptionCanBeOnBothSides()    // "Encryption" occurs in two rows, one above Logical volume
@Test void thisComputerHasFourGroups()     // titles are the four disk names; technologies LVM, Thin LVM, No pool, No pool
@Test void theSamsungDiskHasTheColumnsOfTheMockup()
  // 5 columns; the disk spans 5; partition 3, LUKS, PV and vg0 each span 2; unused space spans 1
@Test void cellsOfOneRowNeverOverlap()     // all samples and all handmade pictures
@Test void eachRowStaysInsideTheColumns()  // the same pictures
```

- [ ] **Step 3: Run `mvn -B test`.** Expected: the new tests fail.
- [ ] **Step 4: Write the four classes.**
- [ ] **Step 5: Run `mvn -B test`.** Expected: all pass.
- [ ] **Step 6: Commit** with the message `Arrange the layers of each group`.

---

### Task 9: The finished screen data

**Files:**
- Create: all files of `core/.../view/`
- Test: `core/src/test/java/tech/overtondata/lantern/view/SizeTextTest.java`, `PlaceNamesTest.java`, `ViewBuilderTest.java`

**Interfaces:**
- Consumes: Tasks 5 to 8.
- Produces:

```java
public record StorageView(List<PlaceTile> places, List<GroupLine> groups, Map<String, ItemPage> pagesMap,
    boolean canUnlock, String morePlacesText, List<Problem> problems) {}
public record UsageBar(double usedFraction, String text, boolean almostFull) {}
public record PlaceTile(String itemId, String name, String mountPointsText, Optional<UsageBar> usageBar, String usageText,
    String footer, String dangerText, String lockedText, String accessibleText) {}
public record GroupLine(String groupId, String title, String technology, String unusedText, String dangerText,
    int columnCount, List<LayerRow> rows) {}
public record LayerRow(String layerName, List<MapBox> boxes) {}
public record MapBox(String itemId, String name, String secondLine, boolean unusedSpace, boolean danger,
    int column, int columnSpan, Set<String> connectedIds, String accessibleText) {}
public record ItemPage(String itemId, String title, String subtitle, Optional<UsageBar> usageBar, String usageText,
    String dangerText, String mountsHeading, List<Mount> mounts, String snapshotsText, List<String> snapshotNames,
    List<DetailLine> details, List<PageLink> usedBy, List<LayerSection> builtFrom, String placeKey, Optional<Problem> problem) {}
public record DetailLine(String label, String text, boolean locked) {}
public record PageLink(String itemId, String name) {}
public record LayerSection(String itemId, String layerName, String name, String summary, List<DetailLine> details, Optional<Problem> problem) {}
public final class ViewBuilder {
  public static StorageView build(Picture picture, Map<String, String> userNamesMap, boolean canUnlock, String morePlacesText);
}
public final class SizeText { public static String of(long bytes); }
```

- Empty text means: do not draw this part. `placeKey` is empty if the item is not a place.

Exact texts and rules:

- `SizeText`: from 1024 GiB, TiB with one decimal and without `.0`. From 1 GiB, whole GiB. From 1 MiB, whole MiB. Below that, whole KiB. Round to the nearest number. Always use a dot as the decimal sign.
- Names of places: the four rules of the design. Home folders are the mount points `/home` and `/var/home`. System has `/` or `/sysroot`. The last folder comes from the shortest mount point.
- Order of places: Home, System, the others by name, and then every place with a mount point at or below `/boot`. Names compare without case. Equal names order by mount point.
- `usageText`: `52% of 400 GiB`. Without a gauge: `Shares 1.2 TiB of free space`, from the nearest item below that has a known gauge. For a gauge that is not available: `Not read`.
- `footer`: `<group title>, 2 snapshots`, `1 snapshot`, `no snapshots`, or `unlock to see snapshots`. If the snapshots were not read: `snapshots not read`. A snapshot has `<group title>, Snapshot`. The snapshots of a place come from the item itself, or from the `VOLUME` directly below it.
- `dangerText`: `The pool is almost full: 82%`, with the subject of the gauge. Look at the item first, and then at the items below, from the top. A group line names the item: `pool is almost full: 82%`.
- `lockedText`: `Unlock to see how full the pool is` if a gauge below is `Locked` and its threshold is not `Gauge.NEVER`. If it is `NotAvailable`: `The app could not read how full the pool is`.
- `unusedText`: `428 GiB not used`. Add up all unused items of the group.
- `mountsHeading`: `One filesystem, mounted in 3 places`. Empty with one mount.
- `builtFrom` of a place starts with the place itself. For all other items, it starts with the layer below. The order is the layer order.
- `usedBy` lists the places above an item that is not a place.
- A locked detail shows `Unlock to see`. A fact that is not available shows its reason.
- Title of a page: the place name or the item name. For unused space: `428 GiB on Samsung SSD 990 EVO 1TB`. An item with the same name as its layer or a common name such as `LUKS encryption` keeps its name, and the subtitle has the layer and the address.
- Second line of a map box: `52% of 400 GiB` with a known gauge, and otherwise the short text. An item with a problem shows `Not read`.
- `accessibleText` of a box: layer, name, second line and danger, joined with `, `. For a tile: name, mount points, usage, footer, danger and locked text.
- `morePlacesText` comes from `StoragePlugin.lockedPlacesHint()`. The session passes it on until the root outputs exist, and then passes an empty text. The text of `BtrfsPlugin` is `Unlock details to see all btrfs subvolumes. Some of them can be more places.`

- [ ] **Step 1: Write the failing tests**

```java
@Test void writesSizes()    // 107307073536 → "100 GiB"; 7999423774720 → "7.3 TiB"; 2199023255552 → "2 TiB"; 92274688 → "88 MiB"
@Test void theUserNameWins()            // {"<uuid>:": "Archive"} → "Archive"
@Test void ordersThePlacesOfThisComputer()
  // [Home, System, localbkup, media, mediabkup, boot, efi]
@Test void showsUsageOfHome()           // "52% of 400 GiB", footer "Samsung SSD 990 EVO 1TB, …"
@Test void aLockedPoolIsNotSafe()       // localbkup before the unlock: lockedText set, dangerText empty
@Test void aFullPoolIsADangerForItsPlaces()     // VM: projects and machines: "The pool is almost full: …%"
@Test void aFullPoolMarksItsGroupAndItsBox()
@Test void aSubvolumeHasNoBar()         // "Shares … of free space"
@Test void systemListsItsMountPoints()  // "One filesystem, mounted in 3 places"
@Test void aDiskNamesThePlacesThatUseIt()       // WD disk: usedBy [localbkup]
@Test void highlightsOnlyConnectedBoxes()       // home box: contains vg0 and the disk, not root and not efi
@Test void aFailedReportSaysNotRead()
@Test void anotherTechnologyNeedsNoScreenChange()
  // build() on stratis(), raid(), zfs(): each mounted item is a place, and each item has a page
```

- [ ] **Step 2: Run `mvn -B test`.** Expected: the new tests fail.
- [ ] **Step 3: Write the classes.**
- [ ] **Step 4: Run `mvn -B test`.** Expected: all pass.
- [ ] **Step 5: Commit** with the message `Prepare all names, texts and dangers for the screens`.

---

### Task 10: Session, stored names and plain text

**Files:**
- Create: all files of `core/.../session/` and `core/.../text/`
- Test: `core/src/test/java/tech/overtondata/lantern/session/StorageSessionTest.java`, `NameStoreTest.java`, `core/src/test/java/tech/overtondata/lantern/text/PicturePrinterTest.java`

**Interfaces:**
- Produces:

```java
public final class StorageSession implements AutoCloseable {
  public StorageSession(CommandRunner commandRunner, NameStore nameStore, Clock clock);
  public CompletableFuture<SessionState> refresh();
  public CompletableFuture<SessionState> refreshIfOlderThan(Duration age);  // an unchanged state if it is newer
  public CompletableFuture<SessionState> unlock();                          // also "Read again"
  public CompletableFuture<SessionState> rename(String placeKey, String userName);  // empty name: automatic name
}
public record SessionState(StorageView storageView, Optional<LocalTime> unlockedAt, UnlockOutcome unlockOutcome) {}
public sealed interface UnlockOutcome { record NotAsked(), record Cancelled(), record Unlocked(), record Failed(String errorText) }
public final class NameStore {
  public NameStore(Path namesFile);
  public static NameStore inDataFolder();   // $XDG_DATA_HOME or ~/.local/share, then lantern-storage/names.json
  Map<String, String> readNames(); void saveName(String placeKey, String userName) throws IOException;
}
public final class PicturePrinter { public static String print(StorageView storageView); }
```

- If the app has no access to the host, the future ends with `HostAccessException`.
- The session runs on its own daemon threads. It knows no GTK event loop. The front end moves the answer to its own thread.
- Unlock needs a base reading first. If a prompt is open, a second `unlock()` returns the same future. `refresh()` works during the prompt and does not wait for it.
- A new base reading keeps the last root outputs. A cancelled or failed unlock also keeps them.
- `NameStore` writes a temporary file in the same folder and then moves it over the old file. If the file is broken, it renames it to `names.json.broken` and starts empty.
- `PrintPicture` is a main class: `PrintPicture [--unlock]`. `--unlock` uses `RootPrompt.SUDO`. It prints places first, and then each group with its layers, in the words of the screens.

- [ ] **Step 1: Write the failing tests**

```java
@Test void aRefreshKeepsTheUnlockedFacts()        // rootCallCount() stays 1, pool still 34%
@Test void aCancelledPromptLeavesTheDetailsLocked()   // Cancelled, unlockedAt empty
@Test void aSecondUnlockDuringThePromptAsksOnce() // the runner blocks in runAsRoot; two unlock(); 1 root call
@Test void aRefreshWorksDuringThePrompt()
@Test void readAgainAsksAgain()                   // unlock twice in a row: 2 root calls, a new time
@Test void aRecentReadIsNotRepeated()             // 4 seconds: same view object; 6 seconds: a new read
@Test void aNameStaysAfterARestart()              // "R&D <2026>" in a new NameStore
@Test void aBrokenNamesFileIsKeptAside()
@Test void printsThePlacesOfThisComputer()        // contains "Home", "52% of 400 GiB", "428 GiB not used" or "429 GiB not used"
```

- [ ] **Step 2: Run `mvn -B test`.** Expected: the new tests fail.
- [ ] **Step 3: Write the classes.**
- [ ] **Step 4: Run `mvn -B test`, and then `PrintPicture` on this computer without `--unlock`.** Use the class path of Task 3, without the test classes. Expected: seven places, four groups and no password prompt.
- [ ] **Step 5: Commit** with the message `Keep the picture of a session and print it as text`.

---

### Task 11: The opening screen

**Files:**
- Modify: `pom.xml` (module `app`)
- Create: `app/pom.xml`, `LanternApp`, `MainWindow`, `OpeningPage`, `PlaceTileButton`, `GroupMap`, `Screen`, `lantern.css`, `app/src/test/java/tech/overtondata/lantern/app/SampleApp.java`

**Interfaces:**
- Consumes: `StorageSession`, `SessionState`, `StorageView`, `SampleRunner` from the `core` test jar.
- Produces:

```java
final class Screen {
  static void onMainThread(Runnable screenUpdate);              // GLib.idleAdd
  static void describe(Widget widget, String accessibleText);
  static Label label(String text, String... cssClasses);        // plain text, never markup
}
final class MainWindow {
  MainWindow(Application application, StorageSession storageSession);
  void present(); void show(SessionState sessionState); void openItem(String itemId);
}
final class OpeningPage { OpeningPage(Consumer<String> openItem); Widget widget(); void show(StorageView storageView); }
```

- [ ] **Step 1: Write `Screen.describe`, exactly as tested**

```java
Value labelText = new Value();
labelText.init(Types.STRING);
labelText.setString(accessibleText);
widget.updatePropertyValue(new AccessibleProperty[] {AccessibleProperty.LABEL}, new Value[] {labelText});
```

- [ ] **Step 2: Write the window**

- `ApplicationWindow` 940 × 760 with an `Adw.NavigationView`. The opening page stays in the view when an item page opens, so "Back" returns to the same position and the same open lines. The title is `Storage`.
- Content: `ScrolledWindow`, then `Adw.Clamp` with a maximum of 880, then the headings `Places` and `How it is put together`.
- Tiles: an `Adw.WrapBox` with buttons that have the CSS class `card` and a width of 250. From top to bottom: name, mount points, usage bar, usage text, danger, locked text, footer. Text that is too long ends with an ellipsis, and a tooltip shows all of it.
- Group lines: a `Gtk.ListBox` with the CSS class `boxed-list` and one `Adw.ExpanderRow` for each group. Title: group title. Subtitle: technology. Suffix: unused text and danger text with a warning icon. All rows are closed at the start.
- `GroupMap`: a `Gtk.Grid` with equal columns in a horizontal `ScrolledWindow`. Column 0 has the layer names, outside the equal columns. Boxes are buttons. Unused space has a dashed border.
- Pointer over a box or focus on it: add the CSS class `connected` to this box and to all `connectedIds`. Remove it when the pointer or the focus leaves.
- `show` replaces the content in one step. It keeps the scroll position, the open group IDs and the item with the focus.
- CSS: `.danger { background: #f9e27d; color: #2b2300; }`, and `.danger .dim-label { color: #4d4000; opacity: 1; }`. All other colors come from libadwaita names, so that both styles work. Load the CSS with `Gtk.styleContextAddProviderForDisplay`.

- [ ] **Step 3: Write `SampleApp`**

Arguments: `<sample folder> [--unlock] [--dark] [--open] [--item <item ID>] [--screenshot <file.png>]`. `--open` opens all group lines. With `--screenshot`, it waits 900 ms, saves the picture of the window and ends. The names file goes to a temporary folder. It also accepts `--name <placeKey>=<text>`.

- [ ] **Step 4: Take and read screenshots**

Run `SampleApp` with `--enable-native-access=ALL-UNNAMED` for `this-computer` and `virtual-machine`, light and dark, closed and `--open`. Use `--name` to give Home the name `R&D <2026>`. Compare the pictures with the mockup.
Expected: no `Gtk-CRITICAL` line in the terminal, the exact text `R&D <2026>`, readable yellow tiles in both styles, and no box that overlaps another.

- [ ] **Step 5: Try the real app.** Run `LanternApp`. Open a line, move through all boxes with the Tab key, and make sure that connected boxes light up.
- [ ] **Step 6: Commit** with the message `Add the opening screen`.

---

### Task 12: Item pages and rename

**Files:**
- Create: `ItemPageView`, `RenameDialog`
- Modify: `MainWindow`

**Interfaces:**
- Consumes: `ItemPage` records, `StorageSession.rename`.
- Produces: `final class ItemPageView { ItemPageView(ItemPage itemPage, Consumer<String> openItem, Consumer<String> rename); NavigationPage page(); }`

- [ ] **Step 1: Write the page**

- From top to bottom: title and subtitle, usage bar, danger, problem with the error text of the tool, mounts, `Snapshots`, `Details` (not for a place), `Used by`, `How <title> is built`. Leave out empty parts.
- Text below the last heading: `Your files are at the top. The hardware is at the bottom.`
- Each layer is an `Adw.ExpanderRow` with its details. Each entry in `Used by` opens the page of that place.
- A place has a button `Rename…` in the header bar. The dialog is an `Adw.AlertDialog` with an `Adw.EntryRow`, the text `The name changes only in this app.`, and the buttons `Cancel`, `Use automatic name` and `Rename`.
- Row titles do not use markup: call `setUseMarkup(false)`.
- After a new read, an open page shows the new data. If its item is gone, the app returns to the opening screen with the toast `This item is no longer there.`

- [ ] **Step 2: Take and read screenshots** of System and `thinbkup_pool` (`this-computer`), and of `photos` and the locked LUKS item (`virtual-machine`), in both styles.
Expected: System lists three mounts with their folders. `photos` lists one snapshot. No button for a later stage exists.
- [ ] **Step 3: Rename a place in the real app, close the app and open it again.** Expected: the name is still there. Then use `Use automatic name`.
- [ ] **Step 4: Commit** with the message `Add the page of an item and names from the user`.

---

### Task 13: Unlock, refresh and problems

**Files:**
- Create: `MessagePage`
- Modify: `LanternApp`, `MainWindow`

**Interfaces:**
- Consumes: `SessionState`, `UnlockOutcome`, `HostAccessException`.

- [ ] **Step 1: Write the behavior**

- Header bar: the button `Unlock details` if `canUnlock` is true. After an unlock, it says `Read again`, and its tooltip and a small line in the page say `Read at 14:02`. It is not active while the prompt is open.
- A button with the icon `view-refresh-symbolic`, the label `Refresh` for screen readers, and the shortcuts `Ctrl+R` and `F5`.
- Refresh on focus: when `is-active` of the window becomes true, call `refreshIfOlderThan(Duration.ofSeconds(5))`. Skip it while the password prompt is open, because the prompt itself moves the focus.
- `Cancelled` shows nothing. `Failed` shows a toast `The app could not unlock the details.` with a button that opens the error text.
- Problems: an `Adw.Banner` with the message of the first problem, and `and 2 more`. Its button `Show` opens a dialog with all messages and error texts.
- `HostAccessException`, or no disk because `lsblk` failed: `MessagePage`, an `Adw.StatusPage`. Text for missing access: `Lantern Storage cannot run commands on this computer`, and `The app needs the permission to talk to org.freedesktop.Flatpak. Run this command, and then open the app again:` with the command `flatpak override --user --talk-name=org.freedesktop.Flatpak tech.overtondata.LanternStorage`.
- `morePlacesText` appears as a small line below the tiles.

- [ ] **Step 2: Test it by hand on this computer.** Ask the user to type the password.
  1. Select `Unlock details` and cancel the prompt. Expected: no message, and the details stay locked.
  2. Select it again and type the password. Expected: one prompt, `thinbkup_pool` at about 35%, and no second read when the window gets the focus back.
  3. Select `Refresh`. Expected: no prompt, and the open lines stay open.
- [ ] **Step 3: Take a screenshot of the banner** with a copy of `virtual-machine` in the scratch folder, in which `lvs` has the exit code 127. Expected: `The tool "lvs" is not installed.`, and the btrfs part is complete.
- [ ] **Step 4: Run `mvn -B test`.** Expected: all pass.
- [ ] **Step 5: Commit** with the message `Unlock details, refresh and explain problems`.

---

### Task 14: Packages and README

**Files:**
- Create: `flatpak/build.sh`, `flatpak/tech.overtondata.LanternStorage.desktop`, `.metainfo.xml`, `.svg` and `-symbolic.svg` with the same name, `app/src/assembly/archive.xml`, `README.md`

- [ ] **Step 1: Write `flatpak/build.sh`**

Use the steps of `spike/package.sh` on the branch `spike/java-gi`, with the new application ID. The runtime is `org.gnome.Platform` 51. The permissions are exactly `--socket=wayland --socket=fallback-x11 --share=ipc --device=dri --talk-name=org.freedesktop.Flatpak`. The Java options are `-XX:+UseSerialGC -XX:TieredStopAtLevel=1 --enable-native-access=ALL-UNNAMED`. Use the `jlink` modules of Task 4.

- [ ] **Step 2: Write the metainfo and the desktop file.** Summary: `See how your storage is built and how full it is`. The description says that the app runs read commands on the computer outside the sandbox, and that this version changes nothing. Run `desktop-file-validate` and `appstreamcli validate --no-net` if they are installed. If they are not, report that.
- [ ] **Step 3: Write the archive.** `mvn -B package` creates `app/target/lantern-storage-0.1.0.zip` with `lib/*.jar`, `README.md` and `LICENSE`. It has no script.
- [ ] **Step 4: Write `README.md`**: what the app does, a screenshot of the sample `virtual-machine`, how to build it, how to run the tests, the Flatpak, the virtual machine, and the run without Flatpak:

```bash
java --enable-native-access=ALL-UNNAMED --class-path "lib/*" tech.overtondata.lantern.app.LanternApp
```

It names Java 25 or newer, GTK 4.24.2 and libadwaita 1.10.0 as the oldest versions that we tested.

- [ ] **Step 5: Test both packages**
  1. Install and start the Flatpak. Expected: the same picture as outside the Flatpak.
  2. Run `flatpak run --no-talk-name=org.freedesktop.Flatpak tech.overtondata.LanternStorage`. Expected: the full-page message.
  3. Extract the archive in the scratch folder, and follow the README word for word. Expected: the app starts.
  4. Measure the memory (`VmRSS` in `/proc/<pid>/status`) with and without `-Xmx64m -XX:+UseCompactObjectHeaders`. Keep the options if the memory falls and the start does not become slower. Write both numbers in the commit message.
- [ ] **Step 6: Commit** with the message `Package the app as a Flatpak and as an archive`.

---

### Task 15: Proof against the design

**Files:**
- Create: `docs/stage-one-results.md`
- Modify: `docs/decisions.md` (add the section "Decisions in this plan"), and the status line of the design

- [ ] **Step 1: Compare this computer.** Put the output of `lsblk`, `findmnt`, `lvs`, `vgs` and `pvs` next to the screens. Make sure that `vg0` is full, that 428 GiB (or 429 GiB, after rounding) is unused on the Samsung disk, and that `thinbkup_pool` is about 35% full.
- [ ] **Step 2: Compare the virtual machine.** Start it, prepare the storage, and run `PrintPicture` before and with `--unlock`. Compare each place, layer, percentage and snapshot with the output of the tools inside the machine. Then stop the machine.
- [ ] **Step 3: Measure the first picture** three times in the Flatpak. Write the time to standard error if `LANTERN_TIMING=1` is set. Expected: less than 2 seconds.
- [ ] **Step 4: Search for rule breaks**

```bash
grep -rnE 'org\.gnome|org\.javagi' core/src && echo "GNOME code in core"
grep -rniE 'lvm|btrfs|luks|stratis|zfs|thin' app/src/main && echo "technology name in app"
grep -rn 'ProcessBuilder' core/src/main app/src/main
grep -rnE 'default( ->|:)' core/src/main app/src/main
```

Expected: the first two print nothing. The third shows only `HostCommandRunner`. The fourth shows no switch over `Role` or `Fact`.

- [ ] **Step 5: Test the keyboard and the screen reader names.** Use the whole app with the keyboard only. Report whether you listened to Orca or only read the labels in the code.
- [ ] **Step 6: Ask the user the three questions of "Ready when"**: which place is the fullest, which disks hold a place, and where unused space is.
- [ ] **Step 7: Write `docs/stage-one-results.md`** with each point of "Ready when", its proof, and what nobody tested. Commit with the message `Record the results of stage one`.
- [ ] **Step 8: Stop.** Do not push or merge.
