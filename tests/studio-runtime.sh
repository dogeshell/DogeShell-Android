#!/usr/bin/env bash
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/project/decoded" "$tmp/bin" "$tmp/helper"
touch "$tmp/project/decoded/apktool.yml"
cp "$root/app/src/main/assets/apk-studio.sh" "$tmp/helper/"
export PATH="$tmp/bin:$PATH" TRACE="$tmp/events" FIXED="$tmp/fixed"
cat >"$tmp/bin/aapt2" <<'PROBE'
#!/bin/sh
if [ -f "$FIXED" ]; then echo 'Android Asset Packaging Tool'; exit 0; fi
echo 'CANNOT LINK EXECUTABLE aapt2: cannot locate symbol __hash_memory' >&2; exit 1
PROBE
cat >"$tmp/bin/zipalign" <<'PROBE'
#!/bin/sh
if [ ! -f "$FIXED" ]; then echo 'CANNOT LINK EXECUTABLE zipalign: cannot locate symbol __hash_memory' >&2; exit 1; fi
if [ "$#" = 0 ]; then echo 'Usage: zipalign -P <pagesize_kb>'; exit 2; fi
echo aligned >> "$TRACE"; exit 73
PROBE
cat >"$tmp/bin/apktool" <<'PROBE'
#!/bin/sh
echo rebuilding >> "$TRACE"; exit 0
PROBE
cat >"$tmp/helper/packages.sh" <<'PROBE'
set -eu
[[ "$*" == 'install --no-remove libc++ aapt aapt2' ]]
echo repair >>"$TRACE"
[[ ${STILL_BROKEN:-0} == 1 ]] || touch "$FIXED"
PROBE
chmod +x "$tmp/bin/"*
for mode in build sign; do
    rm -f "$FIXED"
    : > "$TRACE"
    if bash "$tmp/helper/apk-studio.sh" "$mode" "$tmp/project" "$tmp/keys"; then exit 1; else code=$?; fi
    [[ $code == 73 && $(head -1 "$TRACE") == repair && $(tail -1 "$TRACE") == aligned ]]
    [[ ! -d "$tmp/keys" ]]
done
rm -f "$FIXED"; : > "$TRACE"
if STILL_BROKEN=1 bash "$tmp/helper/apk-studio.sh" build "$tmp/project" "$tmp/keys"; then exit 1; fi
[[ $(cat "$TRACE") == repair && ! -d "$tmp/keys" ]]
echo 'PASS both linker-error repairs; persistent mismatch and alignment failure stop before signing.'
