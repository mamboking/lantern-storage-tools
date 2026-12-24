# Virtual machine for tests

These scripts start a Fedora virtual machine with seven small test disks. Only this machine
gets test storage. No script changes the disks of your computer.

## What you need

- The Flatpak `org.virt_manager.virt-manager` with its QEMU extension
- KVM, which means that `/dev/kvm` exists
- About 5 GB of free space in your home folder
- `JAVA_HOME` with Java 25, to record a sample

The first start downloads the Fedora cloud image (607 MB) and compares its checksum. All large
files are in `~/.var/app/org.virt_manager.virt-manager/data/lantern-test/`.

## Use the machine

Run these commands in the project folder.

Start a clean machine. This deletes the test disks of the last start.

```bash
vm/start.sh
```

Create the test storage inside the machine:

```bash
source vm/common.sh
runInMachine sudo bash -s < vm/setup-storage.sh
```

Do not start `vm/setup-storage.sh` directly. It deletes everything on the test disks. It stops
if it does not run in a virtual machine, or if one of the seven test disks is missing.

Record the output of all read commands in `samples/virtual-machine`:

```bash
vm/record.sh
```

Open a shell in the machine:

```bash
runInMachine
```

Stop the machine:

```bash
vm/stop.sh
```

## The test storage

| Disks | Storage |
|---|---|
| 1 and 2 | LUKS and btrfs `raid1`, with subvolumes and snapshots |
| 3 and 4 | Thin LVM with ext4, xfs, snapshots and an almost full pool, and an ordinary volume with LUKS |
| 5 | A locked LUKS partition of 2 GiB, and unused space |
| 6 | Empty |
| 7 | Software RAID 1 with xfs |
