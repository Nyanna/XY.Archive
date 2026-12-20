#!/usr/bin/env bash
set -euo pipefail

if [[ ${1:-} == --help || ${1:-} == -h ]]; then
    printf 'Usage: %s [testDebugUnitTest options]\n' "${0##*/}"
    printf 'Environment: MAX_LINES (default 15), DUMP_DIR (default TMPDIR or /tmp)\n'
    exit 0
fi

max_lines=${MAX_LINES:-15}
if [[ ! $max_lines =~ ^[0-9]+$ ]]; then
    printf 'MAX_LINES must be a non-negative integer.\n' >&2
    exit 2
fi

dump_dir=$(cd -- "${DUMP_DIR:-${TMPDIR:-/tmp}}" && pwd) || exit 2
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
log=$(mktemp "$dump_dir/hrvapp-tests-XXXXXX.log") || exit 2

run_stage() {
    local label=$1 task=$2 status
    shift 2
    printf '\n=== %s ===\n' "$label" >> "$log"
    if ./gradlew --console=plain "$task" "$@" >> "$log" 2>&1; then
        return 0
    else
        status=$?
    fi

    {
        printf 'FAIL: %s (exit %d)' "$label" "$status"
        if [[ $task == lintDebug ]]; then
            printf '; JVM unit tests not run'
        fi
        printf '\n'
        tail -n "$max_lines" -- "$log"
        printf 'Full details: %s\n' "$log"
    } >&2
    exit "$status"
}

run_stage 'Android lint' lintDebug
run_stage 'JVM unit tests' testDebugUnitTest "$@"

shopt -s nullglob
reports=(.build/test-results/testDebugUnitTest/TEST-*.xml)
if grep -Fxq '> Task :testDebugUnitTest NO-SOURCE' "$log"; then
    test_summary='no JVM unit tests found'
elif (( ${#reports[@]} == 0 )); then
    test_summary='no JVM unit test results'
else
    test_summary=$(awk '
        /^<testsuite[[:space:]]/ {
            for (i = 1; i <= NF; i++) {
                if ($i ~ /^(tests|skipped|failures|errors)="/) {
                    split($i, parts, /[="]/)
                    count[parts[1]] += parts[3]
                }
            }
        }
        END {
            passed = count["tests"] - count["skipped"] - count["failures"] - count["errors"]
            printf "%d JVM unit tests passed", passed
            if (count["skipped"]) printf ", %d skipped", count["skipped"]
        }
    ' "${reports[@]}")
fi

lint_summary='Android lint passed'
lint_report=.build/reports/lint-results-debug.txt
if [[ -f $lint_report ]]; then
    warnings=$(awk '/^[0-9]+ errors?, [0-9]+ warnings?$/ { print $3 }' "$lint_report")
    if [[ -n $warnings && $warnings != 0 ]]; then
        lint_summary+=" ($warnings warnings; $lint_report)"
    fi
fi

rm -f -- "$log"
printf 'OK: %s; %s\n' "$lint_summary" "$test_summary"
