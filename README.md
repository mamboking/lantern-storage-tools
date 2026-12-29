# Lantern Storage

Lantern Storage is a GNOME app that shows the storage of a Linux computer. It shows where your
files are, how full each place is, and which disks and pools hold it. You do not need to read a
man page first.

![The opening screen with the places and the start of the storage map](docs/images/opening-screen.png)

The app supports btrfs, and ordinary and thin LVM with ext4 or xfs. It also shows partitions and
LUKS encryption. Storage of other kinds appears as "Not supported yet".

This version changes nothing on your disks. It only runs read commands. Some details need
administrator rights, for example how full a thin pool is. For these details, select
"Unlock details" and type your password.

## Run it without Flatpak

You need Java 25 or newer, GTK and libadwaita. The oldest versions that we tested are GTK 4.24.2
and libadwaita 1.10.0.

1. Extract the archive `lantern-storage-0.1.0.zip`.
2. Open a terminal in the new folder `lantern-storage-0.1.0`.
3. Run this command:

```bash
java --enable-native-access=ALL-UNNAMED --class-path "lib/*" tech.overtondata.lantern.app.LanternApp
```

To print the same picture as text, run this command in the same folder:

```bash
java --class-path "lib/*" tech.overtondata.lantern.text.PrintPicture
```

Add `--unlock` to the end to read all details. Then `sudo` asks for your password.

## Build it

You need a JDK 25 and Maven. Set `JAVA_HOME` to the folder of the JDK, and run this command in the
project folder:

```bash
mvn package
```

This command runs all tests. It creates the archive `app/target/lantern-storage-0.1.0.zip`.

The tests use saved output of real tools in the folder `samples`. One test runs `lsblk` on your
computer. No test changes your storage.

## Build and install the Flatpak

You need `flatpak` and the runtime `org.gnome.Platform` 51. Install the runtime from Flathub:

```bash
flatpak install flathub org.gnome.Platform//51
```

Build the app and install it for your user:

```bash
flatpak/build.sh
```

Start it:

```bash
flatpak run tech.overtondata.LanternStorage
```

The app has the permission to talk to `org.freedesktop.Flatpak`. It needs this permission to run
the read commands outside the sandbox. With this permission, an app can run any command as you.

## Open the app on a saved sample

After `mvn package`, run this command in the project folder:

```bash
"$JAVA_HOME/bin/java" --enable-native-access=ALL-UNNAMED \
  --class-path "app/target/classes:app/target/test-classes:core/target/test-classes:app/target/lib/*" \
  tech.overtondata.lantern.app.SampleApp samples/virtual-machine --unlock
```

## Test with a virtual machine

The folder `vm` has scripts that start a virtual machine with test disks. Read
[vm/README.md](vm/README.md).

## Documents

- [The design of the first version](docs/superpowers/specs/2026-12-24-read-only-picture-design.md)
- [Decisions](docs/decisions.md)

## License

Copyright 2026 Kevin Hostelley. Lantern Storage has the Apache License, Version 2.0. See
[LICENSE](LICENSE).
