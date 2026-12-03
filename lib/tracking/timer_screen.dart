import '../business/work_creation_screen.dart';

import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import 'timer_api.dart';
import 'timer_providers.dart';
import 'tracking_api.dart';
import '../automation/automation_screen.dart';
import '../business/job_screen.dart';
import 'tracking_controls.dart';
import 'elapsed_display.dart';

class TimerScreen extends ConsumerStatefulWidget {
  const TimerScreen({super.key, this.jobsOnly = false});

  final bool jobsOnly;

  @override
  ConsumerState<TimerScreen> createState() => _TimerScreenState();
}

class _TimerScreenState extends ConsumerState<TimerScreen>
    with WidgetsBindingObserver {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      ref.invalidate(trackingStatusProvider);
      ref.invalidate(trackingHealthProvider);
      ref.invalidate(timerVersionsProvider);
      ref.invalidate(timerSnapshotProvider);
    }
  }

  String? _selectedJob;

  Future<void> _newJob() async {
    final result = await openWorkCreation(
      context,
      openCreatedJob: widget.jobsOnly,
    );
    if (mounted && result?.kind == WorkKind.job) {
      setState(() => _selectedJob = result!.id);
    }
  }

  Future<void> _switch(TimerSnapshot state, JobSummary target) async {
    final running = state.running;
    if (running == null || running.jobId == target.id) return;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(AppMessage.switchJob.of(context)),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: const Icon(Icons.stop_outlined),
              title: Text(AppMessage.clockOut.of(context)),
              subtitle: Text(running.jobName),
            ),
            ListTile(
              leading: const Icon(Icons.play_arrow_outlined),
              title: Text(AppMessage.clockIn.of(context)),
              subtitle: Text(target.name),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: Text(AppMessage.cancel.of(context)),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: Text(AppMessage.switchJob.of(context)),
          ),
        ],
      ),
    );
    if (mounted && confirmed == true) {
      await ref
          .read(timerActionsProvider.notifier)
          .submit(state, TimerAction.switchJob, jobId: target.id);
    }
  }

  Widget _sessionCard(TimerSnapshot state, bool disabled) {
    final colors = Theme.of(context).colorScheme;
    final running = state.running;
    final selected =
        state.jobs.where((job) => job.id == _selectedJob).firstOrNull ??
        state.jobs.where((job) => job.id == running?.jobId).firstOrNull ??
        state.jobs.firstOrNull;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Align(
              alignment: Alignment.centerLeft,
              child: Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 8,
                ),
                decoration: BoxDecoration(
                  color: colors.primary.withValues(alpha: 0.08),
                  borderRadius: BorderRadius.circular(24),
                ),
                child: Text(
                  running == null
                      ? AppMessage.idle.of(context)
                      : AppMessage.running.of(context),
                  style: TextStyle(
                    color: colors.primary,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ),
            const SizedBox(height: 20),
            if (running == null) ...[
              if (selected == null)
                FilledButton.icon(
                  onPressed: disabled ? null : _newJob,
                  icon: const Icon(Icons.add),
                  label: Text(AppMessage.newJob.of(context)),
                )
              else ...[
                Text(
                  selected.name,
                  style: Theme.of(context).textTheme.headlineSmall,
                ),
                FilledButton.icon(
                  onPressed: disabled
                      ? null
                      : () => ref
                            .read(timerActionsProvider.notifier)
                            .submit(
                              state,
                              TimerAction.start,
                              jobId: selected.id,
                            ),
                  icon: const Icon(Icons.play_arrow),
                  label: Text(AppMessage.clockIn.of(context)),
                ),
              ],
            ] else ...[
              Text(
                running.jobName,
                style: Theme.of(context).textTheme.headlineSmall,
              ),
              const SizedBox(height: 20),
              Text(
                AppMessage.elapsed.of(context),
                style: Theme.of(context).textTheme.labelLarge,
              ),
              const SizedBox(height: 4),
              ElapsedDisplay(startUtc: running.startUtc),
              const SizedBox(height: 8),
              Text(
                AppMessage.started.format(context, {
                  'time': MaterialLocalizations.of(context).formatTimeOfDay(
                    TimeOfDay.fromDateTime(running.startUtc.toLocal()),
                  ),
                }),
                style: TextStyle(color: colors.onSurfaceVariant),
              ),
              const SizedBox(height: 24),
              FilledButton(
                onPressed: disabled
                    ? null
                    : () => ref
                          .read(timerActionsProvider.notifier)
                          .submit(state, TimerAction.stop),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    const Icon(Icons.stop_rounded, size: 20),
                    const SizedBox(width: 8),
                    Text(AppMessage.clockOut.of(context)),
                  ],
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final snapshot = ref.watch(timerSnapshotProvider);
    final actions = ref.watch(timerActionsProvider);
    final disabled = actions.working || actions.hasPending;
    final colors = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(
        title: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 36,
              height: 36,
              decoration: BoxDecoration(
                color: colors.primary,
                borderRadius: BorderRadius.circular(12),
              ),
              child: Icon(
                Icons.timelapse_rounded,
                color: colors.onPrimary,
                size: 24,
              ),
            ),
            const SizedBox(width: 12),
            Flexible(
              child: Text(
                (widget.jobsOnly ? AppMessage.jobs : AppMessage.appName).of(
                  context,
                ),
              ),
            ),
          ],
        ),
        actions: [
          IconButton(
            tooltip: AppMessage.refresh.of(context),
            onPressed: () {
              ref.invalidate(timerSnapshotProvider);
              ref.invalidate(trackingStatusProvider);
            },
            icon: const Icon(Icons.refresh_rounded),
          ),
          const SizedBox(width: 8),
        ],
      ),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 760),
            child: snapshot.when(
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (error, stack) => Center(
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: TextButton(
                    onPressed: () => ref.invalidate(timerSnapshotProvider),
                    child: Text(AppMessage.storageUnavailable.of(context)),
                  ),
                ),
              ),
              data: (state) => ListView(
                padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
                children: [
                  if (!widget.jobsOnly) ...[
                    Text(
                      AppMessage.workday.of(context),
                      style: Theme.of(context).textTheme.headlineSmall,
                    ),
                    const SizedBox(height: 4),
                    Text(
                      MaterialLocalizations.of(context)
                          .formatMediumDate(DateTime.now()),
                      style: TextStyle(color: colors.onSurfaceVariant),
                    ),
                    const SizedBox(height: 24),
                    _sessionCard(state, disabled),
                    if (state.running != null)
                      AutomationNotice(
                        jobId: state.running!.jobId,
                        jobName: state.running!.jobName,
                      ),
                  ],
                  if (actions.working)
                    const Padding(
                      padding: EdgeInsets.only(top: 12),
                      child: LinearProgressIndicator(),
                    ),
                  if (actions.hasPending && !actions.working)
                    Padding(
                      padding: const EdgeInsets.only(top: 12),
                      child: Card(
                        child: Padding(
                          padding: const EdgeInsets.all(16),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(AppMessage.uncertain.of(context)),
                              TextButton(
                                onPressed: () => ref
                                    .read(timerActionsProvider.notifier)
                                    .retry(),
                                child: Text(AppMessage.retry.of(context)),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  if (actions.conflict != null)
                    Padding(
                      padding: const EdgeInsets.only(top: 12),
                      child: Text(
                        actions.conflict == 'JOB_CREATE_FAILED'
                            ? AppMessage.jobCreateFailed.of(context)
                            : AppMessage.commandConflict.of(context),
                      ),
                    ),
                  const SizedBox(height: 28),
                  if (!widget.jobsOnly)
                    Text(
                      AppMessage.jobs.of(context),
                      style: Theme.of(context).textTheme.titleLarge,
                    ),
                  const SizedBox(height: 12),
                  if (widget.jobsOnly || state.jobs.isNotEmpty)
                    Card(
                      child: Column(
                        children: [
                          for (final job in state.jobs) ...[
                            ListTile(
                              contentPadding: const EdgeInsets.symmetric(
                                horizontal: 16,
                                vertical: 6,
                              ),
                              leading: Icon(
                                Icons.work_outline_rounded,
                                color: colors.primary,
                              ),
                              title: Text(job.name),
                              subtitle: JobSiteSubtitle(jobId: job.id),
                              selected:
                                  !widget.jobsOnly &&
                                  (job.id == _selectedJob ||
                                      (_selectedJob == null &&
                                          job.id ==
                                              (state.running?.jobId ??
                                                  state.jobs.first.id))),
                              onTap: disabled
                                  ? null
                                  : () {
                                      if (widget.jobsOnly) {
                                        Navigator.of(context).push(
                                          MaterialPageRoute<void>(
                                            builder: (_) => JobScreen(
                                              jobId: job.id,
                                              jobName: job.name,
                                            ),
                                          ),
                                        );
                                      } else if (state.running != null &&
                                          state.running!.jobId != job.id) {
                                        _switch(state, job);
                                      } else {
                                        setState(() => _selectedJob = job.id);
                                      }
                                    },
                              trailing:
                                  !widget.jobsOnly &&
                                      state.running != null &&
                                      state.running!.jobId != job.id
                                  ? TextButton(
                                      onPressed: disabled
                                          ? null
                                          : () => _switch(state, job),
                                      child: Text(
                                        AppMessage.switchJob.of(context),
                                      ),
                                    )
                                  : null,
                            ),
                            const Divider(indent: 16, endIndent: 16),
                          ],
                          ListTile(
                            contentPadding: const EdgeInsets.symmetric(
                              horizontal: 16,
                              vertical: 6,
                            ),
                            leading: Icon(
                              Icons.add_circle_outline_rounded,
                              color: colors.primary,
                            ),
                            title: Text(
                              AppMessage.newJob.of(context),
                              style: TextStyle(
                                color: colors.primary,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                            enabled: !disabled,
                            onTap: disabled ? null : _newJob,
                          ),
                        ],
                      ),
                    ),
                  const SizedBox(height: 20),
                  if (!widget.jobsOnly) const TrackingControls(),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
