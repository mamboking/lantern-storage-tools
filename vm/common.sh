# Names that all scripts of this folder share. The Flatpak of the Virtual Machine Manager can
# only read its own folder, so all large files are there and not in the project.
managerApp=org.virt_manager.virt-manager
machineFolder="$HOME/.var/app/$managerApp/data/lantern-test"
sshPort=2222
sshTarget=lantern@127.0.0.1
sshOptions=(-i "$machineFolder/ssh-key" -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null
  -o LogLevel=ERROR -o ConnectTimeout=5 -o BatchMode=yes)

runInMachine() {
  ssh -p "$sshPort" "${sshOptions[@]}" "$sshTarget" "$@"
}

runFromManager() {
  local tool=$1
  shift
  flatpak run --command="$tool" "$managerApp" "$@"
}

machineRuns() {
  [ -f "$machineFolder/machine.pid" ] && kill -0 "$(cat "$machineFolder/machine.pid")" 2>/dev/null
}
