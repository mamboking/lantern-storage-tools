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

## Decisions in the plan of text size, theme and jump

- The zoom is one CSS rule: `window, popover, tooltip { font-size: 1.25rem; }`. The unit `rem` is the
  text size of the desktop, so the zoom multiplies it. A percentage does not work, because GTK resets
  the text size in popovers.
- The file `preferences.json` is in the configuration folder. The names of places stay in the data
  folder, because they are data.
- The jump waits until the box has the same position in two frames. Then it scrolls, and then it moves
  the focus. During the focus change, GTK must not scroll. It still knows the old positions and would
  scroll too far.
- GTK sorts the Tab order by the height on the screen. The class `TileWithJump` sets the order from a
  tile to its jump button.
- To replace a method of a GTK class, register the Java class with `Types.register`. Java-GI
  1.0.0-RC3 does not do this itself. It can derive only from a class whose structure GTK publishes,
  such as `Bin`.
- A change of the zoom does not build the opening page again. It changes the widths of the tiles, and
  then keeps the focused item, or the first visible one, at its place in the view.
- If the window is too narrow for the button texts at the present zoom, the header shows icons. A
  breakpoint of libadwaita does this. A window with a breakpoint needs a fixed smallest size, which
  is 440 by 300 pixels.
- Each header has its own title label. The title of GNOME keeps a smallest width, and makes a narrow
  window wider at a large zoom.

## Order of work

1. The read-only picture. This stage is complete.
2. Text size, theme and the jump to the map. The design is in
   `superpowers/specs/2026-12-29-reading-comfort-design.md`. The plan is in
   `superpowers/plans/2026-12-29-reading-comfort.md`. This work is complete. The results are in
   `reading-comfort-results.md`. The owner accepted the installed app on 2026-12-29.
3. Snapshots. This is the next stage. It starts with a design.
4. New disks, new volumes, more space
