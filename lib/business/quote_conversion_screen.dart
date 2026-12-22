import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import '../navigation/destination_row.dart';
import 'business_api.dart';
import 'currency_catalog.dart';
import 'job_screen.dart';
import 'quote_scope_api.dart';
import 'quote_scope_form_screen.dart';
import '../navigation/workspace_menu_button.dart';

/// Operates on one frozen revision. The native scope command commits the
/// acceptance, job and tasks together after the user reviews the exact mapping.
class QuoteConversionScreen extends ConsumerStatefulWidget {
  const QuoteConversionScreen({
    super.key,
    required this.quoteId,
    required this.revision,
  });

  final String quoteId;
  final int revision;

  @override
  ConsumerState<QuoteConversionScreen> createState() =>
      _QuoteConversionScreenState();
}

class _QuoteConversionScreenState extends ConsumerState<QuoteConversionScreen> {
  late Future<QuoteScopeData> _data = _read();
  String? _chosenGroup;
  ({String id, String name})? _job;

  Future<QuoteScopeData> _read() =>
      ref.read(quoteScopeApiProvider).read(widget.quoteId, widget.revision);

  void _openJob(String id, String name) {
    setState(() => _job = (id: id, name: name));
  }

  @override
  Widget build(BuildContext context) {
    final job = _job;
    if (job != null) return JobScreen(jobId: job.id, jobName: job.name);

    return FutureBuilder<QuoteScopeData>(
      future: _data,
      builder: (context, snapshot) {
        final data = snapshot.data;
        if (snapshot.connectionState == ConnectionState.done && data != null) {
          return _content(context, data);
        }
        return Scaffold(
          appBar: AppBar(
            title: Text(AppMessage.quoteCreateJob.of(context)),
            actions: const [WorkspaceMenuButton()],
          ),
          body: Center(
            child: snapshot.hasError
                ? TextButton(
                    onPressed: () => setState(() => _data = _read()),
                    child: Text(AppMessage.retry.of(context)),
                  )
                : const CircularProgressIndicator(),
          ),
        );
      },
    );
  }

  Widget _content(BuildContext context, QuoteScopeData data) {
    final issued = data.issued;
    final canConvert =
        !data.historical &&
        (issued.decision == null || issued.decision == 'ACCEPTED');
    final groups = quoteScopeGroups(issued.draft);
    final unfinished = groups
        .where(
          (group) =>
              group.lines.any((line) => !data.linkedLines.contains(line.id)),
        )
        .toList();
    final mappedJobs = data.bindings
        .where((binding) => data.linkedLines.contains(binding.lineId))
        .map((binding) => binding.jobId)
        .toSet();
    final group = _chosenGroup != null
        ? unfinished.where((item) => item.key == _chosenGroup).firstOrNull
        : groups.length == 1
        ? unfinished.firstOrNull
        : null;
    if (canConvert && group != null) {
      return QuoteScopeFormScreen(
        initial: data,
        groupKey: group.key,
        onConverted: _openJob,
      );
    }
    final jobs = data.jobs.where((job) => mappedJobs.contains(job.id)).toList();
    if (canConvert && unfinished.isEmpty && jobs.length == 1) {
      return JobScreen(jobId: jobs.single.id, jobName: jobs.single.name);
    }
    return Scaffold(
      appBar: AppBar(
        title: Text(issued.draft.title),
        actions: const [WorkspaceMenuButton()],
      ),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            if (!canConvert)
              Text(AppMessage.quoteScopeAcceptanceRequired.of(context))
            else ...[
              for (final job in jobs)
                DestinationRow(
                  icon: Icons.work_outline,
                  label: job.name,
                  onTap: () => _openJob(job.id, job.name),
                ),
              if (mappedJobs.length > jobs.length)
                Text(AppMessage.quoteScopeMappedJobUnavailable.of(context)),
              if (unfinished.isNotEmpty)
                Text(AppMessage.quoteScopeMultipleGroups.of(context)),
              for (final item in unfinished)
                DestinationRow(
                  icon: Icons.playlist_add_check,
                  label: item.rate == null
                      ? AppMessage.quoteScopeFixedPriceItems.of(context)
                      : AppMessage.quoteScopeAgreedRate.format(context, {
                          'currency': resolvedCurrencySymbol(
                            context,
                            issued.draft.currency,
                          ),
                          'rate': localizedDecimalValue(
                            context,
                            money(item.rate, issued.digits),
                          ),
                        }),
                  onTap: () => setState(() => _chosenGroup = item.key),
                ),
            ],
          ],
        ),
      ),
    );
  }
}
