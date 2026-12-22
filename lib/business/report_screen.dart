import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import '../navigation/workspace_menu_button.dart';
import 'business_api.dart';
import 'currency_catalog.dart';
import 'business_calendar_date.dart';
import 'actual_cost_screen.dart';
import 'business_financial_report_screen.dart';
import 'invoice_review_screen.dart';
import 'invoice_history_screen.dart';
import 'report_api.dart';
import 'billing_mode.dart';
import 'report_map.dart';
import 'report_localization.dart';
import '../tracking/history/history_time_format.dart';

String reportDate(DateTime date) =>
    '${date.year.toString().padLeft(4, '0')}-${date.month.toString().padLeft(2, '0')}-${date.day.toString().padLeft(2, '0')}';
({Map<String, String> arguments, bool hasSeconds}) reportDurationParts(
  String millis,
) {
  final value = BigInt.parse(millis);
  final hour = BigInt.from(3600000);
  final minute = BigInt.from(60000);
  final hours = value ~/ hour;
  final minutes = value.remainder(hour) ~/ minute;
  final remaining = value.remainder(minute);
  final seconds = '${remaining ~/ BigInt.from(1000)}';
  final fraction = remaining
      .remainder(BigInt.from(1000))
      .toString()
      .padLeft(3, '0')
      .replaceFirst(RegExp(r'0+$'), '');
  final arguments = <String, String>{
    'hours': '$hours',
    'minutes': '$minutes',
    'seconds': '$seconds${fraction.isEmpty ? '' : '.$fraction'}',
  };
  return (arguments: arguments, hasSeconds: remaining != BigInt.zero);
}

String reportDuration(BuildContext context, String millis) {
  final parts = reportDurationParts(millis);
  final arguments = parts.arguments.map(
    (key, value) => MapEntry(key, localizedDecimalValue(context, value)),
  );
  return parts.hasSeconds
      ? AppMessage.durationHoursMinutesSeconds.format(context, arguments)
      : AppMessage.durationHoursMinutes.format(context, arguments);
}

class ReportScreen extends ConsumerStatefulWidget {
  const ReportScreen({super.key, this.jobId});
  final String? jobId;
  @override
  ConsumerState<ReportScreen> createState() => _ReportScreenState();
}

class _ReportScreenState extends ConsumerState<ReportScreen>
    with WidgetsBindingObserver {
  ReportContext? _context;
  ReportSelection? _selection;
  String? _error;
  bool _exporting = false;
  bool _invoicePending = false;
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _load();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _load();
    }
  }

  Future<void> _load() async {
    if (_invoicePending) return;
    try {
      final data = await ref
          .read(reportApiProvider)
          .context(jobIds: widget.jobId == null ? null : [widget.jobId!]);
      if (!mounted) return;
      final now = DateTime.now();
      final previous = _selection;
      setState(() {
        _context = data;
        _error = null;
        _selection = ReportSelection(
          previous?.firstDate ??
              data.defaultFirstDate ??
              reportDate(DateTime(now.year, now.month)),
          previous?.lastDate ?? reportDate(now),
          data.timezone,
          previous?.jobs
                  .where((id) => data.jobs.any((j) => j.id == id))
                  .toList() ??
              (widget.jobId == null
                  ? data.jobs.map((j) => j.id).toList()
                  : [widget.jobId!]),
        );
      });
    } catch (_) {
      if (mounted) {
        setState(() => _error = AppMessage.reportUnavailable.of(context));
      }
    }
  }

  Future<void> _range() async {
    if (_invoicePending) return;
    final selection = _selection!;
    final range = await showDateRangePicker(
      context: context,
      firstDate: DateTime(1900),
      lastDate: DateTime(9999),
      initialDateRange: DateTimeRange(
        start: DateTime.parse(selection.firstDate),
        end: DateTime.parse(selection.lastDate),
      ),
    );
    if (range != null && mounted) {
      setState(
        () => _selection = ReportSelection(
          reportDate(range.start),
          reportDate(range.end),
          selection.timezone,
          selection.jobs,
        ),
      );
    }
  }

  Future<void> _jobs() async {
    if (_invoicePending) return;
    final selected = _selection!.jobs.toSet();
    final result = await showDialog<List<String>>(
      context: context,
      builder: (dialog) => StatefulBuilder(
        builder: (dialog, update) => AlertDialog(
          title: Text(AppMessage.reportJobs.of(context)),
          content: SizedBox(
            width: 360,
            child: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  for (final job in _context!.jobs)
                    CheckboxListTile(
                      contentPadding: EdgeInsets.zero,
                      title: Text(job.name),
                      subtitle: job.archived
                          ? Text(AppMessage.archived.of(context))
                          : null,
                      value: selected.contains(job.id),
                      onChanged: (v) => update(() {
                        if (v == true) {
                          selected.add(job.id);
                        } else {
                          selected.remove(job.id);
                        }
                      }),
                    ),
                ],
              ),
            ),
          ),
          actions: [
            FilledButton(
              onPressed: selected.isEmpty
                  ? null
                  : () => Navigator.pop(dialog, selected.toList()),
              child: Text(AppMessage.reportApplyFilters.of(context)),
            ),
          ],
        ),
      ),
    );
    if (result != null && mounted) {
      setState(
        () => _selection = ReportSelection(
          _selection!.firstDate,
          _selection!.lastDate,
          _selection!.timezone,
          result,
        ),
      );
    }
  }

  Future<void> _chooseExport(
    WorkReport report,
    ReportSelection selection,
  ) async {
    final names = _context!.jobs
        .where((job) => selection.jobs.contains(job.id))
        .map((job) => job.name);
    final gps = await showModalBottomSheet<bool>(
      context: context,
      useSafeArea: true,
      builder: (sheet) => SafeArea(
        child: ListView(
          shrinkWrap: true,
          padding: const EdgeInsets.all(16),
          children: [
            Text(
              AppMessage.exportTimesheet.of(sheet),
              style: Theme.of(sheet).textTheme.titleLarge,
            ),
            Text(
              AppMessage.dateRangeLabel.format(sheet, {
                'first': MaterialLocalizations.of(sheet)
                    .formatCompactDate(DateTime.parse(selection.firstDate)),
                'last': MaterialLocalizations.of(sheet)
                    .formatCompactDate(DateTime.parse(selection.lastDate)),
              }),
            ),
            Text(names.join(' · ')),
            ListTile(
              leading: const Icon(Icons.table_chart_outlined),
              title: Text(AppMessage.reportExportCsv.of(sheet)),
              onTap: () => Navigator.pop(sheet, false),
            ),
            ListTile(
              leading: const Icon(Icons.location_on_outlined),
              title: Text(AppMessage.reportExportGpsCsv.of(sheet)),
              enabled: report.points.isNotEmpty,
              onTap: report.points.isEmpty
                  ? null
                  : () => Navigator.pop(sheet, true),
            ),
          ],
        ),
      ),
    );
    if (gps != null && mounted) await _csv(report, selection, gps);
  }

  Future<void> _csv(
    WorkReport report,
    ReportSelection selection,
    bool gps,
  ) async {
    if (_exporting || _invoicePending) return;
    setState(() => _exporting = true);
    try {
      final saved = await ref
          .read(reportApiProvider)
          .saveCsv(selection, report.version, gps);
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(
              (saved
                      ? AppMessage.reportCsvSaved
                      : AppMessage.reportExportCancelled)
                  .of(context),
            ),
          ),
        );
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(AppMessage.reportWorkExportFailed.of(context)),
          ),
        );
      }
    } finally {
      if (mounted) setState(() => _exporting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final selection = _selection;
    return Scaffold(
      appBar: AppBar(
        title: Text(AppMessage.workReport.of(context)),
        actions: [
          IconButton(
            tooltip: AppMessage.refreshReport.of(context),
            onPressed: () {
              _load();
              if (selection != null) {
                ref.invalidate(reportProvider(selection));
              }
            },
            icon: const Icon(Icons.refresh),
          ),
          const WorkspaceMenuButton(),
        ],
      ),
      body: selection == null
          ? Center(
              child: _error == null
                  ? const CircularProgressIndicator()
                  : TextButton(onPressed: _load, child: Text(_error!)),
            )
          : selection.jobs.isEmpty
          ? Center(child: Text(AppMessage.reportCreateJob.of(context)))
          : ref
                .watch(reportProvider(selection))
                .when(
                  skipLoadingOnReload: true,
                  loading: () =>
                      const Center(child: CircularProgressIndicator()),
                  error: (_, _) => Center(
                    child: Padding(
                      padding: const EdgeInsets.all(24),
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Text(AppMessage.reportUnavailable.of(context)),
                          TextButton(
                            onPressed: _range,
                            child: Text(
                              AppMessage.reportChangeDates.of(context),
                            ),
                          ),
                          TextButton(
                            onPressed: _jobs,
                            child: Text(
                              AppMessage.reportChooseJobs.of(context),
                            ),
                          ),
                          FilledButton(
                            onPressed: () =>
                                ref.invalidate(reportProvider(selection)),
                            child: Text(AppMessage.retryReport.of(context)),
                          ),
                        ],
                      ),
                    ),
                  ),
                  data: (report) => ListView(
                    padding: const EdgeInsets.all(20),
                    children: [
                      Wrap(
                        spacing: 12,
                        runSpacing: 8,
                        children: [
                          OutlinedButton.icon(
                            onPressed: _invoicePending ? null : _range,
                            icon: const Icon(Icons.date_range),
                            label: Text(
                              AppMessage.dateRangeLabel.format(context, {
                                'first': MaterialLocalizations.of(context)
                                    .formatCompactDate(
                                      DateTime.parse(selection.firstDate),
                                    ),
                                'last': MaterialLocalizations.of(context)
                                    .formatCompactDate(
                                      DateTime.parse(selection.lastDate),
                                    ),
                              }),
                            ),
                          ),
                          OutlinedButton.icon(
                            onPressed: _invoicePending ? null : _jobs,
                            icon: const Icon(Icons.filter_list),
                            label: Text(
                              AppMessage.reportSelectedJobs.format(context, {
                                'count': MaterialLocalizations.of(context)
                                    .formatDecimal(selection.jobs.length),
                              }),
                            ),
                          ),
                        ],
                      ),
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 12),
                        child: Text(
                          AppMessage.reportTimezoneHourlyHelp.format(context, {
                            'timezone': selection.timezone,
                          }),
                        ),
                      ),
                      for (final total in report.totals)
                        Card(
                          child: Padding(
                            padding: const EdgeInsets.all(20),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  total.name,
                                  style: Theme.of(context)
                                      .textTheme
                                      .titleMedium,
                                ),
                                const SizedBox(height: 8),
                                Text(
                                  total.amount == null
                                      ? AppMessage.reportAmountUnavailable.of(
                                          context,
                                        )
                                      : localizedMoney(
                                          context,
                                          total.currency,
                                          total.amount,
                                          total.digits,
                                        ),
                                  style: Theme.of(context)
                                      .textTheme
                                      .headlineSmall,
                                ),
                                const SizedBox(height: 8),
                                Text(switch ((total.mode, total.rate)) {
                                  ('TASK', _) when total.missing > 0 =>
                                    reportPlural(
                                      context,
                                      AppMessage.reportTaskPricesMissing,
                                      total.missing,
                                    ),
                                  ('TASK', _) =>
                                    AppMessage.reportCompletedBillableTasks.of(
                                      context,
                                    ),
                                  ('COMBINED', _) when total.missing > 0 =>
                                    reportPlural(
                                      context,
                                      AppMessage.reportTaskPricesMissing,
                                      total.missing,
                                    ),
                                  ('COMBINED', _) when total.duration == '0' =>
                                    AppMessage.reportCompletedBillableTasks.of(
                                      context,
                                    ),
                                  ('COMBINED', null) =>
                                    AppMessage.reportHourlyRateUnset.format(
                                      context,
                                      {
                                        'currency': localizedCurrencyName(
                                          context,
                                          total.currency,
                                        ),
                                      },
                                    ),
                                  ('COMBINED', final rate) =>
                                    AppMessage.reportCombinedBreakdown.format(
                                      context,
                                      {
                                        'duration': reportDuration(
                                          context,
                                          total.duration,
                                        ),
                                        'currency': resolvedCurrencySymbol(
                                          context,
                                          total.currency,
                                        ),
                                        'rate': localizedDecimalValue(
                                          context,
                                          money(rate, total.digits),
                                        ),
                                      },
                                    ),
                                  (_, null) =>
                                    AppMessage.reportHourlyRateUnset.format(
                                      context,
                                      {
                                        'currency': localizedCurrencyName(
                                          context,
                                          total.currency,
                                        ),
                                      },
                                    ),
                                  (_, final rate) =>
                                    AppMessage.reportHourlyBreakdown.format(
                                      context,
                                      {
                                        'duration': reportDuration(
                                          context,
                                          total.duration,
                                        ),
                                        'currency': resolvedCurrencySymbol(
                                          context,
                                          total.currency,
                                        ),
                                        'rate': localizedDecimalValue(
                                          context,
                                          money(rate, total.digits),
                                        ),
                                      },
                                    ),
                                }),
                                if (total.mode == taskBillingMode ||
                                    total.mode == combinedBillingMode)
                                  Text(
                                    AppMessage.reportTaskDuration.format(
                                      context,
                                      {
                                        'duration': reportDuration(
                                          context,
                                          total.duration,
                                        ),
                                      },
                                    ),
                                  ),
                                if (total.mode == hourlyBillingMode)
                                  Text(
                                    AppMessage.reportRoundingNote.of(context),
                                  ),
                                if (total.mode == combinedBillingMode)
                                  Text(
                                    AppMessage.reportCombinedNote.of(context),
                                  ),
                              ],
                            ),
                          ),
                        ),
                      const SizedBox(height: 16),
                      Wrap(
                        spacing: 12,
                        runSpacing: 12,
                        crossAxisAlignment: WrapCrossAlignment.start,
                        children: [
                          OutlinedButton.icon(
                            onPressed: _exporting || _invoicePending
                                ? null
                                : () => _chooseExport(report, selection),
                            icon: const Icon(Icons.file_download_outlined),
                            label: Text(AppMessage.exportTimesheet.of(context)),
                          ),
                          if (report.totals.length == 1)
                            SizedBox(
                              width: 180,
                              child: _InvoiceButton(
                                selection: selection,
                                onPendingChanged: (value) {
                                  if (mounted) {
                                    setState(() => _invoicePending = value);
                                  }
                                },
                              ),
                            ),
                        ],
                      ),
                      Align(
                        alignment: Alignment.centerLeft,
                        child: OutlinedButton.icon(
                          onPressed: () => Navigator.push(
                            context,
                            MaterialPageRoute<void>(
                              builder: (_) => const ActualCostScreen(),
                            ),
                          ),
                          icon: const Icon(
                            Icons.account_balance_wallet_outlined,
                          ),
                          label: Text(AppMessage.reportDirectCosts.of(context)),
                        ),
                      ),
                      Align(
                        alignment: Alignment.centerLeft,
                        child: OutlinedButton.icon(
                          onPressed: () => Navigator.push(
                            context,
                            MaterialPageRoute<void>(
                              builder: (_) => BusinessFinancialReportScreen(
                                initialJobIds: selection.jobs,
                              ),
                            ),
                          ),
                          icon: const Icon(Icons.assessment_outlined),
                          label: Text(AppMessage.taxFinances.of(context)),
                        ),
                      ),
                      if (report.totals.length != 1)
                        Padding(
                          padding: const EdgeInsets.only(top: 12),
                          child: Text(
                            AppMessage.reportInvoiceScopeHelp.of(context),
                          ),
                        ),
                      if (selection.jobs.length == 1)
                        TextButton.icon(
                          onPressed: () => Navigator.push(
                            context,
                            MaterialPageRoute<void>(
                              builder: (_) =>
                                  InvoiceHistory(jobId: selection.jobs.single),
                            ),
                          ),
                          icon: const Icon(Icons.receipt_long_outlined),
                          label: Text(
                            AppMessage.reportPreparedInvoices.of(context),
                          ),
                        ),
                      const SizedBox(height: 24),
                      OutlinedButton.icon(
                        onPressed: report.displayPoints.isEmpty
                            ? null
                            : () => Navigator.push(
                                context,
                                MaterialPageRoute<void>(
                                  builder: (_) => ReportMap(
                                    points: report.points,
                                    provisionalPoints: report.provisionalPoints,
                                    timezone: selection.timezone,
                                  ),
                                ),
                              ),
                        icon: const Icon(Icons.map_outlined),
                        label: Text(
                          reportPlural(
                            context,
                            AppMessage.reportMapSamples,
                            report.displayPoints.length,
                          ),
                        ),
                      ),
                      if (report.excluded.isNotEmpty)
                        Card(
                          child: Padding(
                            padding: const EdgeInsets.all(16),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  AppMessage.reportExcluded.of(context),
                                  style: Theme.of(context)
                                      .textTheme
                                      .titleMedium,
                                ),
                                for (final item in report.excluded)
                                  Text(
                                    [
                                      item.label,
                                      (item.reason == 'NEEDS_REVIEW'
                                              ? AppMessage.reportNeedsReview
                                              : AppMessage
                                                    .reportActiveOrProvisional)
                                          .of(context),
                                    ].join(' · '),
                                  ),
                              ],
                            ),
                          ),
                        ),
                      const SizedBox(height: 24),
                      Text(
                        AppMessage.reportFinalizedTime.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      if (report.intervals.isEmpty)
                        Padding(
                          padding: const EdgeInsets.symmetric(vertical: 16),
                          child: Text(
                            AppMessage.reportNoFinalizedWork.of(context),
                          ),
                        ),
                      for (final interval in report.intervals)
                        Card(
                          child: ListTile(
                            title: Text(
                              '${businessCalendarDate(context, interval.date)} · ${interval.name}',
                            ),
                            subtitle: Text(
                              '${interval.startLabel}\n${interval.endLabel}\n${historyOriginLabel(context, interval.origin)}',
                            ),
                            trailing: ConstrainedBox(
                              constraints: const BoxConstraints(maxWidth: 120),
                              child: Text(
                                reportDuration(
                                  context,
                                  (interval.end - interval.start).toString(),
                                ),
                                textAlign: TextAlign.end,
                              ),
                            ),
                          ),
                        ),
                      const SizedBox(height: 24),
                      Text(
                        AppMessage.reportCompletedBillableTasks.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      if (report.tasks.isEmpty)
                        Padding(
                          padding: const EdgeInsets.symmetric(vertical: 16),
                          child: Text(
                            AppMessage.reportNoBillableTasks.of(context),
                          ),
                        ),
                      for (final task in report.tasks)
                        Card(
                          child: ListTile(
                            title: Text(task.title),
                            subtitle: Text(
                              [
                                task.date,
                                report.totals
                                            .firstWhere(
                                              (t) => t.jobId == task.jobId,
                                            )
                                            .mode ==
                                        hourlyBillingMode
                                    ? AppMessage.reportHourlyTaskPrice.of(
                                        context,
                                      )
                                    : AppMessage.reportBilledQuantity.format(
                                        context,
                                        {
                                          'quantity': localizedDecimalValue(
                                            context,
                                            taskQuantity(task.quantityUnits),
                                          ),
                                        },
                                      ),
                              ].join('\n'),
                            ),
                            trailing: ConstrainedBox(
                              constraints: const BoxConstraints(maxWidth: 140),
                              child: Text(
                                task.price == null
                                    ? AppMessage.reportPriceUnset.of(context)
                                    : localizedMoney(
                                        context,
                                        task.currency,
                                        taskAmount(
                                          task.price,
                                          task.quantityUnits,
                                        ),
                                        report.totals
                                            .firstWhere(
                                              (t) => t.jobId == task.jobId,
                                            )
                                            .digits,
                                      ),
                                textAlign: TextAlign.end,
                              ),
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
    );
  }
}

class _InvoiceButton extends StatelessWidget {
  const _InvoiceButton({
    required this.selection,
    required this.onPendingChanged,
  });
  final ReportSelection selection;
  final ValueChanged<bool> onPendingChanged;
  @override
  Widget build(BuildContext context) => OutlinedButton.icon(
    label: Text(AppMessage.reportExportPdf.of(context)),
    icon: const Icon(Icons.receipt_long_outlined),
    onPressed: () => Navigator.push(
      context,
      MaterialPageRoute<void>(
        builder: (_) => InvoiceReviewScreen(
          selection: selection,
          onPendingChanged: onPendingChanged,
        ),
      ),
    ),
  );
}
