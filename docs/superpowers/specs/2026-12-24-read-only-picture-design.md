# Stage one: the read-only picture

Date: 2026-12-24. Status: waiting for approval.

Points marked "(call)" are choices that the writer made. The project owner did
not discuss them. Read those points first.

## Why

The owner inspects or changes storage only a few times a year. Each time, the
owner must search the man pages for the right commands. This happened with
btrfs and it happens now with LVM.

Lantern (call: the name comes from the project folder) removes that search. It
is an open source GNOME app. Stage one shows the storage of the computer.
Later stages add snapshots, then new disks, new volumes and more space.

## Goals

- A person opens the app after six months and understands the storage at a
  glance.
- The app shows which places are full, and how each place is built.
- The app shows space that nothing uses.
- The app supports btrfs, ordinary LVM and thin LVM, with LUKS encryption.
- The structure lets us add a storage technology without a change to the
  screens.

## Non-goals

- Stage one does not change storage. It has no buttons for later stages.
- Stage one does not support Stratis, software RAID or ZFS. It shows them as
  "not supported yet".
- The app does not load plug-ins from outside its own package.

## What makes it a failure

- The app shows a gap in its knowledge as a fact.
- The app merges two layers into one, or forces one technology into the shape
  of another.
- A person needs to know an LVM term to answer "what is full?".

## Approaches

### Who does the work that needs root

| Approach | Advantage | Cost |
|---|---|---|
| UDisks2 and its add-ons | No root code of our own | Two layered packages on Silverblue. The app cannot show exact commands. |
| Our own root service | Full control and recovery | Root code to install and maintain on the host. |
| A mix of both | Less code of our own | One plan crosses two systems. |
| Plug-ins that define commands | No host installation. The commands on screen are the commands that run. | One password for each plan. The Flatpak sandbox gives little protection. |

The owner proposed the fourth approach and we chose it. A test on the branch
`spike/java-gi` proved it on Fedora Silverblue 45.

### Opening screen

We compared places first, a layer map, and a sidebar with details. The first
layer map had fixed columns that came from LVM, and it merged partition and
encryption. The owner rejected it.

The owner chose places first, with one closed layer map for each pool or disk
below the places. The mockup is `docs/mockups/opening-screen/a-places.html`.

### Language

We compared Python, Rust, Java, Go, Vala and Perl. The owner chose Java. Its
strict types force the code to handle every kind of layer.

## The screens

### Opening screen

The top section is "Places". A place is one thing that can grow or have a
snapshot by itself. Each tile shows these items, from top to bottom:

1. The friendly name
2. The mount points
3. A bar and a text such as "52% of 400 GiB"
4. The disk or pool, and the number of snapshots

A btrfs subvolume has no size of its own. Its tile has no bar, and says how
much free space it shares.

The bottom section is "How it is put together". It has one line for each
group. A group is a set of connected layers, for example one pool with its
disks. All lines are closed when the app starts.

- If a group has one disk, the line has the name of the disk. If it has several
  disks, the line has the name of the pool.
- The line shows the technology, the unused space and any danger.
- An open line shows the layers under their native names. The files are at the
  top and the disk is at the bottom.
- If the user points at a box or moves the focus to it, the connected boxes
  light up.
- If the user activates a box, the page of that item opens. "Back" returns to
  the same position, with the same lines open.

### Page of an item

The page of a place shows the usage, the mount points, the snapshots and the
list "How it is built". Each row of that list opens to show the facts of one
layer. The page of any other item shows its facts, the places that use it, and
the layers below it.

If one filesystem has several mount points, the page says "One filesystem,
mounted in 3 places". It lists the folder behind each mount point. The app
hides a mount point that shows the same folder as another one at an internal
Silverblue address.

### Names of places

The app uses the first rule that fits:

1. The name that the user gave
2. "System" for the filesystem that has `/` or `/sysroot`
3. "Home" for the filesystem that has the home folders
4. The last folder of the mount point, for example "media"

The user can rename a place on its page. The name changes only in the app. The
app stores it in its own data folder, under the UUID of the filesystem and the
path of the subvolume (call).

### What counts as a place (call)

- A mounted filesystem is a place, except `/boot` and `/boot/efi`. Those two
  appear only in the map.
- A filesystem that is not mounted appears only in the map, as "Not mounted".
- A btrfs subvolume is a place if it is mounted, or if it is directly inside a
  mounted btrfs folder.
- A snapshot is never a place. It appears on the page of its origin.
- The map shows all other subvolumes as one box, for example "214 other
  subvolumes". Container tools can create hundreds of them.
- The app hides optical drives, empty card readers and compressed memory swap.

### Dangers (call)

The app shows "Almost full" in the warning color, with the text, in these
cases:

- The data or the metadata of a thin pool is 80% full or more.
- A filesystem is 90% full or more.

A danger appears on the item, and on the line of its group. There is no
separate section for hints.

## Locked details

Some facts need root. The app reads everything else without a password.

| Technology | Without a password | After "Unlock details" |
|---|---|---|
| Disks, partitions, LUKS | Everything in this stage | No change |
| LVM | Active volumes, their groups and their mounted filesystems | Free space in a group, fullness of a thin pool, snapshots, inactive volumes |
| Btrfs | Mounted subvolumes, total and free space | All subvolumes, snapshots, profile, use of each disk |

- A locked fact says "Unlock to see". It is never empty and never zero.
- If the computer has btrfs, the "Places" section says that unlocking can show
  more places. The app cannot list subvolumes that are not mounted before that.
- "Unlock details" asks for the password at most once in each session.
- If the user cancels the password prompt, the details stay locked. The app
  shows no error.
- Unlocked facts stay on screen until the app closes. The page shows when the
  app read them, for example "Read at 14:02".
- The button then says "Read again". That action asks for the password again
  (call). It is always the choice of the user.

## When the app reads

The app reads the storage when it opens, when the user selects "Refresh", and
when the window gets the focus again. After a change of focus, it reads only if
the last read is older than five seconds (call). It never reads on a timer.

A new read replaces the picture in one step. It keeps the open lines and the
scroll position.

## Structure

The project has two Maven modules (call):

- `core` has the model, the plug-ins and the command runner. It has no GNOME
  code.
- `app` has the screens. It uses Java-GI, GTK 4 and libadwaita.

If Java-GI fails us, we replace only `app`.

### The model

A picture has groups. A group has items, and each item names the items that it
sits on. This makes a graph, because a pool can sit on several disks and carry
several volumes.

Each item has a role and a native layer name. The roles are a closed list:
disk, partition, encryption, pool member, pool, volume, filesystem, unused
space and unsupported. A sealed Java type makes the compiler reject a screen
that forgets a role.

Each fact has one of three states: known, locked or not available. A screen
must handle all three.

### Plug-ins

Stage one has three plug-ins: `basic`, `lvm` and `btrfs`. Each plug-in does
these jobs:

- It names the tools that it needs.
- It names the read commands that work without root.
- It names the read commands that need root.
- It turns the output of its commands into items and facts.

A plug-in never runs a command. It gets text and returns data, so a test needs
no disk. The `basic` plug-in runs first. The other two add their layers to the
devices that `basic` marks as `LVM2_member` or `btrfs`.

| Plug-in | Without root | With root |
|---|---|---|
| `basic` | `lsblk --json --bytes`, `findmnt --json --bytes --real` | None |
| `lvm` | None. It uses the names from `lsblk`. | `lvs`, `vgs`, `pvs` with `--reportformat json` |
| `btrfs` | None. It uses the output of `findmnt`. | `btrfs subvolume list`, `btrfs filesystem usage --raw` |

Most btrfs commands cannot give JSON. The `btrfs` plug-in reads their text, so
it needs more test samples than the others.

Three details matter for the reader of the output:

- LVM doubles each hyphen in a device name. `vg1--localbkup-localbkup` is the
  volume `localbkup` in the group `vg1-localbkup`.
- `lsblk` shows helper devices of a thin pool, with names that end in `_tmeta`,
  `_tdata` or `-tpool`. The app does not show them as items.
- `lsblk` shows the mount points of a btrfs filesystem on only one of its disks.
  All its disks have the same filesystem UUID, so the app joins them by UUID.

### Unused space

The `basic` plug-in finds gaps between and after partitions. It uses the start
and the size of each partition. `lsblk` gives the start in units of 512 bytes.
The `lvm` plug-in reports the free space of a volume group. The app ignores a
gap that is smaller than 1 GiB (call).

### The command runner

Only the command runner starts processes. It does these jobs:

- It runs commands on the host. In a Flatpak, it uses
  `flatpak-spawn --host`.
- It sets the language of the tools to `C`, so that the text is always the
  same.
- It passes each argument separately. It never builds a shell command from a
  name or a path.
- It stops a command after 30 seconds (call). The time at the password prompt
  does not count.

For "Unlock details", the runner makes one `pkexec` call. That call starts a
small fixed script. The script runs all root commands in order and returns the
exit code and the output of each one. If one command fails, the others still
run.

The runner has a fixed list of permitted read commands. It rejects every other
command. This list is the safety limit of stage one.

## When something goes wrong

- If a tool is missing, the app names the tool and shows the rest.
- If one command fails, the app shows what the others found. The affected items
  say "Not read", and their page shows the error text of the tool.
- If the app cannot understand an output, it treats that as a failed command.
  It never guesses.
- If the app meets an unknown layer, it shows the layer as "not supported yet"
  with its type. It still shows the known layers above and below it.
- If LUKS encryption is locked, the map shows it as "Locked", with nothing
  above it.
- If the app cannot run commands on the host, it shows one full-page message
  that explains the missing permission.

## Look and access

- The app follows the GNOME Human Interface Guidelines. If the owner adds
  `champ-ui-guidelines.md`, we compare the screens with it before we build
  them.
- The app supports the light and the dark style through libadwaita.
- A person can use every function with only the keyboard.
- Each box in the map has a label for screen readers, with its layer, its name
  and its usage.
- Color is never the only sign of a danger.

## Package

- The app is a Flatpak on the GNOME 51 runtime. It includes a trimmed Java 25.
- It needs the permission `--talk-name=org.freedesktop.Flatpak`. This lets it
  run commands on the host. The description of the app must say so.
- The license is GPL 3 or later. The owner saw this proposal and had no
  objection.
- We use Java-GI 1.0.0-RC3 and move to 1.0.0 when it is available.
- The application ID is still open. It must match an account or a domain that
  the owner controls. We need it before the first public release.

## Tests

- **Plug-ins:** Tests use saved output of the real tools. The samples cover
  each setup in the mockup, a full pool, a locked LUKS device, a missing tool
  and broken output. We replace serial numbers and UUIDs before we commit a
  sample.
- **Safety:** A test makes sure that the runner rejects a command that is not on
  the list. Another test makes sure that each plug-in uses only listed
  commands.
- **Screens:** The logic that chooses names, dangers and lines is in `core`, so
  that tests need no window.
- **Real storage:** A script prepares a Fedora virtual machine with virtual
  disks. It sets up btrfs on two disks and thin LVM with ext4, xfs and
  snapshots. We compare the picture with the output of the tools.
- **This computer:** We compare the picture with the known state: `vg0` is
  full, 428 GiB is unused on the Samsung disk, and `thinbkup_pool` is about
  35% full.

No test changes a real disk. Only the virtual machine script changes storage,
and it runs only inside the virtual machine.

The virtual machine works through the Virtual Machine Manager Flatpak. We
proved that with a machine that has no operating system. We did not test a full
Fedora system yet.

## Ready when

1. The app shows the picture of this computer and of the virtual machine
   correctly, before and after "Unlock details".
2. The first picture appears in less than two seconds (call). The test app
   needed about 0.5 seconds.
3. All tests pass.
4. The owner can answer three questions without help: which place is the
   fullest, which disks hold a place, and where unused space is.

## Left to the builder

- The names of classes and packages, within the coding rules of the owner
- The exact layout of the output from the unlock script
- The widgets that draw the map
- The use of memory. The test app used about 306 MB. Measure it, and reduce it
  if a simple setting helps.
