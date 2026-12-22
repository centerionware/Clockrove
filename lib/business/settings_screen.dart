import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../navigation/discard_draft.dart';
import '../navigation/workspace_menu_button.dart';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'business_api.dart';
import 'business_command.dart';
import 'currency_catalog.dart';
import 'settings_api.dart';
import 'logo_controls.dart';
import 'email_template.dart';
import 'tax_rate.dart';
import 'settings_validation_messages.dart';
import 'invoice_style_preview_screen.dart';
import 'invoice_billing_policy.dart';
import 'billing_mode.dart';
import '../help/help_screen.dart';
import '../navigation/destination_row.dart';
import '../l10n/app_localizations.dart';
import '../l10n/language_setting.dart';
import '../maps/map_provider_settings_screen.dart';
import '../backup/auto_backup_settings.dart';
import '../backup/backup_export_screen.dart';
import '../backup/backup_restore_screen.dart';
import '../tracking/timer_providers.dart';

export 'customer_screens.dart' show CustomerEditor, CustomersScreen;

enum _SettingsGroup {
  language(Icons.translate, AppMessage.language),
  business(Icons.receipt_long, AppMessage.settingsBusiness),
  location(Icons.location_on_outlined, AppMessage.settingsLocation),
  backup(Icons.backup_outlined, AppMessage.backupAndRestore);

  const _SettingsGroup(this.icon, this.label);
  final IconData icon;
  final AppMessage label;
}

class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});
  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(AppMessage.settings.of(context)),
      actions: const [HelpButton(), WorkspaceMenuButton()],
    ),
    body: ListView(
      children: [
        for (final group in _SettingsGroup.values)
          DestinationRow(
            icon: group.icon,
            label: group.label.of(context),
            onTap: () => Navigator.push(
              context,
              MaterialPageRoute<void>(
                builder: (_) => _SettingsPage(group: group),
              ),
            ),
          ),
      ],
    ),
  );
}

class _SettingsPage extends ConsumerWidget {
  const _SettingsPage({required this.group});
  final _SettingsGroup group;

  @override
  Widget build(BuildContext context, WidgetRef ref) => Scaffold(
    appBar: AppBar(
      title: Text(group.label.of(context)),
      actions: const [WorkspaceMenuButton()],
    ),
    body: switch (group) {
      _SettingsGroup.language => ListView(
        padding: const EdgeInsets.all(16),
        children: const [LanguageSetting()],
      ),
      _SettingsGroup.backup => const _BackupSettings(),
      _ =>
        ref
            .watch(businessSettingsProvider)
            .when(
              skipLoadingOnReload: true,
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (_, _) => Center(
                child: FilledButton(
                  onPressed: () => ref.invalidate(businessSettingsProvider),
                  child: Text(AppMessage.retrySettings.of(context)),
                ),
              ),
              data: (data) =>
                  _CompanyForm(initial: data.settings, group: group),
            ),
    },
  );
}

class _CompanyForm extends ConsumerStatefulWidget {
  const _CompanyForm({required this.initial, required this.group});
  final _SettingsGroup group;
  final CompanySettings initial;
  @override
  ConsumerState<_CompanyForm> createState() => _CompanyFormState();
}

class _CompanyFormState extends ConsumerState<_CompanyForm> {
  bool _logoBusy = false;
  bool _dirty = false, _pending = false, _confirming = false;
  late final CompanySettings _loaded;

  @override
  void initState() {
    super.initState();
    _loaded = widget.initial;
  }

  void _edited() {
    if (!_dirty) setState(() => _dirty = true);
  }

  AppMessage? _subjectError, _bodyError;
  final _fieldFocus = <TextEditingController, FocusNode>{};
  String? _rateError;

  String? _taxError,
      _receivablesError,
      _minimumHoursErrorText,
      _minimumTaskFeeError;
  late final _tax = TextEditingController(
    text: taxPercent(widget.initial.defaultTaxUnits),
  );
  late final _rate = TextEditingController(
    text: money(widget.initial.defaultHourlyMinor, widget.initial.digits),
  );
  late final _minimumHours = TextEditingController(
    text: widget.initial.minimumBillableHours,
  );
  late final _minimumTaskFee = TextEditingController(
    text: money(widget.initial.minimumTaskFeeMinor, widget.initial.digits),
  );
  late final _name = TextEditingController(text: widget.initial.companyName);
  late final _email = TextEditingController(text: widget.initial.companyEmail);
  late final _receivables = TextEditingController(
    text: widget.initial.receivablesEmail,
  );
  late final _phone = TextEditingController(text: widget.initial.companyPhone);
  late final _address = TextEditingController(
    text: widget.initial.companyAddress,
  );
  late final _website = TextEditingController(
    text: widget.initial.companyWebsite,
  );
  late final _header = TextEditingController(
    text: widget.initial.invoiceHeader,
  );
  late final _footer = TextEditingController(
    text: widget.initial.invoiceFooter,
  );
  final _subject = TextEditingController();
  final _body = TextEditingController();
  String? _displayedDefaultSubject;
  String? _displayedDefaultBody;
  late String _currency = widget.initial.currency,
      _style = widget.initial.invoiceStyle;
  late final Map<String, String> _currencySymbols = Map.of(
    widget.initial.currencySymbols,
  );
  late String _hourlyBillingMode = widget.initial.hourlyBillingMode;
  late String _defaultBillingMode = widget.initial.defaultBillingMode;
  late int _digits = widget.initial.digits;
  late bool _defaultLocationRecording = widget.initial.defaultLocationRecording;
  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final subjectDefault = AppMessage.invoiceEmailDefaultSubject.of(context);
    final bodyDefault = AppMessage.invoiceEmailDefaultBody.of(context);
    if (_displayedDefaultSubject == null) {
      _subject.text =
          widget.initial.emailSubject ==
              AppMessage.invoiceEmailDefaultSubject.english
          ? subjectDefault
          : widget.initial.emailSubject;
      _body.text =
          widget.initial.emailBody == AppMessage.invoiceEmailDefaultBody.english
          ? bodyDefault
          : widget.initial.emailBody;
    } else {
      if (_subject.text == _displayedDefaultSubject &&
          _displayedDefaultSubject != subjectDefault) {
        _subject.text = subjectDefault;
      }
      if (_body.text == _displayedDefaultBody &&
          _displayedDefaultBody != bodyDefault) {
        _body.text = bodyDefault;
      }
    }
    _displayedDefaultSubject = subjectDefault;
    _displayedDefaultBody = bodyDefault;
  }

  @override
  void dispose() {
    for (final focus in _fieldFocus.values) {
      focus.dispose();
    }
    for (final c in [
      _rate,
      _minimumHours,
      _minimumTaskFee,
      _tax,
      _name,
      _email,
      _receivables,
      _phone,
      _address,
      _website,
      _header,
      _footer,
      _subject,
      _body,
    ]) {
      c.dispose();
    }
    super.dispose();
  }

  Widget _field(
    TextEditingController c,
    String label, {
    int lines = 1,
    int length = 4000,
    String? error,
    ValueChanged<String>? onChanged,
    bool email = false,
  }) => Padding(
    padding: const EdgeInsets.only(bottom: 16),
    child: TextField(
      controller: c,
      focusNode: _fieldFocus.putIfAbsent(c, FocusNode.new),
      keyboardType: email ? TextInputType.emailAddress : null,
      autocorrect: !email,
      enableSuggestions: !email,
      decoration: InputDecoration(
        labelText: label,
        errorText: error,
        errorMaxLines: 4,
      ),
      onChanged: (value) {
        _edited();
        onChanged?.call(value);
      },
      minLines: lines,
      maxLines: lines == 1 ? 1 : lines + 4,
      maxLength: length,
    ),
  );
  void _templateChanged(String _) {
    if (_subjectError != null || _bodyError != null) {
      setState(() {
        _subjectError = emailTemplateError(_subject.text, subject: true);
        _bodyError = emailTemplateError(_body.text, subject: false);
      });
    }
  }

  String? _taskFeeError() {
    if (_minimumTaskFee.text.trim().isEmpty) return null;
    try {
      parseMoney(_minimumTaskFee.text, _digits);
      return null;
    } on FormatException {
      return AppMessage.validationTaskFee.format(context, {
        'currency': localizedCurrencyName(context, _currency),
      });
    }
  }

  bool _sameSettings(CompanySettings other) {
    final left = {..._loaded.encode(), 'currencySymbols': null};
    final right = {...other.encode(), 'currencySymbols': null};
    return mapEquals(left, right) &&
        mapEquals(_loaded.currencySymbols, other.currencySymbols);
  }

  String? _hourlyRateError() {
    try {
      parseMoney(_rate.text, _digits);
      return null;
    } on FormatException catch (e) {
      return localizedBusinessFormatError(context, e);
    }
  }

  void _validateDraft() {
    final rate = _hourlyRateError();
    final subject = emailTemplateError(_subject.text, subject: true);
    final body = emailTemplateError(_body.text, subject: false);
    final tax = settingsTaxInputError(context, _tax.text);
    final receivables = settingsReceivablesInputError(
      context,
      _receivables.text,
    );
    final minimumHours = settingsHoursInputError(context, _minimumHours.text);
    final minimumTaskFee = _taskFeeError();
    setState(() {
      _rateError = rate;
      _subjectError = subject;
      _bodyError = body;
      _taxError = tax;
      _receivablesError = receivables;
      _minimumHoursErrorText = minimumHours;
      _minimumTaskFeeError = minimumTaskFee;
    });
    final errors = {
      _rate: rate,
      _minimumHours: minimumHours,
      _minimumTaskFee: minimumTaskFee,
      _tax: tax,
      _receivables: receivables,
      _subject: subject?.of(context),
      _body: body?.of(context),
    };
    for (final entry in errors.entries) {
      if (entry.value == null) continue;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _fieldFocus[entry.key]?.requestFocus();
      });
      break;
    }
    if (rate != null) throw FormatException(rate);
    if (subject != null || body != null) {
      throw FormatException(AppMessage.invoiceEmailFixTemplates.of(context));
    }
    if (tax != null) throw FormatException(tax);
    if (receivables != null) throw FormatException(receivables);
    if (minimumHours != null) throw FormatException(minimumHours);
    if (minimumTaskFee != null) throw FormatException(minimumTaskFee);
  }

  @override
  Widget build(BuildContext context) {
    final current = ref.watch(businessSettingsProvider).value;
    final locationOnly = widget.group == _SettingsGroup.location;
    final logo = locationOnly ? null : ref.watch(logoProvider).value;
    final currencies = <String, int>{
      for (final currency in currencyDefinitions)
        currency.code: currency.digits,
      if (!isSupportedCurrency(widget.initial.currency))
        widget.initial.currency: widget.initial.digits,
    };
    final symbolOverride = _currencySymbols[_currency];
    final symbolOptions = currencySymbolOptions(context);
    final symbolOptionValues = symbolOptions
        .map((option) => option.symbol)
        .toSet();
    final automaticSymbol = localizedCurrencySymbol(context, _currency);
    return PopScope(
      canPop: !_dirty && !_pending && !_logoBusy,
      onPopInvokedWithResult: (popped, _) async {
        if (popped || _pending || _logoBusy || _confirming) return;
        _confirming = true;
        final discard = await confirmDiscardDraft(context);
        _confirming = false;
        if (discard == true && context.mounted) Navigator.pop(context);
      },
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            ExcludeFocus(
              excluding: _pending,
              child: AbsorbPointer(
                absorbing: _pending,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (locationOnly) ...[
                      SwitchListTile(
                        contentPadding: EdgeInsets.zero,
                        title: Text(AppMessage.recordWorkLocations.of(context)),
                        subtitle: Text(
                          AppMessage.locationRecordingDefaultHelp.of(context),
                        ),
                        value: _defaultLocationRecording,
                        onChanged: (value) => setState(() {
                          _dirty = true;
                          _defaultLocationRecording = value;
                        }),
                      ),
                      Align(
                        alignment: Alignment.centerLeft,
                        child: OutlinedButton.icon(
                          key: const ValueKey('open-map-provider-settings'),
                          onPressed: () => Navigator.push<void>(
                            context,
                            MaterialPageRoute<void>(
                              builder: (_) => const MapProviderSettingsScreen(),
                            ),
                          ),
                          icon: const Icon(Icons.map_outlined),
                          label: Text(
                            AppMessage.mapProviderSettings.of(context),
                          ),
                        ),
                      ),
                      const SizedBox(height: 20),
                    ] else ...[
                      Text(
                        AppMessage.billingDefaults.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      const SizedBox(height: 16),
                      DropdownButtonFormField<String>(
                        isExpanded: true,
                        itemHeight: null,
                        initialValue: _currency,
                        decoration: InputDecoration(
                          labelText: AppMessage.currencyForNewJobs.of(context),
                        ),
                        items: [
                          for (final c in currencies.keys)
                            DropdownMenuItem(
                              value: c,
                              child: Text(currencyOptionLabel(context, c)),
                            ),
                        ],
                        onChanged: (v) {
                          if (v != null && v != _currency) {
                            setState(() {
                              _dirty = true;
                              _currency = v;
                              _digits = currencies[v]!;
                              _rate.clear();
                              _minimumTaskFee.clear();
                            });
                          }
                        },
                      ),
                      Padding(
                        padding: const EdgeInsets.only(left: 16, top: 12),
                        child: Semantics(
                          identifier: 'currency-symbol',
                          child: DropdownButtonFormField<String>(
                            key: ValueKey(
                              'currency-symbol/$_currency/${symbolOverride ?? ''}',
                            ),
                            isExpanded: true,
                            itemHeight: null,
                            initialValue: symbolOverride ?? '',
                            decoration: InputDecoration(
                              labelText: AppMessage.currencySymbol.of(context),
                              helperText: AppMessage.currencySymbolHelp.of(
                                context,
                              ),
                              helperMaxLines: 3,
                            ),
                            items: [
                              DropdownMenuItem(
                                value: '',
                                child: Text(
                                  '${AppMessage.currencySymbolAutomatic.of(context)} ($automaticSymbol)',
                                ),
                              ),
                              if (symbolOverride != null &&
                                  symbolOverride.isNotEmpty &&
                                  !symbolOptionValues.contains(symbolOverride))
                                DropdownMenuItem(
                                  value: symbolOverride,
                                  child: Text(symbolOverride),
                                ),
                              for (final option in symbolOptions)
                                DropdownMenuItem(
                                  value: option.symbol,
                                  child: Text(
                                    '${option.symbol} — ${option.name} (${option.code})',
                                  ),
                                ),
                            ],
                            onChanged: (v) {
                              if (v == null) return;
                              setState(() {
                                _dirty = true;
                                if (v.isEmpty) {
                                  _currencySymbols.remove(_currency);
                                } else {
                                  _currencySymbols[_currency] = v;
                                }
                              });
                            },
                          ),
                        ),
                      ),
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 12),
                        child: Text(
                          AppMessage.settingsCurrencyChangeHelp.of(context),
                        ),
                      ),
                      Semantics(
                        identifier: 'default-billing-mode',
                        child: DropdownButtonFormField<String>(
                          isExpanded: true,
                          itemHeight: null,
                          initialValue: _defaultBillingMode,
                          decoration: InputDecoration(
                            labelText: AppMessage.defaultBillingMode.of(
                              context,
                            ),
                            helperText: AppMessage.defaultBillingModeHelp.of(
                              context,
                            ),
                            helperMaxLines: 3,
                          ),
                          items: [
                            for (final mode in [
                              hourlyBillingMode,
                              taskBillingMode,
                              combinedBillingMode,
                            ])
                              DropdownMenuItem(
                                value: mode,
                                child: Text(billingModeLabel(mode).of(context)),
                              ),
                          ],
                          onChanged: (value) {
                            if (value != null) {
                              setState(() {
                                _dirty = true;
                                _defaultBillingMode = value;
                              });
                            }
                          },
                        ),
                      ),
                      const SizedBox(height: 16),
                      TextField(
                        controller: _rate,
                        focusNode: _fieldFocus.putIfAbsent(
                          _rate,
                          FocusNode.new,
                        ),
                        onChanged: (_) {
                          _edited();
                          if (_rateError != null) {
                            setState(() => _rateError = _hourlyRateError());
                          }
                        },
                        keyboardType: const TextInputType.numberWithOptions(
                          decimal: true,
                        ),
                        decoration: InputDecoration(
                          labelText: AppMessage.defaultHourlyRate.format(
                            context,
                            {
                              'currency': localizedCurrencyName(
                                context,
                                _currency,
                              ),
                            },
                          ),
                          errorText: _rateError,
                          helperText: AppMessage.settingsRateBlankHelp.of(
                            context,
                          ),
                        ),
                      ),
                      const SizedBox(height: 24),
                      Text(
                        AppMessage.invoiceBillingRules.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      const SizedBox(height: 8),
                      Text(AppMessage.jobInvoiceRulesHelp.of(context)),
                      const SizedBox(height: 16),
                      DropdownButtonFormField<String>(
                        isExpanded: true,
                        itemHeight: null,
                        initialValue: _hourlyBillingMode,
                        decoration: InputDecoration(
                          labelText: AppMessage.hourlyBillingRule.of(context),
                        ),
                        items: [
                          DropdownMenuItem(
                            value: minimumThenExactBilling,
                            child: Text(
                              AppMessage.minimumThenExact.of(context),
                            ),
                          ),
                          DropdownMenuItem(
                            value: roundTotalUpBilling,
                            child: Text(AppMessage.roundTotalUp.of(context)),
                          ),
                        ],
                        onChanged: (value) {
                          if (value != null) {
                            setState(() {
                              _dirty = true;
                              _hourlyBillingMode = value;
                            });
                          }
                        },
                      ),
                      const SizedBox(height: 16),
                      TextField(
                        controller: _minimumHours,
                        focusNode: _fieldFocus.putIfAbsent(
                          _minimumHours,
                          FocusNode.new,
                        ),
                        keyboardType: const TextInputType.numberWithOptions(
                          decimal: true,
                        ),
                        decoration: InputDecoration(
                          labelText: AppMessage.minimumBillableHours.of(
                            context,
                          ),
                          errorText: _minimumHoursErrorText,
                        ),
                        onChanged: (_) {
                          _edited();
                          if (_minimumHoursErrorText != null) {
                            setState(
                              () => _minimumHoursErrorText =
                                  settingsHoursInputError(
                                    context,
                                    _minimumHours.text,
                                  ),
                            );
                          }
                        },
                      ),
                      const SizedBox(height: 16),
                      TextField(
                        controller: _minimumTaskFee,
                        focusNode: _fieldFocus.putIfAbsent(
                          _minimumTaskFee,
                          FocusNode.new,
                        ),
                        keyboardType: const TextInputType.numberWithOptions(
                          decimal: true,
                        ),
                        decoration: InputDecoration(
                          labelText: AppMessage.minimumInvoiceTaskFee.format(
                            context,
                            {
                              'currency': localizedCurrencyName(
                                context,
                                _currency,
                              ),
                            },
                          ),
                          helperText: AppMessage.settingsMinimumTaskFeeHelp.of(
                            context,
                          ),
                          errorText: _minimumTaskFeeError,
                        ),
                        onChanged: (_) {
                          _edited();
                          if (_minimumTaskFeeError != null) {
                            setState(
                              () => _minimumTaskFeeError = _taskFeeError(),
                            );
                          }
                        },
                      ),
                      const SizedBox(height: 16),
                      Semantics(
                        identifier: 'default-tax-percent',
                        child: TextField(
                          controller: _tax,
                          focusNode: _fieldFocus.putIfAbsent(
                            _tax,
                            FocusNode.new,
                          ),
                          keyboardType: const TextInputType.numberWithOptions(
                            decimal: true,
                          ),
                          maxLength: 32,
                          maxLengthEnforcement: MaxLengthEnforcement.none,
                          decoration: InputDecoration(
                            labelText: AppMessage.defaultTax.of(context),
                            helperText: AppMessage.settingsDefaultTaxHelp.of(
                              context,
                            ),
                            helperMaxLines: 3,
                            errorText: _taxError,
                            errorMaxLines: 3,
                          ),
                          onChanged: (_) {
                            _edited();
                            if (_taxError != null) {
                              setState(
                                () => _taxError = settingsTaxInputError(
                                  context,
                                  _tax.text,
                                ),
                              );
                            }
                          },
                        ),
                      ),
                      const SizedBox(height: 32),
                      Text(
                        AppMessage.companyContact.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      const SizedBox(height: 16),
                      _field(
                        _name,
                        AppMessage.companyName.of(context),
                        length: 240,
                      ),
                      _field(
                        _email,
                        AppMessage.companyEmail.of(context),
                        length: 254,
                        email: true,
                      ),
                      Semantics(
                        identifier: 'accounts-receivable-email',
                        child: _field(
                          _receivables,
                          AppMessage.receivablesEmailOptional.of(context),
                          length: 254,
                          email: true,
                          error: _receivablesError,
                          onChanged: (_) {
                            if (_receivablesError != null) {
                              setState(
                                () => _receivablesError =
                                    settingsReceivablesInputError(
                                      context,
                                      _receivables.text,
                                    ),
                              );
                            }
                          },
                        ),
                      ),
                      Padding(
                        padding: EdgeInsets.only(bottom: 16),
                        child: Text(
                          AppMessage.customerReceivablesHelp.of(context),
                        ),
                      ),
                      _field(_phone, AppMessage.phone.of(context), length: 120),
                      _field(
                        _address,
                        AppMessage.address.of(context),
                        lines: 2,
                      ),
                      _field(
                        _website,
                        AppMessage.website.of(context),
                        length: 2000,
                      ),
                      const SizedBox(height: 16),
                      Text(
                        AppMessage.invoiceStyle.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      const SizedBox(height: 16),
                      DropdownButtonFormField<String>(
                        isExpanded: true,
                        itemHeight: null,
                        initialValue: _style,
                        decoration: InputDecoration(
                          labelText: AppMessage.invoiceStyle.of(context),
                        ),
                        items: [
                          DropdownMenuItem(
                            value: 'MINIMAL',
                            child: Text(
                              AppMessage.invoiceStyleMinimal.of(context),
                            ),
                          ),
                          DropdownMenuItem(
                            value: 'CLASSIC',
                            child: Text(
                              AppMessage.invoiceStyleClassic.of(context),
                            ),
                          ),
                          DropdownMenuItem(
                            value: 'MODERN',
                            child: Text(
                              AppMessage.invoiceStyleModern.of(context),
                            ),
                          ),
                        ],
                        onChanged: (v) {
                          if (v != null) {
                            setState(() {
                              _dirty = true;
                              _style = v;
                            });
                          }
                        },
                      ),
                      const SizedBox(height: 8),
                      Align(
                        alignment: Alignment.centerLeft,
                        child: OutlinedButton.icon(
                          key: const ValueKey('invoice-style-preview'),
                          onPressed: () => Navigator.push<void>(
                            context,
                            MaterialPageRoute<void>(
                              builder: (_) => InvoiceStylePreviewScreen(
                                style: _style,
                                currency: _currency,
                                currencySymbols: Map.unmodifiable(
                                  _currencySymbols,
                                ),
                                digits: _digits,
                                logo: logo?.png,
                              ),
                            ),
                          ),
                          icon: const Icon(Icons.visibility_outlined),
                          label: Text(AppMessage.previewInvoice.of(context)),
                        ),
                      ),
                      const SizedBox(height: 20),
                      LogoControls(
                        onBusyChanged: (value) {
                          if (mounted) {
                            setState(() => _logoBusy = value);
                          }
                        },
                      ),
                      const SizedBox(height: 20),
                      _field(
                        _header,
                        AppMessage.invoiceHeaderOptional.of(context),
                        lines: 2,
                      ),
                      _field(
                        _footer,
                        AppMessage.invoiceFooterOptional.of(context),
                        lines: 2,
                      ),
                      Text(
                        AppMessage.invoiceEmailDraft.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      const SizedBox(height: 16),
                      Text(AppMessage.invoiceEmailInstructions.of(context)),
                      const SizedBox(height: 16),
                      _field(
                        _subject,
                        AppMessage.invoiceEmailSubjectLabel.of(context),
                        length: 500,
                        error: _subjectError?.of(context),
                        onChanged: _templateChanged,
                      ),
                      _field(
                        _body,
                        AppMessage.invoiceEmailBodyLabel.of(context),
                        lines: 5,
                        length: 20000,
                        error: _bodyError?.of(context),
                        onChanged: _templateChanged,
                      ),
                    ],
                  ],
                ),
              ),
            ),
            BusinessCommand(
              onPendingChanged: (pending) => setState(() => _pending = pending),
              label: AppMessage.saveSettings.of(context),
              enabled: current != null && !_logoBusy,
              create: () {
                if (!_sameSettings(current!.settings)) {
                  throw FormatException(
                    AppMessage.commandStaleState.of(context),
                  );
                }
                if (!locationOnly) _validateDraft();
                final id = newBusinessId();
                final version = current.version;
                final s = locationOnly
                    ? _loaded.withLocationRecording(_defaultLocationRecording)
                    : CompanySettings(
                        currency: _currency,
                        currencySymbols: Map.unmodifiable(_currencySymbols),
                        digits: _digits,
                        defaultHourlyMinor: parseMoney(_rate.text, _digits),
                        defaultTaxUnits: parseTaxPercent(_tax.text),
                        companyName: _name.text.trim(),
                        companyEmail: _email.text.trim(),
                        receivablesEmail: _receivables.text.trim(),
                        companyPhone: _phone.text,
                        companyAddress: _address.text,
                        companyWebsite: _website.text,
                        invoiceHeader: _header.text,
                        invoiceFooter: _footer.text,
                        invoiceStyle: _style,
                        emailSubject: _subject.text == _displayedDefaultSubject
                            ? AppMessage.invoiceEmailDefaultSubject.english
                            : _subject.text,
                        emailBody: _body.text == _displayedDefaultBody
                            ? AppMessage.invoiceEmailDefaultBody.english
                            : _body.text,
                        defaultLocationRecording: _defaultLocationRecording,
                        hourlyBillingMode: _hourlyBillingMode,
                        defaultBillingMode: _defaultBillingMode,
                        minimumBillableHours: canonicalMinimumHours(
                          _minimumHours.text.trim().isEmpty
                              ? '0'
                              : _minimumHours.text,
                        ),
                        minimumTaskFeeMinor:
                            parseMoney(_minimumTaskFee.text, _digits) ?? '0',
                      );
                return () => ref
                    .read(businessSettingsApiProvider)
                    .settings(id, version, s);
              },
              onCommitted: () {
                ref.invalidate(businessSettingsProvider);
                Navigator.pop(context);
              },
            ),
          ],
        ),
      ),
    );
  }
}

class _BackupSettings extends ConsumerWidget {
  const _BackupSettings();
  @override
  Widget build(BuildContext context, WidgetRef ref) => ListView(
    padding: const EdgeInsets.all(16),
    children: [
      Text(AppMessage.settingsBackupHelp.of(context)),
      const SizedBox(height: 12),
      OutlinedButton.icon(
        key: const ValueKey('settings-export-backup'),
        onPressed: () => Navigator.of(context).push<void>(
          MaterialPageRoute<void>(builder: (_) => const BackupExportScreen()),
        ),
        icon: const Icon(Icons.backup_outlined),
        label: Text(AppMessage.exportBackup.of(context)),
      ),
      const SizedBox(height: 8),
      OutlinedButton.icon(
        key: const ValueKey('settings-restore-backup'),
        onPressed: () async {
          final applied = await Navigator.of(context).push<bool>(
            MaterialPageRoute<bool>(
              builder: (_) => const BackupRestoreScreen(),
            ),
          );
          if (applied == true && context.mounted) {
            ref.invalidate(timerVersionsProvider);
            ref.invalidate(timerSnapshotProvider);
            ref.invalidate(businessSettingsProvider);
          }
        },
        icon: const Icon(Icons.restore),
        label: Text(AppMessage.restoreBackup.of(context)),
      ),
      const SizedBox(height: 24),
      const AutoBackupSettingsSection(),
    ],
  );
}
