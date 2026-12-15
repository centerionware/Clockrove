#!/usr/bin/env bash
# Sourced by ci-android-pdf.sh after boot and service readiness checks.
clockrove_run_suite() {
  local api="$1" suite="$2" app_apk="$3" test_apk="$4"
  local results="$GITHUB_WORKSPACE/build/device-test-results/api-$api"
  local package='io.github.centerionware.clockrove'
  local label pattern flutter_test failed=0
  local -a journeys
  mkdir -p "$results"
  case "$suite" in
    backup-picker|backup-memory-benchmark)
      bash "$GITHUB_WORKSPACE/scripts/ci-android-$suite.sh" "$api" "$app_apk" "$test_apk"
      ;;
    financial|copies-media)
      clockrove_install_apk "$api" app "$app_apk"
      clockrove_install_apk "$api" instrumentation "$test_apk"
      if [[ "$suite" == financial ]]; then
        journeys=(billing payments quotes)
      else
        journeys=(copies task-media)
      fi
      # Each script clears the synthetic app database and checks its own XML.
      for label in "${journeys[@]}"; do
        bash "$GITHUB_WORKSPACE/scripts/ci-android-$label.sh" "$api" || failed=1
      done
      return "$failed"
      ;;
    backup-crypto-benchmark)
      clockrove_run_flutter_integration_test "$api" "$suite" \
        'BACKUP_CRYPTO_BENCHMARK encrypt_ms=[0-9]+ decrypt_ms=[0-9]+ envelope_bytes=[0-9]+' \
        --startup-recovery clockrove_restart_crypto_device -- \
        flutter test --no-pub integration_test/backup_crypto_benchmark_test.dart \
        -d emulator-5554 --reporter expanded > "$results/$suite.txt" 2>&1 || {
          cat "$results/$suite.txt"
          return 1
        }
      cat "$results/$suite.txt"
      grep -Eq 'BACKUP_STREAMING_ENVELOPE_BENCHMARK encrypt_ms=[0-9]+ decrypt_ms=[0-9]+ archive_bytes=67108864 envelope_bytes=67134609 baseline_rss_kib=[0-9]+ peak_rss_kib=[0-9]+ peak_delta_rss_kib=[0-9]+' \
        "$results/$suite.txt"
      ;;
    help-credits|combined-billing|task-photo-zoom)
      journeys=("$suite")
      if [[ "$suite" == help-credits ]]; then
        journeys=(help-navigation job-credits)
      fi
      for label in "${journeys[@]}"; do
        # Do not install the shared APKs: Flutter builds its own entry point and
        # debug signer for each integration-test invocation.
        timeout 30 adb -s emulator-5554 uninstall "$package" >/dev/null 2>&1 || true
        case "$label" in
          help-navigation)
            pattern='CLOCKROVE_HELP_NAVIGATION version_and_search=true'
            flutter_test=integration_test/help_navigation_test.dart ;;
          combined-billing)
            pattern='CLOCKROVE_COMBINED_BILLING settings=true job=true invoice=true'
            flutter_test=integration_test/combined_billing_test.dart ;;
          job-credits)
            pattern='CLOCKROVE_JOB_CREDITS credit=true invoice=true remainder=true'
            flutter_test=integration_test/job_credits_test.dart ;;
          task-photo-zoom)
            pattern='CLOCKROVE_TASK_PHOTO_ZOOM page_held=true swipe_cancelled=true scale_zoomed=true'
            flutter_test=integration_test/task_photo_zoom_test.dart ;;
        esac
        clockrove_run_flutter_integration_test "$api" "$label" "$pattern" -- \
          flutter test --no-pub "$flutter_test" -d emulator-5554 --reporter expanded \
          2>&1 | tee "$results/$label.txt" || failed=1
      done
      return "$failed"
      ;;
    *) echo "Unknown suite: $suite" >&2; return 2 ;;
  esac
}
