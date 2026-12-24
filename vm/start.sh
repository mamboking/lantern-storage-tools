#!/usr/bin/env bash
# Starts a clean Fedora virtual machine with seven empty test disks.
set -euo pipefail
source "$(dirname "$0")/common.sh"

imageAddress=https://dl.fedoraproject.org/pub/fedora/linux/releases/45/Cloud/x86_64/images/Fedora-Cloud-Base-Generic-45-1.4.x86_64.qcow2
imageSum=50bdc5e70f6a24f540932d15411c1c6ae9fcfa40fb990d876d83c5cc823b2ad0
diskCount=7

if machineRuns; then
  echo "The machine already runs. Stop it first with vm/stop.sh." >&2
  exit 1
fi
mkdir -p "$machineFolder"
cd "$machineFolder"

if [ ! -f fedora.qcow2 ]; then
  echo "Downloading the Fedora image (607 MB)"
  curl --fail --location --continue-at - --output fedora.qcow2.part "$imageAddress"
  mv fedora.qcow2.part fedora.qcow2
fi
if ! echo "$imageSum  fedora.qcow2" | sha256sum --check --status; then
  echo "The checksum of $machineFolder/fedora.qcow2 is wrong. Delete the file and start again." >&2
  exit 1
fi

[ -f ssh-key ] || ssh-keygen -q -t ed25519 -N "" -C lantern-test -f ssh-key

rm -rf seed seed.iso system.qcow2 test-disk-*.qcow2 machine.pid console.log
mkdir seed
printf 'instance-id: lantern-%s\nlocal-hostname: lantern-test\n' "$(date +%s)" >seed/meta-data
cat >seed/user-data <<CONFIG
#cloud-config
users:
  - name: lantern
    shell: /bin/bash
    sudo: ALL=(ALL) NOPASSWD:ALL
    ssh_authorized_keys:
      - $(cat ssh-key.pub)
CONFIG
runFromManager xorriso -as genisoimage -quiet -volid cidata -joliet -rational-rock \
  -output "$machineFolder/seed.iso" "$machineFolder/seed"
runFromManager qemu-img create -q -f qcow2 -F qcow2 \
  -b "$machineFolder/fedora.qcow2" "$machineFolder/system.qcow2" 12G

diskOptions=(-drive "if=none,id=system,format=qcow2,file=$machineFolder/system.qcow2"
  -device virtio-blk-pci,drive=system,bootindex=1)
for ((number = 1; number <= diskCount; number++)); do
  diskFile="$machineFolder/test-disk-$number.qcow2"
  runFromManager qemu-img create -q -f qcow2 "$diskFile" 4G
  diskOptions+=(-drive "if=none,id=test$number,format=qcow2,file=$diskFile"
    -device "virtio-blk-pci,drive=test$number,serial=LANTERN-$number")
done

runFromManager qemu-system-x86_64 -enable-kvm -cpu host -smp 4 -m 4096 -display none \
  "${diskOptions[@]}" -cdrom "$machineFolder/seed.iso" \
  -nic "user,model=virtio-net-pci,hostfwd=tcp:127.0.0.1:$sshPort-:22" \
  -serial "file:$machineFolder/console.log" -monitor none \
  </dev/null >"$machineFolder/qemu.log" 2>&1 &
echo $! >machine.pid
disown

echo "Waiting for the machine"
deadline=$((SECONDS + 120))
until runInMachine true 2>/dev/null; do
  if [ "$SECONDS" -ge "$deadline" ] || ! machineRuns; then
    echo "The machine does not answer. The end of its logs:" >&2
    tail -n 30 qemu.log console.log >&2
    exit 1
  fi
  sleep 2
done
runInMachine cloud-init status --wait >/dev/null || true
echo "Installing the storage tools in the machine"
runInMachine sudo dnf --assumeyes --quiet install \
  lvm2 btrfs-progs cryptsetup mdadm xfsprogs >/dev/null
echo "The machine is ready."
