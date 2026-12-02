import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import '../tracking/timer_providers.dart';
import 'business_api.dart';
import 'business_command.dart';
import 'creation_fields.dart';
import 'job_screen.dart';
import 'quote_detail_screen.dart';
import 'quote_editor.dart';
import 'settings_api.dart';

enum WorkKind { job, quote }

typedef CreatedWork = ({WorkKind kind, String id, String name});

Future<CreatedWork?> openWorkCreation(
  BuildContext context, {
  WorkKind initial = WorkKind.job,
  String? linkedJobId,
  bool openCreatedJob = true,
}) async {
  final result = await Navigator.of(context).push<CreatedWork>(
    MaterialPageRoute(
      builder: (_) =>
          WorkCreationScreen(initial: initial, linkedJobId: linkedJobId),
    ),
  );
  if (context.mounted &&
      result != null &&
      (openCreatedJob || result.kind == WorkKind.quote)) {
    await Navigator.of(context).push<void>(
      MaterialPageRoute(
        builder: (_) => result.kind == WorkKind.quote
            ? QuoteDetailScreen(quoteId: result.id)
            : JobScreen(jobId: result.id, jobName: result.name),
      ),
    );
  }
  return result;
}

class WorkCreationScreen extends ConsumerStatefulWidget {
  const WorkCreationScreen({
    super.key,
    required this.initial,
    this.linkedJobId,
  });
  final WorkKind initial;
  final String? linkedJobId;

  @override
  ConsumerState<WorkCreationScreen> createState() => _WorkCreationScreenState();
}

class _WorkCreationScreenState extends ConsumerState<WorkCreationScreen> {
  final _draft = CreationDraft();
  final _jobId = newBusinessId(), _quoteId = newBusinessId();
  late WorkKind _kind = widget.initial;
  late bool _visitedQuote = _kind == WorkKind.quote;
  bool _pending = false;
  final _form = GlobalKey<FormState>();

  @override
  void dispose() {
    _draft.name.dispose();
    super.dispose();
  }

  void _finished(WorkKind kind) {
    ref.invalidate(timerSnapshotProvider);
    Navigator.pop(context, (
      kind: kind,
      id: kind == WorkKind.job ? _jobId : _quoteId,
      name: _draft.name.text.trim(),
    ));
  }

  @override
  Widget build(BuildContext context) {
    final settings = ref.watch(businessSettingsProvider);
    final snapshot = ref.watch(timerSnapshotProvider);
    final stackChoices =
        MediaQuery.sizeOf(context).width < 480 &&
        MediaQuery.textScalerOf(context).scale(1) > 1.5;
    return PopScope(
      canPop: !_pending,
      child: Scaffold(
        appBar: AppBar(
          title: Text(
            (_kind == WorkKind.job ? AppMessage.newJob : AppMessage.quoteDraft)
                .of(context),
          ),
        ),
        body: SafeArea(
          child: Column(
            children: [
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: SegmentedButton<WorkKind>(
                  direction: stackChoices ? Axis.vertical : Axis.horizontal,
                  showSelectedIcon: false,
                  segments: [
                    ButtonSegment(
                      value: WorkKind.job,
                      icon: const Icon(Icons.work_outline),
                      label: Text(AppMessage.creationJob.of(context)),
                    ),
                    ButtonSegment(
                      value: WorkKind.quote,
                      icon: const Icon(Icons.description_outlined),
                      label: Text(AppMessage.creationQuote.of(context)),
                    ),
                  ],
                  selected: {_kind},
                  onSelectionChanged: _pending
                      ? null
                      : (selection) => setState(() {
                          _kind = selection.single;
                          if (_kind == WorkKind.quote) _visitedQuote = true;
                        }),
                ),
              ),
              Expanded(
                child: IndexedStack(
                  index: _kind.index,
                  children: [
                    Form(
                      key: _form,
                      child: ListView(
                        padding: const EdgeInsets.all(16),
                        children: [
                          Text(AppMessage.creationHelp.of(context)),
                          TextFormField(
                            controller: _draft.name,
                            enabled: !_pending,
                            textCapitalization: TextCapitalization.sentences,
                            maxLength: 240,
                            decoration: InputDecoration(
                              labelText: AppMessage.creationName.of(context),
                            ),
                            validator: (value) =>
                                value == null || value.trim().isEmpty
                                ? AppMessage.quoteRequiredValue.of(context)
                                : null,
                          ),
                          CreationCustomerField(
                            customerId: _draft.customerId,
                            customers: settings.value?.customers ?? [],
                            onChanged: _pending || !settings.hasValue
                                ? null
                                : (id) =>
                                      setState(() => _draft.customerId = id),
                          ),
                          if (settings.hasError)
                            TextButton.icon(
                              onPressed: () =>
                                  ref.invalidate(businessSettingsProvider),
                              icon: const Icon(Icons.refresh),
                              label: Text(AppMessage.retrySettings.of(context)),
                            ),
                          if (snapshot.hasError)
                            TextButton.icon(
                              onPressed: () =>
                                  ref.invalidate(timerSnapshotProvider),
                              icon: const Icon(Icons.refresh),
                              label: Text(AppMessage.retryJobs.of(context)),
                            ),
                          BusinessCommand(
                            label: AppMessage.create.of(context),
                            enabled: !_pending && snapshot.hasValue,
                            onPendingChanged: (pending) =>
                                setState(() => _pending = pending),
                            create: () {
                              if (!_form.currentState!.validate()) {
                                throw FormatException(
                                  AppMessage.quoteRequiredValue.of(context),
                                );
                              }
                              final command = newBusinessId(),
                                  name = _draft.name.text.trim(),
                                  customer = _draft.customerId;
                              final version = ref
                                  .read(timerSnapshotProvider)
                                  .requireValue
                                  .version;
                              final api = ref.read(timerApiProvider);
                              return () async {
                                final outcome = await api.createJob(
                                  id: command,
                                  version: version,
                                  jobId: _jobId,
                                  name: name,
                                  customerId: customer,
                                );
                                ref.invalidate(timerSnapshotProvider);
                                return outcome;
                              };
                            },
                            onCommitted: () => _finished(WorkKind.job),
                          ),
                        ],
                      ),
                    ),
                    if (_visitedQuote)
                      QuoteEditor(
                        quoteId: _quoteId,
                        creationDraft: _draft,
                        initialJobId: widget.linkedJobId,
                        onPendingChanged: (pending) =>
                            setState(() => _pending = pending),
                        onCreated: () => _finished(WorkKind.quote),
                      )
                    else
                      const SizedBox.shrink(),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
