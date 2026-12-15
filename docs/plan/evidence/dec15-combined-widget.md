# December 15 Combined widget refresh

## M4 status

[PR #159](https://github.com/centerionware/Clockrove/pull/159) addresses a
recurring symptom from [issue #144](https://github.com/centerionware/Clockrove/issues/144).
After a Timer widget starts or stops work, Timer widgets agree with one another
but expanded Combined can keep or return to the previous state.

The owner recalls the widget updating correctly before the transparent
background. The [December 8 change](https://github.com/centerionware/Clockrove/commit/6716f09230ec6c32902a9c2b0cb8770c926f4f75)
also replaced the nested timer with a timer bound directly to the root layout.
Issue #144 was opened on December 10. The [December 13 change](https://github.com/centerionware/Clockrove/commit/cbec6c929dc9b74f0558ce5b31e6b8f24fdceb5c)
kept the adapter identity stable across timer changes. This came after the
initial report. No launcher trace identifies a first failing revision.

PR #159 moves the timer into the first row of the task list so a collection
reload fetches the current timer too. A host that misses the reload can still
display a cached row. The timer can scroll out of view with the tasks.
Compact Combined still uses the standalone timer.

## Validation evidence

[Validate 49435525918](https://github.com/centerionware/Clockrove/actions/runs/49435525918)
on `0bbaf59e` passed the localization audit and parity, Dart checks, Android
build and native unit tests. Both API 24 and 35 reported two failures in the
31 case instrumentation suite.

- Both screenshots showed the correct running job and the different configured
  task filter. The host check searched for the timer from the widget root.
  The new row must be accessed through the attached list child.
- The final task is at position 30 after adding row zero. The host check still
  expected position 29. The task identifier still ends in 29.

[Correction c409d68d](https://github.com/centerionware/Clockrove/commit/c409d68d19dc4655aa8e974b28fca4524f0dbd59)
updates the host lookups, verifies the replacement task title and routes
collection taps through one template with explicit actions. Stop checks the
displayed session. Start checks the current widget binding. The original
failed run stopped before exercising those taps.
[Validate 49451155367](https://github.com/centerionware/Clockrove/actions/runs/49451155367)
started on this revision. Its outcome was pending at handoff. No local builds
or tests ran.

## Remaining evidence

The host assertions can succeed at the first matching frame. On the affected
launcher, configure Timer for job A and expanded Combined for job B. Use only
Timer for both clock actions. Keep Combined visible through the scheduled
refreshes at 750 ms, 3 s and 10 s after each action. Verify A and advancing
elapsed time while running, then B and no elapsed time after stopping. The
task filter should remain B. Repeat with an empty and a populated list.

The API 35 failure capture showed 00:10 at the end of a roughly 30 second wait.
API 24 showed 00:30. One frame cannot establish whether the clock kept ticking.
Launcher acceptance, including sustained state after the final refresh, is open.
