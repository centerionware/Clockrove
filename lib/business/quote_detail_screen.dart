import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'quote_history_tile.dart';

import '../l10n/app_localizations.dart';
import 'business_api.dart';
import 'currency_catalog.dart';
import 'business_calendar_date.dart';
import 'job_screen.dart';
import '../navigation/destination_row.dart';
import 'business_command.dart';
import 'quote_api.dart';
import 'quote_document_screen.dart';
import 'quote_conversion_screen.dart';
import 'quote_editor.dart';
import 'quote_scope_screen.dart';
import 'quote_invoice_screen.dart';
import 'quote_related_invoices_screen.dart';
import '../navigation/workspace_menu_button.dart';
import '../navigation/workspace_section.dart';

class QuoteDetailScreen extends ConsumerWidget {
  const QuoteDetailScreen({super.key, required this.quoteId});
  final String quoteId;
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final value = ref.watch(quoteProvider(quoteId));
    return value.when(
      skipLoadingOnReload: true,
      skipError: true,
      loading: () => Scaffold(
        appBar: AppBar(
          title: Text(AppMessage.quoteDetailTitle.of(context)),
          actions: const [WorkspaceMenuButton()],
        ),
        body: const Center(child: CircularProgressIndicator()),
      ),
      error: (_, _) => Scaffold(
        appBar: AppBar(
          title: Text(AppMessage.quoteDetailTitle.of(context)),
          actions: const [WorkspaceMenuButton()],
        ),
        body: Center(
          child: TextButton(
            onPressed: () => ref.invalidate(quoteProvider(quoteId)),
            child: Text(AppMessage.quoteDetailRetry.of(context)),
          ),
        ),
      ),
      data: (data) => WorkspaceSectionScope(
        section: _section(context, data),
        child: _QuoteDetail(
          key: ValueKey(quoteId),
          id: quoteId,
          data: data,
          refreshFailed: value.hasError,
        ),
      ),
    );
  }

  WorkspaceSection _section(BuildContext context, QuoteData data) {
    final latest = data.latest;
    final linkedJobId = data.draft?.jobId ?? latest?.draft.jobId;
    final jobName = data.jobName;
    final title = latest?.number ?? AppMessage.quoteDraft.of(context);
    return WorkspaceSection(
      title: AppMessage.workspaceQuoteSection.format(context, {
        'number': title,
      }),
      destinations: [
        WorkspaceDestination(
          icon: Icons.description_outlined,
          label: AppMessage.quoteDetailTitle.of(context),
          builder: (_) => QuoteDetailScreen(quoteId: quoteId),
        ),
        WorkspaceDestination(
          icon: Icons.receipt_long,
          label: AppMessage.quoteRelatedInvoices.of(context),
          builder: (_) => QuoteRelatedInvoicesScreen(quoteId: quoteId),
        ),
        if (linkedJobId != null && jobName != null)
          WorkspaceDestination(
            icon: Icons.work_outline,
            label: AppMessage.quoteScopeJobLabel.format(context, {
              'job': jobName,
            }),
            builder: (_) => JobScreen(jobId: linkedJobId, jobName: jobName),
          ),
      ],
    );
  }
}

class _HistoryPage {
  const _HistoryPage(this.entries, this.more);
  final List<QuoteHistoryEntry> entries;
  final bool more;
}

class _DecisionReview {
  const _DecisionReview(this.version, this.revision, this.decision, this.note);
  final int version, revision;
  final String decision, note;
}

class _QuoteDetail extends ConsumerStatefulWidget {
  const _QuoteDetail({
    super.key,
    required this.id,
    required this.data,
    required this.refreshFailed,
  });
  final String id;
  final QuoteData data;
  final bool refreshFailed;
  @override
  ConsumerState<_QuoteDetail> createState() => _QuoteDetailState();
}

class _QuoteDetailState extends ConsumerState<_QuoteDetail> {
  final _note = TextEditingController();
  String _decision = 'ACCEPTED';
  String? _noteError, _pendingKind;
  int? _issueVersion;
  _DecisionReview? _decisionReview;
  Future<_HistoryPage> _readHistory() async {
    final entries = await ref.read(quoteApiProvider).history(widget.id);
    return _HistoryPage(entries, entries.length == 20);
  }

  late Future<_HistoryPage> _history = _readHistory();
  bool get _pending => _pendingKind != null;
  bool get _eligible => !_pending && !widget.refreshFailed;
  @override
  void dispose() {
    _note.dispose();
    super.dispose();
  }

  @override
  void didUpdateWidget(covariant _QuoteDetail oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.data.version != widget.data.version) {
      _history = _readHistory();
      if (!_pending) {
        _issueVersion = null;
        _decisionReview = null;
      }
    }
  }

  void _refresh() => ref.invalidate(quoteProvider(widget.id));
  Future<void> _edit() async {
    await Navigator.push<bool>(
      context,
      MaterialPageRoute<bool>(builder: (_) => QuoteEditor(quoteId: widget.id)),
    );
    if (mounted) {
      _refresh();
    }
  }

  Future<void> _scope(
    QuoteRevision revision, {
    bool createNewJob = false,
  }) async {
    await Navigator.push<void>(
      context,
      MaterialPageRoute<void>(
        builder: (_) => QuoteScopeScreen(
          quoteId: revision.id,
          revision: revision.revision,
          createNewJob: createNewJob,
        ),
      ),
    );
    if (mounted) {
      _refresh();
    }
  }

  Future<void> _invoiceQuote(QuoteRevision revision) async {
    await Navigator.push<void>(
      context,
      MaterialPageRoute<void>(
        builder: (_) => QuoteInvoiceScreen(
          quoteId: revision.id,
          revision: revision.revision,
        ),
      ),
    );
    if (mounted) {
      _refresh();
    }
  }

  void _document(QuoteRevision revision) => Navigator.push<void>(
    context,
    MaterialPageRoute<void>(
      builder: (_) => QuoteDocumentScreen(
        quoteId: revision.id,
        revision: revision.revision,
        number: revision.number,
      ),
    ),
  );
  Future<void> _reviewIssue() async {
    final data = widget.data,
        draft = widget.data.draft,
        digits = widget.data.draftDigits;
    if (draft == null || digits == null) {
      return;
    }
    late final ({String subtotal, String tax, String total}) total;
    try {
      total = quoteTotals(draft.lines, draft.taxUnits);
    } on QuoteValidationException catch (error) {
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(error.messageKey.of(context))));
      }
      return;
    }
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(
          data.latest == null
              ? AppMessage.quoteIssueQuestion.of(context)
              : AppMessage.quoteIssueRevisionQuestion.format(context, {
                  'revision': localizedInteger(
                    context,
                    data.latest!.revision + 1,
                  ),
                }),
        ),
        content: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(draft.title, style: Theme.of(context).textTheme.titleMedium),
              Text(
                data.draftCustomer.isEmpty
                    ? AppMessage.noCustomer.of(context)
                    : AppMessage.quoteInvoiceReviewCustomer.format(context, {
                        'customer': data.draftCustomer,
                      }),
              ),
              Text(
                data.draftEmail.isEmpty
                    ? AppMessage.quoteIssueEmailMissing.of(context)
                    : AppMessage.quoteInvoiceReviewEmail.format(context, {
                        'email': data.draftEmail,
                      }),
              ),
              Text(
                data.draftCompany.isEmpty
                    ? AppMessage.quoteIssueCompanyMissing.of(context)
                    : AppMessage.quoteIssueCompany.format(context, {
                        'company': data.draftCompany,
                      }),
              ),
              if (data.draftStyle.isNotEmpty)
                Text(
                  AppMessage.quoteIssueDocumentStyle.format(context, {
                    'style': switch (data.draftStyle) {
                      'CLASSIC' => AppMessage.invoiceStyleClassic.of(context),
                      'MODERN' => AppMessage.invoiceStyleModern.of(context),
                      'MINIMAL' => AppMessage.invoiceStyleMinimal.of(context),
                      _ => AppMessage.invoiceStyle.of(context),
                    },
                  }),
                ),
              if (data.latest != null)
                Text(
                  AppMessage.quoteIssueRevisionHistory.format(context, {
                    'number': data.latest!.number,
                  }),
                ),
              Text(AppMessage.quoteIssueFreezeNotice.of(context)),
              const SizedBox(height: 16),
              for (final line in draft.lines)
                Padding(
                  padding: const EdgeInsets.only(bottom: 12),
                  child: Text(
                    AppMessage.quoteIssueLineSummary.format(context, {
                      'title': line.title,
                      'quantity': localizedDecimalValue(
                        context,
                        taskQuantity(line.quantity),
                      ),
                      'unit': line.kind == 'HOURS'
                          ? AppMessage.estimatedHours.of(context)
                          : AppMessage.quoteUnitsUnit.of(context),
                      'currency': resolvedCurrencySymbol(
                        context,
                        draft.currency,
                      ),
                      'price': localizedDecimalValue(
                        context,
                        money(line.unitPrice, digits),
                      ),
                      'amount': localizedDecimalValue(
                        context,
                        money(
                          taskAmount(line.unitPrice, line.quantity),
                          digits,
                        ),
                      ),
                    }),
                  ),
                ),
              Text(
                AppMessage.invoiceAmountLine.format(context, {
                  'label': AppMessage.invoiceSubtotal.of(context),
                  'amount': localizedMoney(
                    context,
                    draft.currency,
                    total.subtotal,
                    digits,
                  ),
                }),
              ),
              Text(
                AppMessage.invoiceAmountLine.format(context, {
                  'label': AppMessage.invoiceTax.of(context),
                  'amount': localizedMoney(
                    context,
                    draft.currency,
                    total.tax,
                    digits,
                  ),
                }),
              ),
              Text(
                AppMessage.invoiceAmountLine.format(context, {
                  'label': AppMessage.quoteEstimatedTotalLabel.of(context),
                  'amount': localizedMoney(
                    context,
                    draft.currency,
                    total.total,
                    digits,
                  ),
                }),
                style: Theme.of(context).textTheme.titleMedium,
              ),
              Text(
                draft.validUntil == null
                    ? AppMessage.quoteIssueNoExpiry.of(context)
                    : AppMessage.quoteIssueValidUntil.format(context, {
                        'date': businessCalendarDate(
                          context,
                          draft.validUntil!,
                        ),
                      }),
              ),
              if (draft.terms.isNotEmpty)
                Text(
                  AppMessage.quoteIssueTerms.format(context, {
                    'terms': draft.terms,
                  }),
                ),
              if (draft.notes.isNotEmpty)
                Text(
                  AppMessage.quoteIssuePrintedNotes.format(context, {
                    'notes': draft.notes,
                  }),
                ),
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: Text(AppMessage.keepEditing.of(context)),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: Text(AppMessage.confirmReview.of(context)),
          ),
        ],
      ),
    );
    if (mounted && confirmed == true) {
      setState(() => _issueVersion = data.version);
    }
  }

  Future<void> _reviewDecision() async {
    final data = widget.data, revision = widget.data.latest;
    if (revision == null) {
      return;
    }
    if (_note.text.length > 2000 || _note.text.contains('\u0000')) {
      setState(
        () => _noteError = AppMessage.quoteFieldCharacterLimit.format(context, {
          'limit': '2000',
        }),
      );
      return;
    }
    final review = _DecisionReview(
      data.version,
      revision.revision,
      _decision,
      _note.text.trim(),
    );
    // Dismiss the note IME before showing the confirmation. On Android 15,
    // restoring focus when the dialog closes can reopen it over the record
    // action and leave the reviewed decision hidden.
    FocusManager.instance.primaryFocus?.unfocus();
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(
          AppMessage.quoteDecisionReviewQuestion.format(context, {
            'decision': quoteStatusMessage(review.decision).of(context),
            'revision': localizedInteger(context, review.revision),
          }),
        ),
        content: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text('${revision.number} · ${revision.draft.title}'),
              Text(
                localizedMoneyValue(
                  context,
                  revision.draft.currency,
                  revision.total,
                ),
              ),
              Text(
                revision.draft.validUntil == null
                    ? AppMessage.quoteDecisionNoExpiry.of(context)
                    : AppMessage.quoteDecisionValidity.format(context, {
                        'date': businessCalendarDate(
                          context,
                          revision.draft.validUntil!,
                        ),
                      }),
              ),
              if (review.note.isNotEmpty)
                Text(
                  AppMessage.quoteDecisionPrivateNote.format(context, {
                    'note': review.note,
                  }),
                ),
              Text(AppMessage.quoteDecisionRecordNotice.of(context)),
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: Text(AppMessage.cancel.of(context)),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: Text(AppMessage.confirmReview.of(context)),
          ),
        ],
      ),
    );
    if (mounted && confirmed == true) {
      FocusManager.instance.primaryFocus?.unfocus();
      setState(() {
        _decisionReview = review;
        _noteError = null;
      });
    }
  }

  Future<void> _historical(int revision) async {
    final future = ref.read(quoteApiProvider).revision(widget.id, revision);
    await showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(
          AppMessage.quoteRevisionTitle.format(context, {
            'revision': localizedInteger(context, revision),
          }),
        ),
        content: FutureBuilder<QuoteRevision?>(
          future: future,
          builder: (context, snapshot) {
            if (snapshot.hasError) {
              return Text(AppMessage.quoteRevisionReadFailed.of(context));
            }
            if (snapshot.connectionState == ConnectionState.waiting) {
              return const SizedBox(
                height: 80,
                child: Center(child: CircularProgressIndicator()),
              );
            }
            final value = snapshot.data;
            if (value == null) {
              return Text(AppMessage.quoteRevisionUnavailable.of(context));
            }
            return SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('${value.number} · ${value.draft.title}'),
                  Text(
                    localizedMoneyValue(
                      context,
                      value.draft.currency,
                      value.total,
                    ),
                  ),
                  Text(
                    value.decision == null
                        ? AppMessage.quoteNoDecisionRecorded.of(context)
                        : quoteStatusMessage(value.decision!).of(context),
                  ),
                  if (value.decisionNote?.isNotEmpty == true)
                    Text(
                      AppMessage.quotePrivateLocalNote.format(context, {
                        'note': value.decisionNote!,
                      }),
                    ),
                  const SizedBox(height: 12),
                  FilledButton.icon(
                    onPressed: () {
                      Navigator.pop(context);
                      _document(value);
                    },
                    icon: const Icon(Icons.picture_as_pdf_outlined),
                    label: Text(AppMessage.quoteOpenRevisionPdf.of(context)),
                  ),
                  if (value.decision == 'ACCEPTED')
                    OutlinedButton(
                      onPressed: () {
                        Navigator.pop(context);
                        _scope(value);
                      },
                      child: Text(AppMessage.reviewAcceptedScope.of(context)),
                    ),
                  if (value.decision == 'ACCEPTED')
                    OutlinedButton(
                      onPressed: () {
                        Navigator.pop(context);
                        _invoiceQuote(value);
                      },
                      child: Text(AppMessage.invoiceActualWork.of(context)),
                    ),
                ],
              ),
            );
          },
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: Text(AppMessage.close.of(context)),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final data = widget.data,
        latest = widget.data.latest,
        draft = widget.data.draft;
    final linkedJobId = draft != null ? draft.jobId : latest?.draft.jobId;
    final allPlanned =
        latest != null &&
        latest.draft.lines.every(
          (line) => data.linkedJobs.containsKey(line.id),
        );
    final expired =
        latest != null &&
        latest.decision == null &&
        latest.draft.validUntil != null &&
        data.today.isNotEmpty &&
        latest.draft.validUntil!.compareTo(data.today) < 0;
    return PopScope(
      canPop: !_pending,
      child: Scaffold(
        appBar: AppBar(
          title: Text(latest?.number ?? AppMessage.quoteDraft.of(context)),
          actions: [
            IconButton(
              tooltip: AppMessage.quoteDetailRefresh.of(context),
              onPressed: _pending ? null : _refresh,
              icon: const Icon(Icons.refresh),
            ),
            const WorkspaceMenuButton(),
          ],
        ),
        body: ListView(
          padding: EdgeInsets.fromLTRB(
            24,
            16,
            24,
            24 + MediaQuery.paddingOf(context).bottom,
          ),
          children: [
            if (draft == null && latest == null)
              Text(AppMessage.quoteUnavailable.of(context)),
            if (widget.refreshFailed)
              Text(
                AppMessage.quoteDetailRefreshFailed.of(context),
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            if (linkedJobId != null && data.jobName != null)
              DestinationRow(
                icon: Icons.work_outline,
                label: AppMessage.quoteScopeJobLabel.format(context, {
                  'job': data.jobName!,
                }),
                onTap: _pending
                    ? null
                    : () => Navigator.push<void>(
                        context,
                        MaterialPageRoute<void>(
                          builder: (_) => JobScreen(
                            jobId: linkedJobId,
                            jobName: data.jobName!,
                          ),
                        ),
                      ),
              ),
            if (latest != null) ...[
              Text(
                latest.draft.title,
                style: Theme.of(context).textTheme.headlineSmall,
              ),
              Text(
                AppMessage.quoteRevisionStatus.format(context, {
                  'revision': localizedInteger(context, latest.revision),
                  'status': quoteStatusMessage(
                    latest.decision ?? (expired ? 'EXPIRED' : 'ISSUED'),
                  ).of(context),
                }),
              ),
              if (data.today.isNotEmpty)
                Text(
                  AppMessage.quoteStatusAsOf.format(context, {
                    'date': businessCalendarDate(context, data.today),
                    'timezone': data.timezone,
                  }),
                ),
              if (latest.customer.isNotEmpty) Text(latest.customer),
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        AppMessage.quoteEstimatedTotalLabel.of(context),
                        style: Theme.of(context).textTheme.titleMedium,
                      ),
                      Text(
                        localizedMoneyValue(
                          context,
                          latest.draft.currency,
                          latest.total,
                        ),
                        style: Theme.of(context).textTheme.headlineSmall,
                      ),
                      for (final (label, value) in [
                        (AppMessage.invoiceSubtotal, latest.subtotal),
                        (AppMessage.invoiceTax, latest.tax),
                      ])
                        Text(
                          AppMessage.invoiceAmountLine.format(context, {
                            'label': label.of(context),
                            'amount': localizedMoneyValue(
                              context,
                              latest.draft.currency,
                              value,
                            ),
                          }),
                        ),
                      if (latest.draft.validUntil != null)
                        Text(
                          AppMessage.quoteValidUntilCalendar.format(context, {
                            'date': businessCalendarDate(
                              context,
                              latest.draft.validUntil!,
                            ),
                          }),
                        ),
                      Text(AppMessage.quoteEstimateNoPayment.of(context)),
                    ],
                  ),
                ),
              ),
              if (latest.decision != 'ACCEPTED')
                FilledButton.icon(
                  onPressed: _pending ? null : () => _document(latest),
                  icon: const Icon(Icons.picture_as_pdf_outlined),
                  label: Text(AppMessage.quoteOpenIssuedQuote.of(context)),
                ),
              if (latest.decision == null || latest.decision == 'ACCEPTED')
                FilledButton.tonalIcon(
                  onPressed: !_eligible
                      ? null
                      : () async {
                          await Navigator.push<void>(
                            context,
                            MaterialPageRoute<void>(
                              builder: (_) => QuoteConversionScreen(
                                quoteId: widget.id,
                                revision: latest.revision,
                              ),
                            ),
                          );
                          if (mounted) _refresh();
                        },
                  icon: const Icon(Icons.work_outline),
                  label: Text(
                    (latest.decision == 'ACCEPTED'
                            ? (allPlanned
                                  ? (data.linkedJobs.values.toSet().length == 1
                                        ? AppMessage.quoteScopeOpenExistingJob
                                        : AppMessage.quoteInvoiceChooseJob)
                                  : AppMessage.quoteCreateJob)
                            : latest.draft.jobId == null
                            ? AppMessage.quoteAcceptAndCreateJob
                            : AppMessage.quoteAcceptAndLinkJob)
                        .of(context),
                  ),
                ),
              if (latest.decision == 'ACCEPTED') ...[
                DestinationRow(
                  icon: Icons.picture_as_pdf_outlined,
                  label: AppMessage.quoteOpenIssuedQuote.of(context),
                  onTap: _pending ? null : () => _document(latest),
                ),
                DestinationRow(
                  icon: Icons.playlist_add_check,
                  label: AppMessage.reviewAcceptedScope.of(context),
                  onTap: _eligible ? () => _scope(latest) : null,
                ),
                DestinationRow(
                  icon: Icons.receipt_long_outlined,
                  label: AppMessage.invoiceActualWork.of(context),
                  onTap: _eligible ? () => _invoiceQuote(latest) : null,
                ),
              ],
              DestinationRow(
                icon: Icons.receipt_long,
                onTap: _pending
                    ? null
                    : () => Navigator.push<void>(
                        context,
                        MaterialPageRoute<void>(
                          builder: (_) =>
                              QuoteRelatedInvoicesScreen(quoteId: widget.id),
                        ),
                      ),
                label: AppMessage.quoteRelatedInvoices.of(context),
              ),
            ],
            const SizedBox(height: 16),
            if (draft != null || latest != null)
              OutlinedButton.icon(
                onPressed: _eligible ? _edit : null,
                icon: const Icon(Icons.edit_outlined),
                label: Text(
                  draft != null
                      ? AppMessage.quoteEditDraft.of(context)
                      : AppMessage.quoteCreateRevisedDraft.of(context),
                ),
              ),
            if (draft != null || _pendingKind == 'issue')
              Card(
                key: ValueKey('quote-issue-card/${widget.id}'),
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(
                        AppMessage.quoteEditableDraft.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      Text(
                        draft?.title ??
                            AppMessage.quoteIssuePending.of(context),
                      ),
                      Text(AppMessage.quoteIssueReviewGuidance.of(context)),
                      const SizedBox(height: 12),
                      OutlinedButton(
                        onPressed:
                            _eligible &&
                                draft != null &&
                                data.draftDigits != null
                            ? _reviewIssue
                            : null,
                        child: Text(AppMessage.quoteReviewIssue.of(context)),
                      ),
                      BusinessCommand(
                        key: ValueKey('issue/${widget.id}'),
                        label: latest == null
                            ? AppMessage.quoteIssueNow.of(context)
                            : AppMessage.quoteIssueNextRevision.of(context),
                        enabled:
                            _eligible &&
                            draft != null &&
                            _issueVersion == data.version,
                        onPendingChanged: (value) => setState(
                          () => _pendingKind = value ? 'issue' : null,
                        ),
                        create: () {
                          final version = _issueVersion;
                          if (version == null ||
                              version != data.version ||
                              draft == null) {
                            throw FormatException(
                              AppMessage.quoteReviewDraftBeforeIssue.of(
                                context,
                              ),
                            );
                          }
                          final id = newBusinessId(),
                              api = ref.read(quoteApiProvider),
                              quoteId = widget.id,
                              languageTag = Localizations.localeOf(context)
                                  .toLanguageTag();
                          return () => api.issue(
                            id,
                            version,
                            quoteId,
                            languageTag: languageTag,
                          );
                        },
                        onCommitted: _refresh,
                      ),
                    ],
                  ),
                ),
              ),
            if (latest != null)
              Card(
                key: ValueKey('quote-decision-card/${widget.id}'),
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(
                        AppMessage.quoteAcceptanceRecordTitle.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      if (latest.decision != null &&
                          _pendingKind != 'decision') ...[
                        Text(quoteStatusMessage(latest.decision!).of(context)),
                        if (latest.decisionNote?.isNotEmpty == true)
                          Text(latest.decisionNote!),
                        Text(
                          AppMessage.quoteDecisionRetainedNotice.of(context),
                        ),
                      ] else ...[
                        Text(AppMessage.quoteDecisionPrivacyNotice.of(context)),
                        const SizedBox(height: 12),
                        DropdownButtonFormField<String>(
                          initialValue: _decision,
                          decoration: InputDecoration(
                            labelText: AppMessage.quoteDecisionLabel.of(
                              context,
                            ),
                          ),
                          items: [
                            DropdownMenuItem(
                              value: 'ACCEPTED',
                              child: Text(
                                AppMessage.quoteStatusAccepted.of(context),
                              ),
                            ),
                            DropdownMenuItem(
                              value: 'DECLINED',
                              child: Text(
                                AppMessage.quoteStatusDeclined.of(context),
                              ),
                            ),
                          ],
                          onChanged: !_eligible
                              ? null
                              : (value) {
                                  if (value != null) {
                                    setState(() {
                                      _decision = value;
                                      _decisionReview = null;
                                    });
                                  }
                                },
                        ),
                        const SizedBox(height: 12),
                        Semantics(
                          identifier: 'quote-decision-note',
                          child: TextFormField(
                            controller: _note,
                            enabled: _eligible,
                            minLines: 2,
                            maxLines: 5,
                            maxLength: 2000,
                            maxLengthEnforcement: MaxLengthEnforcement.none,
                            decoration: InputDecoration(
                              labelText: AppMessage.quotePrivateDecisionLabel
                                  .of(context),
                              helperText: AppMessage.quotePrivateDecisionHelp
                                  .of(context),
                              errorText: _noteError,
                            ),
                            onChanged: (_) => setState(() {
                              _decisionReview = null;
                              _noteError = null;
                            }),
                          ),
                        ),
                        OutlinedButton(
                          onPressed: _eligible && latest.decision == null
                              ? _reviewDecision
                              : null,
                          child: Text(
                            AppMessage.quoteReviewCustomerDecision.of(context),
                          ),
                        ),
                        BusinessCommand(
                          key: ValueKey('decision/${widget.id}'),
                          label: AppMessage.quoteRecordReviewedDecision.of(
                            context,
                          ),
                          enabled:
                              _eligible &&
                              latest.decision == null &&
                              _decisionReview?.version == data.version,
                          onPendingChanged: (value) => setState(
                            () => _pendingKind = value ? 'decision' : null,
                          ),
                          create: () {
                            final review = _decisionReview;
                            if (review == null ||
                                review.version != data.version ||
                                review.revision != latest.revision) {
                              throw FormatException(
                                AppMessage.quoteReviewCurrentDecisionRequired
                                    .of(context),
                              );
                            }
                            final id = newBusinessId(),
                                api = ref.read(quoteApiProvider),
                                quoteId = widget.id;
                            return () => api.decide(
                              id,
                              review.version,
                              quoteId,
                              review.revision,
                              review.decision,
                              review.note,
                            );
                          },
                          onCommitted: _refresh,
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            if (latest != null) ...[
              const SizedBox(height: 20),
              Text(
                AppMessage.quoteRevisionHistoryTitle.of(context),
                style: Theme.of(context).textTheme.titleLarge,
              ),
              FutureBuilder<_HistoryPage>(
                future: _history,
                builder: (context, snapshot) {
                  if (snapshot.hasError) {
                    return TextButton(
                      onPressed: () => setState(() {
                        _history = _readHistory();
                      }),
                      child: Text(
                        AppMessage.quoteRetryRevisionHistory.of(context),
                      ),
                    );
                  }
                  final entries =
                      snapshot.data?.entries ?? const <QuoteHistoryEntry>[];
                  return Column(
                    children: [
                      if (snapshot.connectionState == ConnectionState.waiting)
                        const LinearProgressIndicator(),
                      for (final entry in entries)
                        QuoteHistoryTile(
                          entry: entry,
                          onTap: _pending
                              ? null
                              : () => _historical(entry.revision),
                        ),
                      if (snapshot.data?.more == true)
                        TextButton(
                          onPressed:
                              _pending ||
                                  snapshot.connectionState ==
                                      ConnectionState.waiting
                              ? null
                              : () {
                                  final previous = _history,
                                      before = entries.last.revision,
                                      api = ref.read(quoteApiProvider),
                                      id = widget.id;
                                  setState(
                                    () =>
                                        _history = previous.then((value) async {
                                          final older = await api.history(
                                            id,
                                            before: before,
                                          );
                                          return _HistoryPage([
                                            ...value.entries,
                                            ...older,
                                          ], older.length == 20);
                                        }),
                                  );
                                },
                          child: Text(
                            AppMessage.quoteLoadOlderRevisions.of(context),
                          ),
                        ),
                    ],
                  );
                },
              ),
            ],
          ],
        ),
      ),
    );
  }
}
