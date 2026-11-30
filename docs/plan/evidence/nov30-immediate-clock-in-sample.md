# Immediate clock-in location sample — November 30

## Problem

The owner reported that clocking in did not record a location sample right
away. The foreground service already requested one fresh fix when a new session
appeared, but that request was a single attempt: a timeout, a missing provider
result, or a fix measured just before the session start was dropped, and the
first stored point then waited for the ten-minute periodic request.

## Change

- `WorkLocationService` keeps the immediate `getCurrentLocation` request on a new
  session, but now retries a missing or rejected boundary fix up to four times
  with a ten-second backoff, and stops as soon as the repository stores a point,
  reports the duplicate/throttled sample, or recording is disabled.
- Each attempt rechecks the live session and its effective recording preference.
  The sample still enters through `TimerRepository.recordLocation`, so the
  session-bound rule, five-minute ordinary floor, immutable point identity, and
  revision writes are unchanged. A retry after an `OUTSIDE_SESSION` rejection
  asks for a later fresh fix instead of storing a pre-session time.
- The periodic ten-minute request remains the only sampler once the bounded
  attempts are exhausted.
- `StartupSampleRetryTest` covers the attempt bound and every terminal/retryable
  sample outcome.

## Validation

No local build, test, formatter, or analysis ran on this VM. The exact-head
GitHub Actions run for the pull request is the required source validation, and
the kernel of the owner report — a real device producing a first sample
immediately after clock-in — remains unverified until owner-device acceptance.
