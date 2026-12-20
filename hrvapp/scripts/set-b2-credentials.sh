#!/usr/bin/env bash
set -euo pipefail

usage() {
    printf 'Usage: %s [credentials-file | --remove]\n' "${0##*/}"
}

if (( $# > 1 )); then
    usage >&2
    exit 2
fi

case ${1-} in
    -h|--help) usage; exit 0 ;;
    --remove) exec adb shell -T run-as xy.hrvapp.debug rm -f no_backup/b2-credentials.env ;;
esac

exec adb shell -T "run-as xy.hrvapp.debug sh -c '
    set -eu
    umask 077
    mkdir -p no_backup
    tmp=\$(mktemp no_backup/.b2-credentials.XXXXXX)
    trap \"rm -f -- \\\"\$tmp\\\"\" EXIT
    cat > \"\$tmp\"
    test -s \"\$tmp\"
    mv -f -- \"\$tmp\" no_backup/b2-credentials.env
'" < "${1:-.env}"
