#!/usr/bin/env bash
set -euo pipefail

usage() {
    printf 'Usage: %s [adb-serial]\n' "${0##*/}"
}

if (( $# > 1 )); then
    usage >&2
    exit 2
fi

case ${1-} in
    -h|--help) usage; exit 0 ;;
    -*) usage >&2; exit 2 ;;
esac

serial=${1-SMINI00000000000046}
if [[ -z $serial ]]; then
    usage >&2
    exit 2
fi

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
adb_device=(adb -s "$serial")
package=xy.hrvapp.debug
apk=.build/outputs/apk/debug/hrvapp-debug.apk

if [[ $("${adb_device[@]}" get-state) != device ]]; then
    printf 'ADB device %s is not ready.\n' "$serial" >&2
    exit 1
fi

if ! "${adb_device[@]}" shell pm path "$package" >/dev/null; then
    printf '%s is not installed on %s.\n' "$package" "$serial" >&2
    exit 1
fi

./scripts/build.sh debug
"${adb_device[@]}" install -r "$apk"
