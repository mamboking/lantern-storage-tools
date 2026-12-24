#!/usr/bin/env bash
# Creates the test storage. It runs only inside the virtual machine of vm/start.sh, and only on
# the disks with the serial numbers LANTERN-1 to LANTERN-7. It deletes everything on them.
set -euo pipefail

systemd-detect-virt --vm --quiet || { echo "This script runs only in a virtual machine." >&2; exit 1; }

testPassphrase="only for the test machine"

diskPath() {
  local link="/dev/disk/by-id/virtio-LANTERN-$1"
  [ -b "$link" ] || { echo "The test disk LANTERN-$1 is missing." >&2; exit 1; }
  readlink -f "$link"
}

# Reads the lines for sfdisk from the standard input.
createPartitions() {
  sfdisk --quiet --label gpt "$1"
  udevadm settle
}

# The weak key setting saves time. It is good enough for test data.
encrypt() {
  printf %s "$testPassphrase" | cryptsetup luksFormat --batch-mode \
    --pbkdf pbkdf2 --pbkdf-force-iterations 1000 --key-file - "$1"
}

unlock() {
  printf %s "$testPassphrase" | cryptsetup open --key-file - "$1" "$2"
}

writeRandomFile() {
  dd if=/dev/urandom of="$1" bs=1M count="$2" status=none
}

setUpBtrfs() {
  local number disk
  for number in 1 2; do
    disk=$(diskPath "$number")
    echo ',,' | createPartitions "$disk"
    encrypt "${disk}1"
    unlock "${disk}1" "data-$number"
  done
  mkfs.btrfs --quiet --label data --data raid1 --metadata raid1 \
    /dev/mapper/data-1 /dev/mapper/data-2
  mkdir -p /mnt/data /srv/photos
  mount /dev/mapper/data-1 /mnt/data
  btrfs subvolume create /mnt/data/documents
  btrfs subvolume create /mnt/data/photos
  btrfs subvolume create /mnt/data/projects
  mkdir /mnt/data/photos/raw /mnt/data/.snapshots
  btrfs subvolume create /mnt/data/photos/raw/2026
  writeRandomFile /mnt/data/documents/letter 50
  writeRandomFile /mnt/data/photos/raw/2026/photo 300
  btrfs subvolume snapshot -r /mnt/data/documents /mnt/data/.snapshots/documents-1
  writeRandomFile /mnt/data/documents/invoice 20
  btrfs subvolume snapshot -r /mnt/data/documents /mnt/data/.snapshots/documents-2
  btrfs subvolume snapshot -r /mnt/data/photos /mnt/data/.snapshots/photos-1
  mount -o subvol=photos /dev/mapper/data-1 /srv/photos
}

poolPercent() {
  lvs --noheadings --options data_percent test-work/pool | tr -d ' ' | cut -d. -f1
}

setUpThinLvm() {
  local thirdDisk fourthDisk fileNumber=0
  thirdDisk=$(diskPath 3)
  fourthDisk=$(diskPath 4)
  pvcreate --quiet "$thirdDisk" "$fourthDisk"
  vgcreate --quiet test-work "$thirdDisk" "$fourthDisk"
  lvcreate --quiet --type thin-pool --size 4G --name pool test-work
  lvcreate --quiet --thin --virtualsize 3G --name projects test-work/pool
  lvcreate --quiet --thin --virtualsize 6G --name machines test-work/pool
  mkfs.ext4 -q /dev/test-work/projects
  mkfs.xfs -q /dev/test-work/machines
  mkdir -p /srv/projects /srv/machines /srv/plain
  mount /dev/test-work/projects /srv/projects
  mount /dev/test-work/machines /srv/machines
  writeRandomFile /srv/projects/archive 1200
  sync
  while [ "$(poolPercent)" -lt 82 ]; do
    fileNumber=$((fileNumber + 1))
    writeRandomFile "/srv/machines/image-$fileNumber" 64
    sync
  done
  lvcreate --quiet --snapshot --name projects-1 test-work/projects
  lvcreate --quiet --snapshot --name projects-2 test-work/projects
  lvcreate --quiet --snapshot --name machines-1 test-work/machines

  lvcreate --quiet --yes --size 1G --name plain test-work
  encrypt /dev/test-work/plain
  unlock /dev/test-work/plain plain-open
  mkfs.ext4 -q /dev/mapper/plain-open
  mount /dev/mapper/plain-open /srv/plain
}

setUpLockedDisk() {
  local disk
  disk=$(diskPath 5)
  echo ',2G' | createPartitions "$disk"
  encrypt "${disk}1"
}

setUpRaid() {
  local disk
  disk=$(diskPath 7)
  printf ',2G\n,,\n' | createPartitions "$disk"
  mdadm --create /dev/md/array --quiet --run --level 1 --raid-devices 2 --metadata 1.2 \
    "${disk}1" "${disk}2"
  mkfs.xfs -q /dev/md/array
  mkdir -p /srv/array
  mount /dev/md/array /srv/array
}

# The braces make bash read the whole script first. The commands cannot take the rest of it as input.
{
  for number in 1 2 3 4 5 6 7; do
    diskPath "$number" >/dev/null
  done
  # Each function uses its own disks, so that all four can run at the same time.
  jobIds=()
  for setUp in setUpBtrfs setUpThinLvm setUpLockedDisk setUpRaid; do
    "$setUp" &
    jobIds+=($!)
  done
  for jobId in "${jobIds[@]}"; do
    wait "$jobId"
  done
  udevadm settle
  lsblk
  lvs --all
  btrfs subvolume list -a -p -u -q /mnt/data
  exit
} </dev/null
