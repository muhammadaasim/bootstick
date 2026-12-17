#!/bin/sh
# Exercise actual engine functions against temporary files. Never touch configfs.
set -eu
S=$(dirname "$0")/app/src/main/assets/bootstick.sh
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
sed -n '/^die()/,/^cmd=/{ /^cmd=/!p; }' "$S" > "$T/functions"
. "$T/functions"
L=$T/lun
mkdir "$L"
echo 0 > "$L/cdrom"
echo 0 > "$L/ro"
echo > "$L/file"
for mode in ro disk cdrom; do
  setlun "$L" demo.img "$mode" || exit 1
  [ "$(lunmode "$L")" = "$mode" ]
done
echo > "$L/file"
rm "$L/ro"
if setlun "$L" demo.iso ro; then exit 1; fi
[ -z "$(cat "$L/file")" ]
mkdir "$L/ro"
if setlun "$L" demo.iso ro 2>/dev/null; then exit 1; fi
[ -z "$(cat "$L/file")" ]
if (validate_images a.img ro b.ISO disk) >/dev/null; then exit 1; fi
if (validate_images a.img.part ro) >/dev/null; then exit 1; fi
validate_images a.img disk b.iso cdrom
discover() { BACKEND=configfs; }
unlink_all() { return 0; }
clear_luns() { return 1; }
bind() { return 0; }
info() { echo linked=1; }
if (detach) >/dev/null; then exit 1; fi
echo ok
