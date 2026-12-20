#!/usr/bin/env bash
set -euo pipefail

usage() {
    printf 'Usage: %s [debug|release]\n' "${0##*/}"
}

if (( $# > 1 )); then
    usage >&2
    exit 2
fi

case ${1-debug} in
    debug) task=assembleDebug ;;
    release) task=assembleRelease ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 2 ;;
esac

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
exec ./gradlew --console=plain "$task"
