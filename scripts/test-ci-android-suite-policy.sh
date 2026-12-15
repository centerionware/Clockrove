#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
device_script="$script_dir/ci-android-suite.sh"
python3 - "$script_dir/../.github/workflows/validate.yml" <<'PY_WORKFLOW'
import pathlib
import re
import sys

lines = pathlib.Path(sys.argv[1]).read_text().splitlines()
jobs = {}
in_jobs = False
jobs_indent = -1
current = None
for raw in lines:
    stripped = raw.strip()
    if not stripped or stripped.startswith('#'):
        continue
    indent = len(raw) - len(raw.lstrip(' '))
    if not in_jobs:
        if stripped == 'jobs:':
            in_jobs = True
            jobs_indent = indent
        continue
    if indent <= jobs_indent:
        break
    match = re.match(r'^([A-Za-z0-9_-]+):\s*$', stripped)
    if match and indent == jobs_indent + 2:
        current = match.group(1)
        jobs[current] = []
        continue
    if current is not None:
        jobs[current].append(raw)


def find_scalar(job, key):
    for raw in jobs.get(job, []):
        match = re.match(r'^\s*' + re.escape(key) + r':\s*(.+?)\s*$', raw)
        if match:
            return match.group(1).strip('"\'')
    return None


def matrix_lines(job):
    block = jobs.get(job, [])
    for index, raw in enumerate(block):
        if re.match(r'^\s*matrix:\s*$', raw):
            base_indent = len(raw) - len(raw.lstrip(' '))
            entries = []
            for nested in block[index + 1:]:
                if not nested.strip() or nested.lstrip().startswith('#'):
                    continue
                indent = len(nested) - len(nested.lstrip(' '))
                if indent <= base_indent:
                    break
                entries.append((nested, indent))
            return entries
    return []


def matrix_inline_list(job, key):
    for raw, _ in matrix_lines(job):
        match = re.match(r'^\s*' + re.escape(key) + r':\s*\[([^\]]*)\]\s*$', raw)
        if match:
            return [part.strip().strip('"\'') for part in match.group(1).split(',') if part.strip()]
    return []


def matrix_sequence(job, key):
    entries = matrix_lines(job)
    for index, (raw, _) in enumerate(entries):
        match = re.match(r'^\s*' + re.escape(key) + r':\s*$', raw)
        if not match:
            continue
        key_indent = len(raw) - len(raw.lstrip(' '))
        values = []
        for nested, indent in entries[index + 1:]:
            if indent <= key_indent:
                break
            item = re.match(r'^\s*-\s+(.+?)\s*$', nested)
            if item:
                values.append(item.group(1).strip('"\''))
        return values
    return []


expected = {
    'flutter-device-journeys': (
        ['backup-crypto-benchmark', 'help-credits', 'combined-billing', 'task-photo-zoom'],
        '8',
    ),
    'android-device-journeys': (
        ['core', 'backup-picker', 'backup-memory-benchmark', 'financial', 'copies-media'],
        '10',
    ),
}
workers = 0
for job, (suites, parallel) in expected.items():
    assert matrix_inline_list(job, 'api') == ['24', '35'], (job, matrix_inline_list(job, 'api'))
    assert matrix_sequence(job, 'suite') == suites, (job, matrix_sequence(job, 'suite'))
    assert find_scalar(job, 'max-parallel') == parallel, (job, find_scalar(job, 'max-parallel'))
    workers += 2 * len(suites)
assert workers == 18, workers
assert find_scalar('android-device-journeys', 'needs') == 'android-build'
assert 'backup-crypto-benchmark' in expected['flutter-device-journeys'][0]
assert 'backup-memory-benchmark' in expected['android-device-journeys'][0]
PY_WORKFLOW
(
  set -euo pipefail
  policy_root="$(mktemp -d)"
  trap 'rm -rf "$policy_root"' EXIT
  workspace="$policy_root/workspace"
  mkdir -p "$workspace/scripts" "$policy_root/bin"
  printf '#!/usr/bin/env bash\nexit 0\n' > "$policy_root/bin/adb"
  chmod +x "$policy_root/bin/adb"
  call_log="$policy_root/calls.log"
  export PATH="$policy_root/bin:$PATH"
  export GITHUB_WORKSPACE="$workspace" CALL_LOG="$call_log"
  for label in backup-picker backup-memory-benchmark billing payments quotes copies task-media; do
    printf '#!/usr/bin/env bash\nprintf "%%s %%s\\n" "%s" "$*" >> "$CALL_LOG"\n' \
      "$label" > "$workspace/scripts/ci-android-$label.sh"
  done
  chmod +x "$workspace"/scripts/ci-android-*.sh
  clockrove_install_apk() {
    printf 'install %s %s %s\n' "$1" "$2" "$3" >> "$CALL_LOG"
  }
  clockrove_run_flutter_integration_test() {
    local api="$1" label="$2"
    shift 2
    printf 'flutter %s %s %s\n' "$api" "$label" "$*" >> "$CALL_LOG"
    if [[ "${FLUTTER_SUITE_FAIL:-}" == "$label" ]]; then
      return 1
    fi
    if [[ "$label" == backup-crypto-benchmark ]]; then
      printf 'BACKUP_CRYPTO_BENCHMARK encrypt_ms=1 decrypt_ms=2 envelope_bytes=3\n'
      if [[ "${FLUTTER_CRYPTO_NO_STREAMING:-}" != true ]]; then
        printf 'BACKUP_STREAMING_ENVELOPE_BENCHMARK encrypt_ms=1 decrypt_ms=2 archive_bytes=67108864 envelope_bytes=67134609 baseline_rss_kib=1 peak_rss_kib=2 peak_delta_rss_kib=1\n'
      fi
    fi
    return 0
  }
  source "$device_script"

  : > "$CALL_LOG"
  clockrove_run_suite 24 backup-picker app.apk test.apk
  [[ "$(cat "$CALL_LOG")" == 'backup-picker 24 app.apk test.apk' ]]

  : > "$CALL_LOG"
  clockrove_run_suite 24 backup-memory-benchmark app.apk test.apk
  [[ "$(cat "$CALL_LOG")" == 'backup-memory-benchmark 24 app.apk test.apk' ]]

  : > "$CALL_LOG"
  clockrove_run_suite 35 financial app.apk test.apk
  [[ "$(cat "$CALL_LOG")" == $'install 35 app app.apk\ninstall 35 instrumentation test.apk\nbilling 35\npayments 35\nquotes 35' ]]

  : > "$CALL_LOG"
  clockrove_run_suite 35 copies-media app.apk test.apk
  [[ "$(cat "$CALL_LOG")" == $'install 35 app app.apk\ninstall 35 instrumentation test.apk\ncopies 35\ntask-media 35' ]]

  : > "$CALL_LOG"
  clockrove_run_suite 24 backup-crypto-benchmark '' ''
  grep -Fq -- 'flutter 24 backup-crypto-benchmark ' "$CALL_LOG"
  grep -Fq -- '--startup-recovery clockrove_restart_crypto_device' "$CALL_LOG"
  grep -Fq -- 'backup_crypto_benchmark_test.dart' "$CALL_LOG"
  ! grep -Fq 'install ' "$CALL_LOG"
  grep -Fq -- 'BACKUP_STREAMING_ENVELOPE_BENCHMARK ' \
    "$workspace/build/device-test-results/api-24/backup-crypto-benchmark.txt"

  : > "$CALL_LOG"
  if FLUTTER_CRYPTO_NO_STREAMING=true clockrove_run_suite 24 backup-crypto-benchmark '' ''; then
    echo 'A crypto benchmark without its streaming marker must fail.' >&2
    exit 1
  fi

  : > "$CALL_LOG"
  clockrove_run_suite 24 help-credits '' ''
  [[ "$(grep -Fc '^flutter 24 ' "$CALL_LOG")" == 2 ]]
  grep -Fq -- 'flutter 24 help-navigation ' "$CALL_LOG"
  grep -Fq -- 'flutter 24 job-credits ' "$CALL_LOG"
  ! grep -Fq 'install ' "$CALL_LOG"

  : > "$CALL_LOG"
  if FLUTTER_SUITE_FAIL=help-navigation clockrove_run_suite 24 help-credits '' ''; then
    echo 'A failed Flutter suite shard must fail the grouped suite.' >&2
    exit 1
  fi
  [[ "$(grep -Fc '^flutter 24 ' "$CALL_LOG")" == 2 ]]
  test -f "$workspace/build/device-test-results/api-24/help-navigation.txt"
  test -f "$workspace/build/device-test-results/api-24/job-credits.txt"

  for label in combined-billing task-photo-zoom; do
    : > "$CALL_LOG"
    clockrove_run_suite 24 "$label" '' ''
    grep -Fq -- "flutter 24 $label " "$CALL_LOG"
    ! grep -Fq 'install ' "$CALL_LOG"
  done

  : > "$CALL_LOG"
  if clockrove_run_suite 24 unknown-suite app.apk test.apk >/dev/null 2>&1; then
    echo 'An unknown device suite must fail.' >&2
    exit 1
  else
    policy_status=$?
  fi
  [[ "$policy_status" == 2 ]]
  echo 'Verified Android suite dispatch, marker checks, failure propagation, and the 8+10 workflow matrices.'
)
