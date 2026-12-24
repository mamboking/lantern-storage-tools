// Example data for the mockups. Each group is one pool, or one disk without a pool.
// "layers" lists the native layers of that group from the files down to the hardware.
const GIB = n => n >= 1024 ? (n / 1024).toFixed(1).replace('.0', '') + ' TiB' : n + ' GiB';
const NO_THICK = 'This is an ordinary LVM volume in a full volume group. The app offers snapshots for thin volumes and btrfs.';
const NO_PLAIN = 'This disk has no pool, so there is nothing that can hold a snapshot.';
const today = '2026-12-24';

const luksName = '/dev/mapper/luks-49ffd6d2-f587-4a9c-bde4-8acda97f57ad';
const growSamsung = (volume, mount) => ({ label: 'Unused space on the Samsung SSD', detail: '428 GiB, directly after the partition', max: 428, start: 200,
  steps: amount => [
    ['Grow partition 3 into the unused space', "echo ',+' | sfdisk --force --no-reread -N 3 /dev/nvme0n1"],
    ['Tell the system about the new partition size', 'partx --update --nr 3 /dev/nvme0n1'],
    ['Grow the encryption layer (asks for its passphrase)', 'cryptsetup resize ' + luksName.split('/').pop()],
    ['Grow the physical volume', 'pvresize ' + luksName],
    ['Grow the volume by ' + amount + ' GiB', `lvextend --size +${amount}G vg0/${volume}`],
    ['Grow the xfs filesystem to fill the volume', 'xfs_growfs ' + mount]] });

const newDiskLuks = (mapper, add) => ({ label: 'New disk: /dev/sdd', detail: '2 TiB, empty. Everything on it will be erased.', fixed: '2 TiB', steps: () => [
  ['Create one partition on the new disk', "echo 'type=linux' | sfdisk /dev/sdd"],
  ['Encrypt it (asks for a passphrase)', 'cryptsetup luksFormat /dev/sdd1'],
  ['Unlock it', `cryptsetup open /dev/sdd1 ${mapper}`],
  ['Unlock it at each start', `echo "${mapper} UUID=$(blkid -s UUID -o value /dev/sdd1) none" >> /etc/crypttab`], ...add] });

const SETUPS = {
  yours: { title: 'Your computer', groups: [
    { id: 'samsung', title: 'Samsung SSD 990 EVO', tech: 'LVM', cols: 5, layers: ['Filesystem', 'Logical volume', 'Volume group', 'Physical volume', 'Encryption', 'Partition', 'Disk'], items: [
      { id: 'homefs', place: 'Home', name: 'Home', layer: 'Filesystem', at: [3, 1], used: .52, size: 400, sub: 'xfs', dev: '/var/home', on: ['homelv'], facts: { Filesystem: 'xfs', Encrypted: 'Yes' }, space: [growSamsung('home', '/var/home')], snap: NO_THICK },
      { id: 'rootfs', place: 'System', name: 'System', layer: 'Filesystem', at: [4, 1], used: .36, size: 100, sub: 'xfs', dev: '/sysroot, /etc, /var', on: ['rootlv'], mounts: [['/sysroot', 'the whole filesystem'], ['/etc', '/ostree/deploy/fedora/deploy/91de477c…/etc'], ['/var', '/ostree/deploy/fedora/var']], facts: { Filesystem: 'xfs', Encrypted: 'Yes' }, space: [growSamsung('root', '/var')], snap: NO_THICK },
      { id: 'efifs', place: 'efi', name: 'efi', used: .01, size: 1, space: 'This small startup filesystem does not need more space.', snap: NO_PLAIN, layer: 'Filesystem', at: [1, 1], sub: 'vfat', dev: '/boot/efi', on: ['p1'], facts: { Filesystem: 'vfat', Used: '1%' } },
      { id: 'bootfs', place: 'boot', name: 'boot', used: .26, size: 2, space: 'Another partition follows directly after this one.', snap: NO_PLAIN, layer: 'Filesystem', at: [2, 1], sub: 'ext4', dev: '/boot', on: ['p2'], facts: { Filesystem: 'ext4', Used: '26%' } },
      { id: 'homelv', name: 'home', layer: 'Logical volume', at: [3, 1], sub: '400 GiB', dev: 'vg0/home', on: ['vg0'], facts: { Size: '400 GiB', Type: 'Ordinary, not thin' }, only: ['Grow volume…', 'Rename…'] },
      { id: 'rootlv', name: 'root', layer: 'Logical volume', at: [4, 1], sub: '100 GiB', dev: 'vg0/root', on: ['vg0'], facts: { Size: '100 GiB', Type: 'Ordinary, not thin' }, only: ['Grow volume…', 'Rename…'] },
      { id: 'vg0', pool: true, name: 'vg0', layer: 'Volume group', at: [3, 2], used: 1, size: 500, sub: 'full', dev: 'vg0', on: ['pv0'], facts: { Size: '500 GiB', 'Not given out': '0 GiB' }, only: ['Create volume…', 'Rename…'] },
      { id: 'pv0', name: 'Physical volume', layer: 'Physical volume', at: [3, 2], sub: '500 GiB', dev: luksName, on: ['luks0'], facts: { Size: '500 GiB' }, only: ['Grow to fill the layer below…'] },
      { id: 'luks0', name: 'LUKS encryption', layer: 'Encryption', at: [3, 2], sub: 'unlocked', dev: luksName, on: ['p3'], facts: { State: 'Unlocked' }, only: ['Change passphrase…', 'Back up header…'] },
      { id: 'p1', name: 'Partition 1', layer: 'Partition', at: [1, 1], sub: '1 GiB', dev: '/dev/nvme0n1p1', on: ['nvme'], facts: { Size: '1 GiB' } },
      { id: 'p2', name: 'Partition 2', layer: 'Partition', at: [2, 1], sub: '2 GiB', dev: '/dev/nvme0n1p2', on: ['nvme'], facts: { Size: '2 GiB' } },
      { id: 'p3', name: 'Partition 3', layer: 'Partition', at: [3, 2], sub: '500 GiB', dev: '/dev/nvme0n1p3', on: ['nvme'], facts: { Size: '500 GiB' }, only: ['Grow partition…'] },
      { id: 'free0', free: true, name: 'Not used', layer: 'Partition', at: [5, 1], sub: '428 GiB', dev: 'After partition 3', on: ['nvme'], facts: { Size: '428 GiB' }, only: ['Create partition…'] },
      { id: 'nvme', disk: true, name: 'Samsung SSD 990 EVO', layer: 'Disk', at: [1, 5], sub: '931 GiB, NVMe', dev: '/dev/nvme0n1', on: [], facts: { Size: '931 GiB', Connection: 'NVMe, internal' }, only: ['Disk health…'] }] },
    { id: 'wd', title: 'WD Blue SA510', tech: 'Thin LVM', cols: 3, layers: ['Filesystem', 'Logical volume', 'Thin pool', 'Volume group', 'Physical volume', 'Encryption', 'Partition', 'Disk'], items: [
      { id: 'bkfs', place: 'Local backup', name: 'Local backup', layer: 'Filesystem', at: [1, 2], used: .48, size: 500, sub: 'xfs', dev: '/var/mnt/localbkup', on: ['bklv'], facts: { Filesystem: 'xfs', Encrypted: 'Yes' }, snaps: [],
        space: [{ label: 'Free space in the thin pool', detail: '456 GiB', max: 456, start: 200, steps: amount => [['Grow the volume by ' + amount + ' GiB', `lvextend --size +${amount}G vg1-localbkup/localbkup`], ['Grow the xfs filesystem to fill the volume', 'xfs_growfs /var/mnt/localbkup']] }],
        snap: name => [['Take the snapshot', `lvcreate --snapshot --name localbkup-${name} vg1-localbkup/localbkup`]] },
      { id: 'bklv', name: 'localbkup', layer: 'Logical volume', at: [1, 2], sub: '500 GiB, thin', dev: 'vg1-localbkup/localbkup', on: ['tp1'], facts: { 'Promised size': '500 GiB', 'Real size': '244 GiB' }, only: ['Grow volume…', 'Rename…'] },
      { id: 'tp1', pool: true, name: 'thinbkup_pool', layer: 'Thin pool', at: [1, 2], used: .35, size: 700, sub: 'metadata 22%', dev: 'vg1-localbkup/thinbkup_pool', on: ['vg1'], facts: { Data: '35% of 700 GiB', Metadata: '22% of 88 MiB' }, only: ['Create volume…', 'Grow pool…', 'Grow metadata…'] },
      { id: 'free1', free: true, name: 'Not used', layer: 'Thin pool', at: [3, 1], sub: '231 GiB', dev: 'In vg1-localbkup', on: ['vg1'], facts: { Size: '231 GiB' }, only: ['Give to the thin pool…'] },
      { id: 'vg1', name: 'vg1-localbkup', layer: 'Volume group', at: [1, 3], sub: '931 GiB', dev: 'vg1-localbkup', on: ['pv1'], facts: { Size: '931 GiB', 'Not given out': '231 GiB' }, only: ['Rename…'] },
      { id: 'pv1', name: 'Physical volume', layer: 'Physical volume', at: [1, 3], sub: '931 GiB', dev: 'luks-4853f116…', on: ['luks1'], facts: { Size: '931 GiB' } },
      { id: 'luks1', name: 'LUKS encryption', layer: 'Encryption', at: [1, 3], sub: 'unlocked', dev: 'luks-4853f116…', on: ['sda1'], facts: { State: 'Unlocked' }, only: ['Change passphrase…', 'Back up header…'] },
      { id: 'sda1', name: 'Partition 1', layer: 'Partition', at: [1, 3], sub: '931 GiB', dev: '/dev/sda1', on: ['sda'], facts: { Size: '931 GiB' } },
      { id: 'sda', disk: true, name: 'WD Blue SA510', layer: 'Disk', at: [1, 3], sub: '931 GiB, SATA', dev: '/dev/sda', on: [], facts: { Size: '931 GiB', Connection: 'SATA, internal' }, only: ['Disk health…'] }] },
    ...[['media', 'Media', 'Seagate Desktop', 'sdc', '/var/mnt/media'], ['mediabk', 'Media backup', 'Seagate Expansion', 'sdb', '/var/mnt/mediabkup']].map(([id, place, disk, dev, mount]) => (
      { id, title: disk, tech: 'No pool', cols: 1, layers: ['Filesystem', 'Partition', 'Disk'], items: [
        { id: id + 'fs', place, name: place, layer: 'Filesystem', at: [1, 1], used: .5, size: 7452, sub: 'xfs', dev: mount, on: [id + 'p'], facts: { Filesystem: 'xfs', Encrypted: 'No' }, space: 'The filesystem already fills this disk, and it is not in a pool, so another disk cannot join it.', snap: NO_PLAIN },
        { id: id + 'p', name: 'Partition 1', layer: 'Partition', at: [1, 1], sub: '7.3 TiB', dev: `/dev/${dev}1`, on: [id + 'd'], facts: { Size: '7.3 TiB' } },
        { id: id + 'd', disk: true, name: disk, layer: 'Disk', at: [1, 1], sub: '7.3 TiB, USB', dev: '/dev/' + dev, on: [], facts: { Size: '7.3 TiB', Connection: 'USB, external' }, only: ['Disk health…'] }] }))],
    notes: [['428 GiB on the Samsung SSD is not used', 'Home and System can grow into it.', 'homefs'], ['Media and Media backup are not encrypted', 'Both are on external USB disks.', 'mediafs']] },

  btrfs: { title: 'Btrfs on two disks', groups: [
    { id: 'data', title: 'data', tech: 'Btrfs', cols: 6, layers: ['Subvolume', 'Btrfs filesystem', 'Encryption', 'Partition', 'Disk'], items: [
      ...[['docs', 'Documents', 'documents', 1, ['2026-12-23', '2026-12-16', '2026-12-01']], ['photos', 'Photos', 'photos', 3, ['2026-12-01']], ['projects', 'Projects', 'projects', 5, []]].map(([id, place, sub, col, snaps]) => (
        { id, place, name: place, layer: 'Subvolume', at: [col, 2], sub: snaps.length ? snaps.length + (snaps.length > 1 ? ' snapshots' : ' snapshot') : 'no snapshots', shares: 'Shares 1.2 TiB of free space with the other subvolumes', dev: '/mnt/data/' + sub, on: ['bfs'], facts: { Size: 'No fixed size', Encrypted: 'Yes' }, snaps, only: ['Set a size limit…', 'Rename…'],
          space: [newDiskLuks('luks-data3', [['Add the disk to the pool', 'btrfs device add /dev/mapper/luks-data3 /mnt/data'], ['Spread the data over all disks (can take hours)', 'btrfs balance start --full-balance /mnt/data']])],
          snap: name => [['Take a read-only snapshot', `btrfs subvolume snapshot -r /mnt/data/${sub} /mnt/data/.snapshots/${sub}-${name}`]] })),
      { id: 'bfs', pool: true, name: 'data', layer: 'Btrfs filesystem', at: [1, 6], used: .4, size: 2048, sub: 'two copies of all data', dev: '/mnt/data', on: ['bl1', 'bl2'], facts: { Used: '0.8 of 2 TiB', Profile: 'raid1, two copies', Disks: '2' }, only: ['Create subvolume…', 'Check all data (scrub)…', 'Change profile…'] },
      ...[1, 2].flatMap(n => { const at = [n * 3 - 2, 3], dev = '/dev/sd' + 'ab'[n - 1]; return [
        { id: 'bl' + n, name: 'LUKS encryption', layer: 'Encryption', at, sub: 'unlocked', dev: '/dev/mapper/luks-data' + n, on: ['bp' + n], facts: { State: 'Unlocked' }, only: ['Change passphrase…', 'Back up header…'] },
        { id: 'bp' + n, name: 'Partition 1', layer: 'Partition', at, sub: '2 TiB', dev: dev + '1', on: ['bd' + n], facts: { Size: '2 TiB' } },
        { id: 'bd' + n, disk: true, name: 'Disk ' + n, layer: 'Disk', at, sub: '2 TiB, SATA', dev, on: [], facts: { Size: '2 TiB', Connection: 'SATA' }, only: ['Disk health…', 'Replace disk…'] }]; })] }],
    notes: [['Projects has no snapshots', 'The other subvolumes do.', 'projects']] },

  lvm: { title: 'Thin LVM with snapshots', groups: [
    { id: 'work', title: 'work', tech: 'Thin LVM', cols: 6, layers: ['Filesystem', 'Logical volume', 'Thin pool', 'Volume group', 'Physical volume', 'Disk'], items: [
      ...[['src', 'Projects', 'projects', 'ext4', 300, .71, 1, ['2026-12-23', '2026-12-20'], 'resize2fs /dev/work/projects'], ['vms', 'Virtual machines', 'machines', 'xfs', 900, .64, 3, ['2026-12-10'], 'xfs_growfs /srv/machines']].flatMap(([id, place, lv, fs, size, used, col, snaps, grow]) => [
        { id, place, name: place, layer: 'Filesystem', at: [col, 2], used, size, sub: fs, dev: '/srv/' + lv, on: [id + 'lv'], facts: { Filesystem: fs, Encrypted: 'No' }, snaps,
          space: [{ label: 'Unused space in the volume group', detail: '400 GiB. The thin pool is 82% full, so the pool grows too.', max: 400, start: 100, steps: amount => [['Grow the thin pool first', `lvextend --size +${amount}G work/pool`], ['Grow the volume by ' + amount + ' GiB', `lvextend --size +${amount}G work/${lv}`], [`Grow the ${fs} filesystem to fill the volume`, grow]] }],
          snap: name => [['Take the snapshot', `lvcreate --snapshot --name ${lv}-${name} work/${lv}`]] },
        { id: id + 'lv', name: lv, layer: 'Logical volume', at: [col, 2], sub: snaps.length + (snaps.length > 1 ? ' snapshots' : ' snapshot'), dev: 'work/' + lv, on: ['wpool'], facts: { 'Promised size': GIB(size), 'Real size': Math.round(size * used) + ' GiB' }, only: ['Grow volume…', 'Rename…'] }]),
      { id: 'wpool', pool: true, name: 'pool', layer: 'Thin pool', at: [1, 4], used: .82, size: 1000, sub: 'metadata 61%', warn: true, dev: 'work/pool', on: ['wvg'], facts: { Data: '82% of 1000 GiB', Metadata: '61%', Promised: '1.2 TiB' }, only: ['Create volume…', 'Grow pool…', 'Grow metadata…'] },
      { id: 'wfree', free: true, name: 'Not used', layer: 'Thin pool', at: [5, 2], sub: '400 GiB', dev: 'In work', on: ['wvg'], facts: { Size: '400 GiB' }, only: ['Give to the thin pool…'] },
      { id: 'wvg', name: 'work', layer: 'Volume group', at: [1, 6], sub: '1.4 TiB on 2 disks', dev: 'work', on: ['wpv1', 'wpv2'], facts: { Size: '1.4 TiB', 'Not given out': '400 GiB' }, only: ['Rename…'] },
      ...[1, 2].flatMap(n => { const at = [n * 3 - 2, 3], dev = '/dev/sd' + 'ab'[n - 1]; return [
        { id: 'wpv' + n, name: 'Physical volume', layer: 'Physical volume', at, sub: '700 GiB', dev, on: ['wd' + n], facts: { Size: '700 GiB' }, only: ['Move data away…'] },
        { id: 'wd' + n, disk: true, name: 'Disk ' + n, layer: 'Disk', at, sub: '700 GiB, SATA', dev, on: [], facts: { Size: '700 GiB', Connection: 'SATA' }, only: ['Disk health…'] }]; })] }],
    notes: [['The thin pool is 82% full', 'If it fills up, Projects and Virtual machines stop accepting writes.', 'wpool']] },

  stratis: { title: 'Stratis on two disks', groups: [
    { id: 'tank', title: 'tank', tech: 'Stratis', cols: 6, layers: ['Stratis filesystem', 'Stratis pool', 'Disk'], items: [
      ...[['sph', 'Photos', 'photos', 1, ['2026-12-01']], ['swk', 'Work', 'work', 4, ['2026-12-23', '2026-12-22']]].map(([id, place, fs, col, snaps]) => (
        { id, place, name: place, layer: 'Stratis filesystem', at: [col, 3], sub: snaps.length + (snaps.length > 1 ? ' snapshots' : ' snapshot'), shares: 'Grows by itself. Shares 1.9 TiB of free space with the pool', dev: '/mnt/' + fs, on: ['spool'], facts: { Filesystem: 'xfs, managed by Stratis', Encrypted: 'Yes' }, snaps, only: ['Set a size limit…', 'Rename…'],
          space: [{ label: 'New disk: /dev/sdd', detail: '2 TiB, empty. Everything on it will be erased.', fixed: '2 TiB', steps: () => [['Add the disk to the pool', 'stratis pool add-data tank /dev/sdd']] }],
          snap: name => [['Take the snapshot', `stratis filesystem snapshot tank ${fs} ${fs}-${name}`]] })),
      { id: 'spool', pool: true, name: 'tank', layer: 'Stratis pool', at: [1, 6], used: .52, size: 4096, sub: 'encrypted', dev: 'tank', on: ['sd1', 'sd2'], facts: { Used: '2.1 of 4 TiB', Encryption: 'Built into the pool, unlocked', Disks: '2' }, only: ['Create filesystem…', 'Add cache disk…', 'Change passphrase…'] },
      ...[1, 2].map(n => ({ id: 'sd' + n, disk: true, name: 'Disk ' + n, layer: 'Disk', at: [n * 3 - 2, 3], sub: '2 TiB, SATA', dev: '/dev/sd' + 'ab'[n - 1], on: [], facts: { Size: '2 TiB', Connection: 'SATA' }, only: ['Disk health…'] }))] }],
    notes: [] }
};
if (typeof module !== 'undefined') module.exports = { SETUPS };
