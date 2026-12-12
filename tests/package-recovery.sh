set -eu
root=$(mktemp -d)
trap 'rm -rf -- "$root"' EXIT
export PREFIX=$root/prefix
mkdir -p "$PREFIX/etc/apt" "$PREFIX/bin"
printf 'deb https://test.invalid/main stable main\n' > "$PREFIX/etc/apt/sources.list"
export PATH="$PREFIX/bin:$PATH" TRACE="$root/trace"
cat >"$PREFIX/bin/apt-get" <<'STUB'
#!/bin/bash
echo "$*" >> "$TRACE"
case " $* " in
  *" install "*) exit 0 ;;
esac
[[ ${FAIL_ALL:-0} == 0 && "$*" == *Dir::Etc::sourcelist=* && "$*" == *APT::Update::Error-Mode=any* ]]
STUB
chmod +x "$PREFIX/bin/apt-get"
cp "$PREFIX/etc/apt/sources.list" "$root/before"
bash app/src/main/assets/packages.sh install aapt apktool
grep -q 'install aapt apktool' "$TRACE"
cmp "$root/before" "$PREFIX/etc/apt/sources.list"
: > "$TRACE"
if FAIL_ALL=1 bash app/src/main/assets/packages.sh install apktool; then exit 1; fi
if grep -q ' install ' "$TRACE"; then exit 1; fi
echo 'Verified index fallback, unchanged user configuration and failed-index install prevention passed.'
