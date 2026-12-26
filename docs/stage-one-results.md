# Results of stage one

Date: 2026-12-24. This file compares the first version with the section "Ready when" of the
[design](superpowers/specs/2026-12-24-read-only-picture-design.md).

## The picture is correct

**This computer, before "Unlock details".** The screens show the same disks, partitions, volumes
and mount points as `lsblk`, and the same sizes and percentages as `findmnt`. The Samsung disk has
429 GiB that no partition uses.

**This computer, after "Unlock details".** The saved output of the real tools gives the expected
picture: `vg0` is full, and `thinbkup_pool` is 34% full. The section "What nobody tested" lists what
is open for the password prompt.

**The virtual machine.** The app ran inside the machine, before and with `--unlock`. Each place,
layer, size and snapshot matched the output of `lsblk`, `lvs`, `vgs`, `pvs`, `df` and `btrfs`. The
warning for the pool at 82% appeared.

The percentages can differ from `df` in two ways. The app rounds down, and `df` rounds up. For
ext4, `df` also leaves out the space that is reserved for the administrator. For example, `/boot`
shows 26% in the app and 29% in `df`.

## The first picture appears in less than two seconds

The Flatpak needed 1.48 to 1.49 seconds in three starts. It uses 193 MB of memory. Without the
two memory options it used 278 MB.

## All tests pass

`mvn -B test` runs 142 tests. All pass.

## The owner can answer three questions

The owner answered the three questions on 2026-12-26. All answers are correct:

- The fullest place is Home.
- The WD Blue disk holds `localbkup`.
- The Samsung disk and the WD Blue disk have unused space.

## What else was tested

- The Tab key reaches all 45 boxes of the sample `virtual-machine`. The connected boxes light up.
- After a change of the storage, the scroll position, the open lines and the focus stay.
- Three clicks on "Unlock details" open one prompt. A canceled prompt shows no message.
- If a disk disappears while its page is open, the app returns to the opening screen.
- A new name of a place is still there after a restart.
- Without its permission, the Flatpak shows the command that gives the permission back.
- With 5,000 btrfs snapshots, the app uses 27 MB of its limit of 64 MB for Java data.

These tests used a throwaway program that is not in the project.

A separate review of the whole branch found five mistakes. Each one is corrected and has a test:

- If `findmnt` failed, the map said "Not mounted". It now says "Not read". Network folders are left
  out, because a dead one blocks `findmnt`.
- Encryption appeared on the wrong side of LVM if one disk had both orders.
- A btrfs subvolume inside a mounted subvolume had a wrong path. The virtual machine showed the real
  output of `btrfs` for this case.
- After a change of disks, the details of the old disk appeared on the new one.
- A missing `pkexec` replaced the whole picture with a page about Flatpak permissions.

## What nobody tested

- The password prompt of the finished app. The owner did not report on it. The unused space on the
  WD Blue disk appears only after "Unlock details", so the unlock probably worked. A canceled prompt
  and a refresh after the unlock are open.
- `PrintPicture --unlock` with a password for `sudo`
- The screen reader Orca. Only the code sets the names for it.
- Another distribution, or older versions of GTK and libadwaita
- That `vm/setup-storage.sh` stops on a real computer. The rules for this work do not allow a start
  of that script outside the virtual machine.

## Known small defects

- With `sudo`, a wrong password looks like a canceled prompt.
- A volume that is newer than the last unlock can say "no snapshots". A new physical volume can say
  that it has no group.
- If a command ignores the time limit, the app says that it failed and not that it was too slow.
- If a root command hangs in the kernel, "Unlock details" stays off until a restart.
- A read-only installer stick gets the "almost full" warning.
- An old refresh can replace a newer unlock for a short time.
- If the file `names.json` contains only `null`, every read stops.
- An item page loses the keyboard focus when its data changes.
- If you close the app, an open password prompt stays open.
- If the virtual machine starts too slowly, `vm/start.sh` leaves it running. An old `machine.pid` can
  confuse the scripts in `vm/`.
