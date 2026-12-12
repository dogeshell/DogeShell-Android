# Invoked by Bash with positional arguments. The original APK is read-only.
set -eu
umask 077
mode=$1
project=$2
keys=$3
variant=${4:-resources}
input=$project/input.apk
work=$(mktemp -d "$project/.job-XXXXXX")
trap 'rm -rf -- "$work"' EXIT
if [[ $mode == decode ]]; then
    [[ ! -e "$project/decoded" ]] || { echo "A decoded project already exists."; exit 1; }
    options=()
    [[ $variant == full ]] || options+=(-s)
    apktool d -j 2 "${options[@]}" -o "$work/decoded" "$input"
    # Rename on the same filesystem. A concurrent decode cannot replace a populated directory.
    mv -T -- "$work/decoded" "$project/decoded"
    echo "Open decoded/ in Files to edit the project."
    exit 0
fi
if [[ $mode != build && $mode != sign ]]; then echo "Unknown APK Studio action."; exit 2; fi
if [[ $mode == build && ! -f "$project/decoded/apktool.yml" ]]; then echo "Decode the APK first."; exit 1; fi

# Probe the binaries themselves; executable permission alone cannot detect a stale NDK runtime.
probe_native() {
    if [[ $mode == build ]]; then aapt2 version > "$work/native.log" 2>&1 || return 1; fi
    zipalign > "$work/native.log" 2>&1 || true
    grep -Fq 'Usage: zipalign' "$work/native.log" && grep -Fq -- '-P ' "$work/native.log"
}
if ! probe_native; then
    cat "$work/native.log" >&2
    if grep -Eq 'CANNOT LINK EXECUTABLE|cannot locate symbol' "$work/native.log"; then
        echo "Repairing the APK tools and C++ runtime from verified package indexes."
        "$BASH" "$(dirname -- "${BASH_SOURCE[0]}")/packages.sh" install --no-remove 'libc++' aapt aapt2
    fi
    if ! probe_native; then
        cat "$work/native.log" >&2
        echo "Open APK Studio → Install or repair tools, then repeat this action." >&2
        exit 1
    fi
fi

if [[ $mode == build ]]; then
    # The build cache is shared by all jobs for this project.
    exec 8>"$project/.build.lock"
    flock -n 8 || { echo "Another build of this project is running."; exit 1; }
    apktool b -f -j 2 --aapt "$(command -v aapt2)" -o "$work/unsigned.apk" "$project/decoded"
    input=$work/unsigned.apk
    kind=rebuilt
else
    kind=signed-original
fi
zipalign -P 16 -f 4 "$input" "$work/aligned.apk"
zipalign -c -P 16 4 "$work/aligned.apk"
mkdir -p "$keys" "$project/outputs"
keydir=$keys/current
if [[ $variant == fresh || ! -f "$keydir/test.p12" ]]; then
    tmpkey=$(mktemp -d "$keys/key-XXXXXX")
    export DOGE_APK_PASS=$(od -An -N32 -tx1 /dev/urandom | tr -d ' \n')
    printf '%s' "$DOGE_APK_PASS" > "$tmpkey/password"
    keytool -genkeypair -keystore "$tmpkey/test.p12" -storetype PKCS12 -storepass:env DOGE_APK_PASS -alias tester -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=DogeShell Local Tester"
    if [[ $variant == fresh ]]; then
        keydir=$tmpkey
    elif mv -T -- "$tmpkey" "$keys/current" 2>/dev/null; then
        keydir=$keys/current
    elif [[ -f "$keys/current/test.p12" ]]; then
        rm -rf -- "$tmpkey"
    else
        echo "Could not initialize the test key."; exit 1
    fi
fi
export DOGE_APK_PASS=$(cat "$keydir/password")
apksigner sign --ks "$keydir/test.p12" --ks-key-alias tester --ks-pass env:DOGE_APK_PASS --v4-signing-enabled false --out "$work/signed.apk" "$work/aligned.apk"
apksigner verify --verbose --print-certs "$work/signed.apk"
out="$project/outputs/$kind-$(date +%Y%m%d-%H%M%S)-${work##*-}.apk"
mv -- "$work/signed.apk" "$out"
printf '\nVerified APK: %s\n' "$out"
