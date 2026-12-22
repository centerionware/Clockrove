import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import '../navigation/workspace_menu_button.dart';
import '../navigation/workspace_section.dart';
import '../tracking/history_api.dart';
import '../tracking/timer_providers.dart';
import 'business_api.dart';
import 'currency_catalog.dart';
import 'business_command.dart';
import 'credit_receipt_screen.dart';
import 'job_credit_api.dart';
import 'job_navigation.dart';

String creditMethodLabel(BuildContext context, String method) =>
    switch (method) {
      'CASH' => AppMessage.creditMethodCash.of(context),
      'CHECK' => AppMessage.creditMethodCheck.of(context),
      'ELECTRONIC' => AppMessage.creditMethodElectronic.of(context),
      _ => method,
    };

String _localTime(JobCreditEntry entry) {
  final local = DateTime.fromMillisecondsSinceEpoch(
    entry.received + entry.offsetSeconds * 1000,
    isUtc: true,
  );
  return local.toIso8601String().replaceFirst(RegExp(r'Z$'), '');
}

class JobCreditsScreen extends ConsumerWidget {
  const JobCreditsScreen({
    super.key,
    required this.jobId,
    required this.jobName,
  });
  final String jobId, jobName;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final result = ref.watch(jobCreditsProvider(jobId));
    final data = result.asData?.value;
    final name = data?.jobName ?? jobName;
    return WorkspaceSectionScope(
      section: jobWorkspaceSection(context, jobId: jobId, name: name),
      child: Scaffold(
        appBar: AppBar(
          title: Text(AppMessage.jobCreditsTitle.of(context)),
          actions: [
            IconButton(
              tooltip: AppMessage.refresh.of(context),
              onPressed: () => ref.invalidate(jobCreditsProvider(jobId)),
              icon: const Icon(Icons.refresh),
            ),
            const WorkspaceMenuButton(),
          ],
        ),
        floatingActionButton: data == null
            ? null
            : FloatingActionButton.extended(
                onPressed: () async {
                  final saved = await Navigator.push<bool>(
                    context,
                    MaterialPageRoute<bool>(
                      builder: (_) => JobCreditEditor(data: data),
                    ),
                  );
                  if (saved == true && context.mounted) {
                    ref.invalidate(jobCreditsProvider(jobId));
                  }
                },
                icon: const Icon(Icons.add),
                label: Text(AppMessage.creditsAdd.of(context)),
              ),
        body: result.when(
          skipLoadingOnReload: true,
          skipError: true,
          loading: () => const Center(child: CircularProgressIndicator()),
          error: (_, _) => Center(
            child: Padding(
              padding: const EdgeInsets.all(32),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(AppMessage.creditLoadFailed.of(context)),
                  const SizedBox(height: 12),
                  TextButton(
                    onPressed: () => ref.invalidate(jobCreditsProvider(jobId)),
                    child: Text(AppMessage.retry.of(context)),
                  ),
                ],
              ),
            ),
          ),
          data: (data) => _CreditsBody(data: data),
        ),
      ),
    );
  }
}

class _CreditsBody extends ConsumerWidget {
  const _CreditsBody({required this.data});
  final JobCredits data;

  Future<void> _openActions(
    BuildContext context,
    WidgetRef ref,
    JobCreditEntry entry,
  ) async {
    final action = await showModalBottomSheet<String>(
      context: context,
      showDragHandle: true,
      builder: (sheet) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (entry.applied)
              Padding(
                padding: const EdgeInsets.fromLTRB(24, 0, 24, 8),
                child: Text(AppMessage.creditAppliedLocked.of(sheet)),
              ),
            ListTile(
              leading: const Icon(Icons.receipt_long_outlined),
              title: Text(AppMessage.creditReceiptOpen.of(sheet)),
              onTap: () => Navigator.pop(sheet, 'receipt'),
            ),
            ListTile(
              enabled: !entry.applied,
              leading: const Icon(Icons.edit_outlined),
              title: Text(AppMessage.creditEdit.of(sheet)),
              onTap: () => Navigator.pop(sheet, 'edit'),
            ),
            ListTile(
              enabled: !entry.applied,
              leading: const Icon(Icons.delete_outline),
              title: Text(AppMessage.creditDelete.of(sheet)),
              onTap: () => Navigator.pop(sheet, 'delete'),
            ),
          ],
        ),
      ),
    );
    if (!context.mounted) return;
    if (action == 'receipt') {
      await Navigator.push<void>(
        context,
        MaterialPageRoute<void>(
          builder: (_) =>
              CreditReceiptScreen(jobId: data.jobId, creditId: entry.id),
        ),
      );
      return;
    }
    if (action == 'edit') {
      final saved = await Navigator.push<bool>(
        context,
        MaterialPageRoute<bool>(
          builder: (_) => JobCreditEditor(data: data, entry: entry),
        ),
      );
      if (saved == true && context.mounted) {
        ref.invalidate(jobCreditsProvider(data.jobId));
      }
    } else if (action == 'delete') {
      await _confirmDelete(context, ref, entry);
    }
  }

  Future<void> _confirmDelete(
    BuildContext context,
    WidgetRef ref,
    JobCreditEntry entry,
  ) async {
    final deleted = await showDialog<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(AppMessage.creditDeleteQuestion.of(dialog)),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(AppMessage.creditDeleteHelp.of(dialog)),
            const SizedBox(height: 16),
            BusinessCommand(
              label: AppMessage.creditDelete.of(dialog),
              create: () {
                final commandId = newBusinessId();
                return () => ref
                    .read(jobCreditApiProvider)
                    .remove(commandId, data.version, entry.id);
              },
              onCommitted: () => Navigator.pop(dialog, true),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog, false),
            child: Text(AppMessage.cancel.of(dialog)),
          ),
        ],
      ),
    );
    if (deleted == true && context.mounted) {
      ref.invalidate(jobCreditsProvider(data.jobId));
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final currency = data.currency;
    final digits = data.digits;
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 96),
      children: [
        Semantics(
          identifier: 'job-credits-available',
          child: Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    AppMessage.creditsAvailable.of(context),
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  const SizedBox(height: 6),
                  Text(
                    localizedMoney(
                      context,
                      currency,
                      data.availableMinor,
                      digits,
                    ),
                    style: Theme.of(context).textTheme.headlineSmall,
                  ),
                  const SizedBox(height: 8),
                  Text(
                    AppMessage.creditsApplied.format(context, {
                      'amount': localizedDecimalValue(
                        context,
                        money(data.appliedMinor, digits),
                      ),
                      'currency': resolvedCurrencySymbol(context, currency),
                    }),
                  ),
                ],
              ),
            ),
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(4, 16, 4, 12),
          child: Text(AppMessage.creditsHelp.of(context)),
        ),
        if (data.entries.isEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 40, horizontal: 16),
            child: Text(
              AppMessage.creditsEmpty.of(context),
              textAlign: TextAlign.center,
            ),
          )
        else
          for (final entry in data.entries)
            Semantics(
              identifier: 'job-credit-entry-${entry.id}',
              child: Card(
                child: ListTile(
                  onTap: () => _openActions(context, ref, entry),
                  title: Text(
                    localizedMoney(
                      context,
                      entry.currency,
                      entry.amountMinor,
                      digits,
                    ),
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  subtitle: Text(
                    [
                      AppMessage.creditEntrySubtitle.format(context, {
                        'method': creditMethodLabel(context, entry.method),
                        'date': entry.receivedLabel,
                      }),
                      if (entry.applied)
                        AppMessage.creditEntryApplied.format(context, {
                          'amount': localizedDecimalValue(
                            context,
                            money(entry.appliedMinor, digits),
                          ),
                          'currency': resolvedCurrencySymbol(
                            context,
                            entry.currency,
                          ),
                        }),
                      if (entry.note.isNotEmpty) entry.note,
                    ].join('\n'),
                  ),
                  trailing: const Icon(Icons.more_vert),
                  isThreeLine: entry.applied || entry.note.isNotEmpty,
                ),
              ),
            ),
      ],
    );
  }
}

class JobCreditEditor extends ConsumerStatefulWidget {
  const JobCreditEditor({super.key, required this.data, this.entry});
  final JobCredits data;
  final JobCreditEntry? entry;
  @override
  ConsumerState<JobCreditEditor> createState() => _JobCreditEditorState();
}

class _JobCreditEditorState extends ConsumerState<JobCreditEditor> {
  final _form = GlobalKey<FormState>();
  final _amount = TextEditingController();
  final _note = TextEditingController();
  String _method = 'CASH';
  late String _local = widget.entry == null
      ? widget.data.localNow
      : _localTime(widget.entry!);
  late int _version = widget.data.version;
  late HistoryTimeChoice? _received = widget.entry == null
      ? HistoryTimeChoice(
          widget.data.now,
          widget.data.nowOffsetSeconds,
          widget.data.nowLabel,
        )
      : HistoryTimeChoice(
          widget.entry!.received,
          widget.entry!.offsetSeconds,
          widget.entry!.receivedLabel,
        );
  String? _amountError, _timeError;
  bool _resolving = false;

  bool get _editing => widget.entry != null;

  @override
  void initState() {
    super.initState();
    final entry = widget.entry;
    if (entry != null) {
      _amount.text = money(entry.amountMinor, widget.data.digits);
      _note.text = entry.note;
      _method = entry.method;
    }
  }

  @override
  void dispose() {
    _amount.dispose();
    _note.dispose();
    super.dispose();
  }

  Future<void> _resolve(String local) async {
    if (_resolving) return;
    setState(() {
      _resolving = true;
      _received = null;
      _timeError = null;
      _local = local;
    });
    try {
      final choices = await ref
          .read(historyApiProvider)
          .resolve(local, widget.data.timezone);
      if (!mounted) return;
      HistoryTimeChoice? selected;
      if (choices.length == 1) {
        selected = choices.single;
      } else if (choices.length > 1) {
        selected = await showDialog<HistoryTimeChoice>(
          context: context,
          builder: (dialog) => SimpleDialog(
            title: Text(AppMessage.chooseUtcOffset.of(dialog)),
            children: [
              for (final choice in choices)
                SimpleDialogOption(
                  onPressed: () => Navigator.pop(dialog, choice),
                  child: Text(choice.label),
                ),
            ],
          ),
        );
      }
      if (!mounted) return;
      setState(() {
        _received = selected;
        _timeError = choices.isEmpty
            ? AppMessage.paymentSkippedTime.of(context)
            : selected == null
            ? AppMessage.paymentChooseOffset.of(context)
            : null;
      });
    } catch (_) {
      if (mounted) {
        setState(
          () => _timeError = AppMessage.paymentCheckTimezone.of(context),
        );
      }
    } finally {
      if (mounted) setState(() => _resolving = false);
    }
  }

  Future<void> _pick() async {
    if (_resolving) return;
    final seed = DateTime.parse(_local);
    final date = await showDatePicker(
      context: context,
      initialDate: DateTime.utc(seed.year, seed.month, seed.day),
      firstDate: DateTime.utc(1),
      lastDate: DateTime.now(),
    );
    if (!mounted || date == null) return;
    final time = await showTimePicker(
      context: context,
      initialTime: TimeOfDay(hour: seed.hour, minute: seed.minute),
    );
    if (!mounted || time == null) return;
    final local = DateTime.utc(
      date.year,
      date.month,
      date.day,
      time.hour,
      time.minute,
    ).toIso8601String().replaceFirst(RegExp(r'Z$'), '');
    await _resolve(local);
  }

  String? _validateAmount(String? value) {
    try {
      final minor = parseMoney(value ?? '', widget.data.digits);
      if (minor == null || BigInt.parse(minor) <= BigInt.zero) {
        return AppMessage.creditAmountPositive.of(context);
      }
      return null;
    } on FormatException {
      return AppMessage.paymentAmountFormat.format(context, {
        'digits': MaterialLocalizations.of(context)
            .formatDecimal(widget.data.digits),
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(timerVersionsProvider, (_, next) {
      next.whenData((version) {
        if (mounted) setState(() => _version = version);
      });
    });
    final data = widget.data;
    final localizations = MaterialLocalizations.of(context);
    final calendar = DateTime.parse(_local);
    final dateLabel =
        '${localizations.formatMediumDate(calendar)} · ${localizations.formatTimeOfDay(TimeOfDay(hour: calendar.hour, minute: calendar.minute))}';
    return Scaffold(
      appBar: AppBar(
        title: Text(
          _editing
              ? AppMessage.creditEditTitle.of(context)
              : AppMessage.creditAddTitle.of(context),
        ),
        actions: const [WorkspaceMenuButton()],
      ),
      body: Form(
        key: _form,
        child: ListView(
          padding: EdgeInsets.fromLTRB(
            20,
            12,
            20,
            24 + MediaQuery.paddingOf(context).bottom,
          ),
          children: [
            Text(data.jobName, style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 16),
            TextFormField(
              controller: _amount,
              keyboardType: const TextInputType.numberWithOptions(
                decimal: true,
              ),
              autocorrect: false,
              enableSuggestions: false,
              maxLength: 1029,
              maxLengthEnforcement: MaxLengthEnforcement.none,
              decoration: InputDecoration(
                labelText: AppMessage.creditAmountField.format(context, {
                  'currency': localizedCurrencyName(context, data.currency),
                }),
                errorText: _amountError,
                errorMaxLines: 4,
              ),
              validator: _validateAmount,
              onChanged: (_) {
                if (_amountError != null) setState(() => _amountError = null);
              },
            ),
            Card(
              child: ListTile(
                leading: const Icon(Icons.event_outlined),
                title: Text(AppMessage.creditDateTime.of(context)),
                subtitle: Text('$dateLabel · ${data.timezone}'),
                trailing: IconButton(
                  tooltip: AppMessage.creditDateTime.of(context),
                  onPressed: _resolving ? null : _pick,
                  icon: const Icon(Icons.edit_calendar_outlined),
                ),
              ),
            ),
            if (_timeError != null)
              Padding(
                padding: const EdgeInsets.only(top: 8),
                child: Text(
                  _timeError!,
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
              ),
            if (_resolving) const LinearProgressIndicator(),
            const SizedBox(height: 8),
            DropdownButtonFormField<String>(
              initialValue: _method,
              decoration: InputDecoration(
                labelText: AppMessage.creditMethod.of(context),
              ),
              items: [
                for (final method in const ['CASH', 'CHECK', 'ELECTRONIC'])
                  DropdownMenuItem(
                    value: method,
                    child: Text(creditMethodLabel(context, method)),
                  ),
              ],
              onChanged: (value) {
                if (value != null) setState(() => _method = value);
              },
            ),
            const SizedBox(height: 12),
            TextFormField(
              controller: _note,
              minLines: 2,
              maxLines: 5,
              maxLength: 4000,
              decoration: InputDecoration(
                labelText: AppMessage.creditNotes.of(context),
              ),
            ),
            const SizedBox(height: 20),
            Text(AppMessage.creditsHelp.of(context)),
            const SizedBox(height: 20),
            BusinessCommand(
              key: const ValueKey('job-credit-command'),
              label: _editing
                  ? AppMessage.creditSaveChanges.of(context)
                  : AppMessage.creditSave.of(context),
              enabled: !_resolving,
              create: () {
                String? minor;
                try {
                  minor = parseMoney(_amount.text, data.digits);
                } on FormatException {
                  throw FormatException(
                    AppMessage.paymentAmountFormat.format(context, {
                      'digits': localizations.formatDecimal(data.digits),
                    }),
                  );
                }
                if (minor == null || BigInt.parse(minor) <= BigInt.zero) {
                  throw FormatException(
                    AppMessage.creditAmountPositive.of(context),
                  );
                }
                final received = _received;
                if (received == null) {
                  throw FormatException(
                    AppMessage.creditConfirmTime.of(context),
                  );
                }
                if (received.instant > DateTime.now().millisecondsSinceEpoch) {
                  throw FormatException(
                    AppMessage.creditDateFuture.of(context),
                  );
                }
                final commandId = newBusinessId();
                final draft = JobCreditDraft(
                  creditId: newBusinessId(),
                  jobId: data.jobId,
                  amountMinor: minor,
                  received: received.instant,
                  timezone: data.timezone,
                  method: _method,
                  note: _note.text.trim(),
                );
                final version = _version;
                final api = ref.read(jobCreditApiProvider);
                final original = widget.entry;
                if (original == null) {
                  return () => api.record(commandId, version, draft);
                }
                return () => api.update(commandId, version, original.id, draft);
              },
              onCommitted: () => Navigator.pop(context, true),
            ),
          ],
        ),
      ),
    );
  }
}
