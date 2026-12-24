# Arguments: the limit in seconds, and then for each command its number of words and its words.
# Prints one line for each command: exit code, output and error text, both in base64.
limitSeconds=$1
shift
folder=$(mktemp -d) || exit 1
trap 'rm -rf "$folder"' EXIT
while [ "$#" -gt 0 ]; do
  wordCount=$1
  shift
  (
    rotated=0
    while [ "$rotated" -lt "$wordCount" ]; do
      set -- "$@" "$1"
      shift
      rotated=$((rotated + 1))
    done
    shift $(($# - wordCount))
    exec env LC_ALL=C timeout --kill-after=5 "$limitSeconds" "$@"
  ) >"$folder/output" 2>"$folder/error" </dev/null
  printf '%s %s %s\n' "$?" "$(base64 -w0 <"$folder/output")" "$(base64 -w0 <"$folder/error")"
  shift "$wordCount"
done
