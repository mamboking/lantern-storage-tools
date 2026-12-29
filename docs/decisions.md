# Decisions

Date: 2026-12-24. These decisions cover all three stages. The design of stage
one is in `superpowers/specs/2026-12-24-read-only-picture-design.md`.

## Purpose

The user inspects and changes storage only a few times a year. Each time, the
user must search the man pages for the right commands. The app removes that
search. It works if a person can open it after six months, understand the
storage at a glance, and take a snapshot or add a disk without a man page.

## How it works

- The app is goal-based, for example "Add space". Actions on one layer are in
  the details of an item.
- A plug-in names its tools, reads their output and turns a goal into a list
  of commands. A plug-in never changes storage. The app runs the plan.
- The app shows the exact commands before it runs them.
- The app asks for the password once for each plan. It asks at most once in
  each session to unlock the details that need root.
- A plan runs as a separate process and continues if the app closes.
- The command runner has a required parameter that protects real storage. It
  permits only reading, only test disks, or all disks.
- A terminal app or a KDE app must be possible later. Stratis, RAID and ZFS must
  fit with one new plug-in each.
- If a step fails, the app stops, reads the real state and offers a new plan.
- A passphrase never appears in a command. The system journal records commands.
- The first version supports btrfs, and thin LVM with ext4 or xfs. It offers
  snapshots only on those two.
- The language is Java with Java-GI. The storage core has no GNOME code. The
  branch `spike/java-gi` proves the risky parts. Its README has the findings.

## License

The license is Apache 2.0 since 2026-12-29. Before, it was GPL 3 or later. The Java-GI libraries keep
their own license, LGPL 2.1.

## Opening screen

The mockup is in `docs/mockups/opening-screen`. Open `a-places.html`.

- The top shows places. A place is one thing that can grow or have a snapshot
  by itself: one filesystem, or one btrfs subvolume.
- A place shows its friendly name first and its mount points below the name.
- The bottom shows one closed line for each pool or disk. An open line shows
  the layers of that technology under their native names. The app never merges
  two layers into one.
- A line has the name of the disk if there is one disk. It has the name of the
  pool if there are several disks.
- There is no "Worth knowing" section. A danger, such as a pool that is almost
  full, appears on the item itself. A place in danger has a yellow background.
- Every mounted filesystem on a disk of this computer is a place.

## Decisions in the plan of stage one

- `Role` is an enum and `Fact` is a sealed type. The compiler rejects a `switch` expression that forgets a case for both. The rule is: no `default` branch in a switch over either one.
- `core` works out the order of the layers from what sits on what. A plug-in gives the layer names and the links. A fixed order cannot show both "LVM on encryption" and "encryption on LVM".
- A plug-in has no separate list of tools. The first word of each command names the tool, and exit code 127 shows that it is missing.
- All percentages round down. A place at 89.6% shows 89%, so a text of 90% always comes with the warning.
- Loop devices are hidden, because they are files and not disks.
- A mounted ZFS dataset has no block device in `lsblk`. It appears as a place in a group of its own, with the technology "Not supported yet".
- The app loads the Java class `GLib` first. Java-GI 1.0.0-RC3 can stop forever at the start if two
  threads load its classes at the same time.
- Loop devices and other hidden devices leave the picture before the plug-ins run. Storage inside a
  file on a disk does not appear.

## Order of work

1. The read-only picture. This stage is complete.
2. Text size, theme and the jump to the map. The design is in
   `superpowers/specs/2026-12-29-reading-comfort-design.md`. The plan is in
   `superpowers/plans/2026-12-29-reading-comfort.md` and the owner approved it on
   2026-12-29. The next step is to build it in one session, without an agent for each task.
3. Snapshots
4. New disks, new volumes, more space
