# Invoked by the DogeShell UI or interactive pkg wrapper with Bash.
set -eu
action=${1:-update}
shift || true
case "$action" in update|install) ;; *) exit 2 ;; esac
base=$PREFIX/etc/apt/sources.list
mkdir -p "$PREFIX/tmp"
exec 9>"$PREFIX/tmp/dogeshell-package.lock"
flock -n 9 || { echo 'Another DogeShell package task is running. Wait for its terminal to finish.'; exit 1; }
tmp=$(mktemp -d "$PREFIX/tmp/dogeshell-apt.XXXXXX")
trap 'rm -rf -- "$tmp"' EXIT
common=(-o APT::Update::Error-Mode=any -o Acquire::Retries=1 -o Acquire::https::Timeout=15 -o Acquire::http::Timeout=15)
source_args=()
# Every mirror must supply metadata and indexes accepted by APT's existing trust policy.
refresh() { apt-get "${common[@]}" "${source_args[@]}" update; }
if ! refresh; then
    active=$(sed -E '/^[[:space:]]*(#|$)/d' "$base")
    if [[ ! $active =~ ^[[:space:]]*deb[[:space:]]+https://[^[:space:]]+[[:space:]]+stable[[:space:]]+main[[:space:]]*$ ]]; then
        echo 'Custom APT source layout. Use termux-change-repo to repair your selected mirror.'
        exit 100
    fi
    passed=false
    for server in https://packages.termux.dev/apt/termux-main https://packages-cf.termux.dev/apt/termux-main; do
        echo "Trying verified package index from $server"
        printf 'deb %s stable main\n' "$server" > "$tmp/main.list"
        source_args=(-o "Dir::Etc::sourcelist=$tmp/main.list")
        if refresh; then passed=true; break; fi
    done
    if [[ $passed != true ]]; then
        echo 'No mirror returned a complete verified index. Check connectivity or select another Main mirror with termux-change-repo.'
        exit 100
    fi
fi
if [[ $action == install ]]; then
    (( $# )) || { echo 'Specify a package name.'; exit 2; }
    apt-get "${common[@]}" "${source_args[@]}" install "$@"
fi
