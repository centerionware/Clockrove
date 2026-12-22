import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import '../tracking/history_api.dart';
import 'business_api.dart';
import 'currency_catalog.dart';
import 'business_command.dart';
import 'payment_api.dart';
import '../navigation/workspace_menu_button.dart';

class InvoicePaymentEditor extends ConsumerWidget {
  const InvoicePaymentEditor({
    super.key,
    required this.invoiceId,
    this.settle = false,
    this.reversal,
  });
  final String invoiceId;
  final bool settle;
  final InvoicePayment? reversal;
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final result = ref.watch(invoicePaymentsProvider(invoiceId));
    return result.when(
      skipLoadingOnReload: true,
      skipError: true,
      loading: () => Scaffold(
        appBar: AppBar(
          title: Text(AppMessage.paymentTitle.of(context)),
          actions: const [WorkspaceMenuButton()],
        ),
        body: const Center(child: CircularProgressIndicator()),
      ),
      error: (_, _) => Scaffold(
        appBar: AppBar(
          title: Text(AppMessage.paymentTitle.of(context)),
          actions: const [WorkspaceMenuButton()],
        ),
        body: Center(
          child: TextButton(
            onPressed: () => ref.invalidate(invoicePaymentsProvider(invoiceId)),
            child: Text(AppMessage.retryInvoiceBalance.of(context)),
          ),
        ),
      ),
      data: (data) => _PaymentForm(
        key: ValueKey('$invoiceId/${reversal?.id}/$settle'),
        data: data,
        settle: settle,
        reversal: reversal,
        refreshFailed: result.hasError,
      ),
    );
  }
}

class _PaymentForm extends ConsumerStatefulWidget {
  const _PaymentForm({
    super.key,
    required this.data,
    required this.settle,
    required this.reversal,
    required this.refreshFailed,
  });
  final InvoicePayments data;
  final bool settle, refreshFailed;
  final InvoicePayment? reversal;
  @override
  ConsumerState<_PaymentForm> createState() => _PaymentFormState();
}

class _PaymentFormState extends ConsumerState<_PaymentForm> {
  late final _amount = TextEditingController(
    text: widget.settle ? money(widget.data.due, widget.data.digits) : '',
  );
  final _method = TextEditingController(),
      _reference = TextEditingController(),
      _note = TextEditingController();
  late final _zone = TextEditingController(text: widget.data.timezone);
  late String _local = widget.data.localNow;
  late HistoryTimeChoice? _received = HistoryTimeChoice(
    widget.data.now,
    widget.data.nowOffsetSeconds,
    widget.data.nowLabel,
  );
  String? _amountError, _timeError, _noteError, _token;
  bool _pending = false, _resolving = false;
  bool get _locked => _pending || _resolving;
  bool get _correction => widget.reversal != null;
  @override
  void dispose() {
    for (final controller in [_amount, _method, _reference, _note, _zone]) {
      controller.dispose();
    }
    super.dispose();
  }

  Future<void> _resolve(String local) async {
    if (_locked) return;
    final timezone = _zone.text.trim();
    setState(() {
      _resolving = true;
      _received = null;
      _timeError = null;
      _local = local;
    });
    try {
      final choices = await ref
          .read(historyApiProvider)
          .resolve(local, timezone);
      if (!mounted) return;
      HistoryTimeChoice? selected;
      if (choices.length == 1) {
        selected = choices.single;
      } else if (choices.length > 1) {
        selected = await showDialog<HistoryTimeChoice>(
          context: context,
          builder: (context) => SimpleDialog(
            title: Text(AppMessage.chooseUtcOffset.of(context)),
            children: [
              for (final choice in choices)
                SimpleDialogOption(
                  onPressed: () => Navigator.pop(context, choice),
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
    if (_locked) return;
    final seed = DateTime.parse(_local);
    final date = await showDatePicker(
      context: context,
      initialDate: DateTime.utc(seed.year, seed.month, seed.day),
      firstDate: DateTime.utc(1),
      lastDate: DateTime.utc(9999, 12, 31),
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

  Widget _field(
    TextEditingController controller,
    String label,
    int max, {
    int lines = 1,
  }) => Padding(
    padding: const EdgeInsets.only(bottom: 16),
    child: TextField(
      controller: controller,
      enabled: !_locked,
      maxLength: max,
      minLines: lines,
      maxLines: lines + 2,
      decoration: InputDecoration(labelText: label),
    ),
  );
  @override
  Widget build(BuildContext context) {
    final data = widget.data;
    final currentPayment = widget.reversal == null
        ? null
        : data.payments.where((p) => p.id == widget.reversal!.id).firstOrNull;
    final available = _correction
        ? currentPayment != null &&
              currentPayment.reversalId == null &&
              currentPayment.allocatedInvoiceId == data.invoiceId &&
              data.status != 'VOID'
        : data.due != '0';
    final calendar = DateTime.parse(_local);
    final localizations = MaterialLocalizations.of(context);
    final dateLabel =
        '${localizations.formatMediumDate(calendar)} · ${localizations.formatTimeOfDay(TimeOfDay(hour: calendar.hour, minute: calendar.minute))}';
    final command = BusinessCommand(
      key: const ValueKey('invoice-payment-command'),
      label:
          (_correction
                  ? AppMessage.confirmPaymentReversal
                  : AppMessage.confirmPayment)
              .of(context),
      enabled: !_locked && !widget.refreshFailed && available,
      onPendingChanged: (value) {
        if (mounted) setState(() => _pending = value);
      },
      create: () {
        String? minor;
        if (!_correction) {
          try {
            try {
              minor = parsePaymentMoney(_amount.text, data.digits);
            } on FormatException {
              throw FormatException(
                AppMessage.paymentAmountFormat.format(context, {
                  'digits': MaterialLocalizations.of(context)
                      .formatDecimal(data.digits),
                }),
              );
            }
            if (minor == null || BigInt.parse(minor) <= BigInt.zero) {
              throw FormatException(
                AppMessage.paymentPositiveAmount.of(context),
              );
            }
            if (BigInt.parse(minor) > BigInt.parse(data.due)) {
              throw FormatException(AppMessage.paymentAboveBalance.of(context));
            }
            setState(() => _amountError = null);
          } on FormatException catch (error) {
            setState(() => _amountError = error.message);
            rethrow;
          }
        }
        final received = _received;
        if (received == null) {
          setState(
            () => _timeError = AppMessage.paymentConfirmFullDate.of(context),
          );
          throw FormatException(
            AppMessage.paymentConfirmHighlightedDate.of(context),
          );
        }
        if (_correction && _note.text.trim().length < 10) {
          setState(
            () =>
                _noteError = AppMessage.paymentCorrectionMinLength.of(context),
          );
          throw FormatException(
            AppMessage.paymentExplainCorrection.of(context),
          );
        }
        final commandId = newBusinessId(),
            token = newBusinessId(),
            version = data.version;
        _token = token;
        final api = ref.read(paymentApiProvider);
        if (_correction) {
          final draft = PaymentReversal(
            token,
            data.invoiceId,
            widget.reversal!.id,
            received.instant,
            _zone.text.trim(),
            _note.text,
          );
          return () => api.reverse(commandId, version, draft);
        }
        final draft = PaymentDraft(
          token,
          data.invoiceId,
          minor!,
          data.currency,
          received.instant,
          _zone.text.trim(),
          _method.text,
          _reference.text,
          _note.text,
        );
        return () => api.record(commandId, version, draft);
      },
      onCommitted: () {
        ref.invalidate(invoicePaymentsProvider(data.invoiceId));
        Navigator.pop(
          context,
          '${_correction ? 'correction' : 'receipt'}-$_token',
        );
      },
    );
    return PopScope(
      canPop: !_pending,
      child: Scaffold(
        appBar: AppBar(
          title: Text(
            _correction
                ? AppMessage.correctInvoicePayment.of(context)
                : widget.settle
                ? AppMessage.markInvoicePaid.of(context)
                : AppMessage.recordInvoicePayment.of(context),
          ),
          actions: [
            IconButton(
              tooltip: AppMessage.refreshInvoiceBalance.of(context),
              onPressed: _pending
                  ? null
                  : () =>
                        ref.invalidate(invoicePaymentsProvider(data.invoiceId)),
              icon: const Icon(Icons.refresh),
            ),
            const WorkspaceMenuButton(),
          ],
        ),
        body: ListView(
          padding: EdgeInsets.fromLTRB(
            24,
            24,
            24,
            24 + MediaQuery.paddingOf(context).bottom,
          ),
          children: [
            Text(data.number, style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 8),
            Text(
              AppMessage.invoiceBalanceDueWithAmount.format(context, {
                'currency': resolvedCurrencySymbol(context, data.currency),
                'amount': localizedDecimalValue(
                  context,
                  money(data.due, data.digits),
                ),
              }),
            ),
            const SizedBox(height: 24),
            if (_correction) ...[
              Text(
                AppMessage.paymentReverseAmount.format(context, {
                  'currency': resolvedCurrencySymbol(context, data.currency),
                  'amount': localizedDecimalValue(
                    context,
                    money(widget.reversal!.amount, data.digits),
                  ),
                }),
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 8),
              Text(AppMessage.paymentReversalReceiptHelp.of(context)),
            ] else ...[
              Text(AppMessage.paymentReceivedHelp.of(context)),
              const SizedBox(height: 16),
              Semantics(
                identifier: 'invoice-payment-amount',
                child: TextField(
                  controller: _amount,
                  enabled: !_locked,
                  maxLength: 4101,
                  maxLengthEnforcement: MaxLengthEnforcement.none,
                  keyboardType: const TextInputType.numberWithOptions(
                    decimal: true,
                  ),
                  autocorrect: false,
                  enableSuggestions: false,
                  decoration: InputDecoration(
                    labelText: AppMessage.paymentAmountField.format(context, {
                      'currency': localizedCurrencyName(context, data.currency),
                    }),
                    errorText: _amountError,
                    errorMaxLines: 4,
                  ),
                  onChanged: (_) {
                    if (_amountError != null) {
                      setState(() => _amountError = null);
                    }
                  },
                ),
              ),
              _field(_method, AppMessage.paymentMethodField.of(context), 80),
              _field(
                _reference,
                AppMessage.paymentReferenceField.of(context),
                240,
              ),
            ],
            const SizedBox(height: 20),
            ListTile(
              contentPadding: EdgeInsets.zero,
              leading: const Icon(Icons.calendar_month_outlined),
              title: Text(
                (_correction
                        ? AppMessage.paymentCorrectionEffective
                        : AppMessage.paymentReceivedOn)
                    .of(context),
              ),
              subtitle: Text(dateLabel),
              trailing: IconButton(
                tooltip: AppMessage.changePaymentDateTime.of(context),
                onPressed: _locked ? null : _pick,
                icon: const Icon(Icons.edit_calendar_outlined),
              ),
            ),
            TextField(
              controller: _zone,
              enabled: !_locked,
              maxLength: 120,
              autocorrect: false,
              decoration: InputDecoration(
                labelText: AppMessage.timezoneField.of(context),
                helperText: AppMessage.timezoneFieldHelp.of(context),
                errorText: _timeError,
                errorMaxLines: 4,
              ),
              onChanged: (_) => setState(() {
                _received = null;
                _timeError = null;
              }),
            ),
            if (_received == null)
              TextButton.icon(
                onPressed: _locked ? null : () => _resolve(_local),
                icon: const Icon(Icons.check),
                label: Text(AppMessage.confirmPaymentDateTime.of(context)),
              ),
            if (_resolving) const LinearProgressIndicator(),
            const SizedBox(height: 20),
            Semantics(
              identifier: 'invoice-payment-note',
              child: TextField(
                controller: _note,
                enabled: !_locked,
                minLines: 2,
                maxLines: 5,
                maxLength: 4000,
                decoration: InputDecoration(
                  labelText: _correction
                      ? AppMessage.paymentCorrectionReason.of(context)
                      : AppMessage.paymentInternalNote.of(context),
                  helperText: AppMessage.paymentInternalNoteHelp.of(context),
                  helperMaxLines: 2,
                  errorText: _noteError,
                ),
                onChanged: (_) {
                  if (_noteError != null) setState(() => _noteError = null);
                },
              ),
            ),
            const SizedBox(height: 20),
            Text(AppMessage.paymentConfirmReceiptHelp.of(context)),
            const SizedBox(height: 12),
            if (widget.refreshFailed)
              Text(AppMessage.paymentBalanceRefreshFailed.of(context)),
            if (!available) Text(AppMessage.paymentBalanceChanged.of(context)),
            KeyedSubtree(
              key: const ValueKey('invoice-payment-submit'),
              child: _correction
                  ? Theme(
                      data: Theme.of(context).copyWith(
                        colorScheme: Theme.of(context).colorScheme.copyWith(
                          primary: Theme.of(context).colorScheme.error,
                          onPrimary: Theme.of(context).colorScheme.onError,
                        ),
                      ),
                      child: command,
                    )
                  : command,
            ),
          ],
        ),
      ),
    );
  }
}
