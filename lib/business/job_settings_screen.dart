import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import '../navigation/workspace_menu_button.dart';
import '../navigation/workspace_section.dart';
import '../widgets/labeled_choice_button.dart';
import '../automation/automation_screen.dart';
import 'business_api.dart';
import 'currency_catalog.dart';
import 'business_command.dart';
import 'settings_api.dart';
import 'settings_screen.dart';
import 'lifecycle_api.dart';
import 'job_deletion_dialog.dart';
import 'tax_rate.dart';
import 'settings_validation_messages.dart';
import 'invoice_billing_policy.dart';
import 'billing_mode.dart';
import 'job_navigation.dart';

class JobSettingsScreen extends ConsumerWidget {
  const JobSettingsScreen({super.key, required this.jobId});
  final String jobId;
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final job = ref.watch(jobPreferencesProvider(jobId));
    final business = ref.watch(businessSettingsProvider);
    final name = job.asData?.value.name ?? AppMessage.jobSettings.of(context);
    return WorkspaceSectionScope(
      section: jobWorkspaceSection(context, jobId: jobId, name: name),
      child: Scaffold(
        appBar: AppBar(
          title: Text(AppMessage.jobSettings.of(context)),
          actions: [
            IconButton(
              tooltip: AppMessage.archiveRefresh.of(context),
              icon: const Icon(Icons.refresh),
              onPressed: () => ref.invalidate(jobPreferencesProvider(jobId)),
            ),
            const WorkspaceMenuButton(),
          ],
        ),
        body: job.when(
          skipLoadingOnReload: true,
          loading: () => const Center(child: CircularProgressIndicator()),
          error: (_, _) => Center(
            child: FilledButton(
              onPressed: () => ref.invalidate(jobPreferencesProvider(jobId)),
              child: Text(AppMessage.retryJobSettings.of(context)),
            ),
          ),
          data: (preferences) => business.when(
            skipLoadingOnReload: true,
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (_, _) => Center(
              child: FilledButton(
                onPressed: () => ref.invalidate(businessSettingsProvider),
                child: Text(AppMessage.retryCustomers.of(context)),
              ),
            ),
            data: (data) => _JobForm(initial: preferences, business: data),
          ),
        ),
      ),
    );
  }
}

class _JobForm extends ConsumerStatefulWidget {
  const _JobForm({required this.initial, required this.business});
  final JobPreferences initial;
  final BusinessSettings business;
  @override
  ConsumerState<_JobForm> createState() => _JobFormState();
}

class _JobFormState extends ConsumerState<_JobForm> {
  late final _name = TextEditingController(text: widget.initial.name);
  late final _rate = TextEditingController(
    text: money(widget.initial.rate, widget.initial.digits),
  );
  late final _minimumHours = TextEditingController(
    text:
        widget.initial.minimumBillableHours ??
        widget.initial.effectiveMinimumBillableHours,
  );
  late final _minimumTaskFee = TextEditingController(
    text: money(
      widget.initial.minimumTaskFeeMinor ??
          widget.initial.effectiveMinimumTaskFeeMinor,
      widget.initial.digits,
    ),
  );
  late final _email = TextEditingController(
    text: widget.initial.effectiveEmail,
  );
  late final _tax = TextEditingController(
    text: taxPercent(
      widget.initial.taxUnits ?? widget.initial.effectiveTaxUnits,
    ),
  );
  late bool _inheritTax = widget.initial.taxUnits == null;
  late bool _inheritHourlyMode = widget.initial.hourlyBillingMode == null;
  late bool _inheritMinimumHours = widget.initial.minimumBillableHours == null;
  late bool _inheritMinimumTaskFee = widget.initial.minimumTaskFeeMinor == null;
  late String _hourlyBillingMode =
      widget.initial.hourlyBillingMode ??
      widget.initial.effectiveHourlyBillingMode;
  late bool? _locationRecordingOverride =
      widget.initial.locationRecordingOverride;
  String? _taxError, _minimumHoursErrorText, _minimumTaskFeeError;
  late String _mode = widget.initial.mode;
  late String? _customer = widget.initial.customerId;
  late bool _useCustomerEmail = widget.initial.emailOverride == null;
  late int _color = widget.initial.color;
  @override
  void dispose() {
    _name.dispose();
    _rate.dispose();
    _minimumHours.dispose();
    _minimumTaskFee.dispose();
    _email.dispose();
    _tax.dispose();
    super.dispose();
  }

  String? _taskFeeError(int digits, String currency) {
    if (_minimumTaskFee.text.trim().isEmpty) return null;
    try {
      parseMoney(_minimumTaskFee.text, digits);
      return null;
    } on FormatException {
      return AppMessage.validationTaskFee.format(context, {
        'currency': localizedCurrencyName(context, currency),
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final data = ref.watch(jobPreferencesProvider(widget.initial.id)).value;
    final customers =
        ref.watch(businessSettingsProvider).value?.customers ??
        widget.business.customers;
    return ListView(
      padding: const EdgeInsets.all(24),
      children: [
        TextField(
          controller: _name,
          maxLength: 240,
          decoration: InputDecoration(
            labelText: AppMessage.jobName.of(context),
          ),
          readOnly: data?.archived ?? true,
        ),
        const SizedBox(height: 16),
        Text(
          AppMessage.jobColor.of(context),
          style: Theme.of(context).textTheme.titleMedium,
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 12,
          runSpacing: 12,
          children: [
            for (final color in {
              0xff176b55,
              0xff2563eb,
              0xff7c3aed,
              0xffb45309,
              0xffbe123c,
              0xff475569,
              _color,
            })
              Semantics(
                selected: color == _color,
                label: AppMessage.jobColorValue.format(context, {
                  'color': color.toRadixString(16),
                }),
                child: IconButton.filled(
                  tooltip: color == _color
                      ? AppMessage.selectedJobColor.of(context)
                      : AppMessage.chooseJobColor.of(context),
                  style: IconButton.styleFrom(
                    backgroundColor: Color(color),
                    foregroundColor: Colors.white,
                  ),
                  onPressed: data?.archived == false
                      ? () => setState(() => _color = color)
                      : null,
                  icon: Icon(
                    color == _color ? Icons.check : Icons.circle_outlined,
                  ),
                ),
              ),
          ],
        ),
        const SizedBox(height: 32),
        Text(
          AppMessage.billingBasis.of(context),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 16),
        Semantics(
          identifier: 'job-billing-mode',
          container: true,
          child: Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final (mode, icon) in [
                (hourlyBillingMode, Icons.schedule),
                (taskBillingMode, Icons.task_alt),
                (combinedBillingMode, Icons.merge_type),
              ])
                LabeledChoiceButton(
                  label: billingModeLabel(mode).of(context),
                  icon: icon,
                  selected: _mode == mode,
                  onPressed: data?.archived == false
                      ? () => setState(() => _mode = mode)
                      : null,
                ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 16),
          child: Text(switch (_mode) {
            'TASK' => AppMessage.jobTaskBillingHelp.of(context),
            'COMBINED' => AppMessage.jobCombinedBillingHelp.of(context),
            _ => AppMessage.jobHourlyBillingHelp.of(context),
          }),
        ),
        TextField(
          controller: _rate,
          readOnly: data?.archived ?? true,
          keyboardType: const TextInputType.numberWithOptions(decimal: true),
          decoration: InputDecoration(
            labelText: AppMessage.jobHourlyRateOverride.format(context, {
              'currency': localizedCurrencyName(
                context,
                widget.initial.currency,
              ),
            }),
            helperText: AppMessage.jobRateBlankHelp.of(context),
          ),
        ),
        const SizedBox(height: 24),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: Text(AppMessage.useDefaultTax.of(context)),
          subtitle: Text(
            AppMessage.jobDefaultTaxSummary.format(context, {
              'rate': taxPercent(
                ref
                        .watch(businessSettingsProvider)
                        .value
                        ?.settings
                        .defaultTaxUnits ??
                    widget.business.settings.defaultTaxUnits,
              ),
            }),
          ),
          value: _inheritTax,
          onChanged: data?.archived == false
              ? (value) => setState(() {
                  _inheritTax = value;
                  _taxError = null;
                })
              : null,
        ),
        if (!_inheritTax)
          Semantics(
            identifier: 'job-tax-percent',
            child: TextField(
              controller: _tax,
              readOnly: data?.archived ?? true,
              keyboardType: const TextInputType.numberWithOptions(
                decimal: true,
              ),
              maxLength: 32,
              maxLengthEnforcement: MaxLengthEnforcement.none,
              decoration: InputDecoration(
                labelText: AppMessage.jobTaxLabel.of(context),
                helperText: AppMessage.jobTaxHelp.of(context),
                helperMaxLines: 3,
                errorText: _taxError,
                errorMaxLines: 3,
              ),
              onChanged: (_) {
                if (_taxError != null) {
                  setState(
                    () => _taxError = settingsTaxInputError(context, _tax.text),
                  );
                }
              },
            ),
          ),
        const SizedBox(height: 24),
        Text(
          AppMessage.invoiceBillingRules.of(context),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 8),
        Text(AppMessage.jobInvoiceRulesHelp.of(context)),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: Text(AppMessage.useDefaultHourlyRule.of(context)),
          subtitle: Text(
            billingModeMessage(widget.business.settings.hourlyBillingMode)
                .of(context),
          ),
          value: _inheritHourlyMode,
          onChanged: data?.archived == false
              ? (value) => setState(() => _inheritHourlyMode = value)
              : null,
        ),
        if (!_inheritHourlyMode)
          DropdownButtonFormField<String>(
            initialValue: _hourlyBillingMode,
            decoration: InputDecoration(
              labelText: AppMessage.hourlyBillingRule.of(context),
            ),
            items: [
              DropdownMenuItem(
                value: minimumThenExactBilling,
                child: Text(AppMessage.minimumThenExact.of(context)),
              ),
              DropdownMenuItem(
                value: roundTotalUpBilling,
                child: Text(AppMessage.roundTotalUp.of(context)),
              ),
            ],
            onChanged: data?.archived == false
                ? (value) {
                    if (value != null) {
                      setState(() => _hourlyBillingMode = value);
                    }
                  }
                : null,
          ),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: Text(AppMessage.useDefaultMinimumHours.of(context)),
          subtitle: Text(
            AppMessage.minimumHoursSummary.format(context, {
              'hours': widget.business.settings.minimumBillableHours,
            }),
          ),
          value: _inheritMinimumHours,
          onChanged: data?.archived == false
              ? (value) => setState(() {
                  _inheritMinimumHours = value;
                  _minimumHoursErrorText = null;
                })
              : null,
        ),
        if (!_inheritMinimumHours)
          TextField(
            controller: _minimumHours,
            readOnly: data?.archived ?? true,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(
              labelText: AppMessage.jobMinimumHoursLabel.of(context),
              helperText: AppMessage.jobMinimumHoursHelp.of(context),
              errorText: _minimumHoursErrorText,
            ),
            onChanged: (_) {
              if (_minimumHoursErrorText != null) {
                setState(
                  () => _minimumHoursErrorText = settingsHoursInputError(
                    context,
                    _minimumHours.text,
                  ),
                );
              }
            },
          ),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: Text(AppMessage.useDefaultTaskFee.of(context)),
          subtitle: Text(
            widget.business.settings.currency == widget.initial.currency
                ? localizedMoney(
                    context,
                    widget.business.settings.currency,
                    widget.business.settings.minimumTaskFeeMinor,
                    widget.business.settings.digits,
                  )
                : AppMessage.jobGlobalFeeDifferentCurrency.format(context, {
                    'global_currency': localizedCurrencyName(
                      context,
                      widget.business.settings.currency,
                    ),
                    'job_currency': localizedCurrencyName(
                      context,
                      widget.initial.currency,
                    ),
                  }),
          ),
          value: _inheritMinimumTaskFee,
          onChanged: data?.archived == false
              ? (value) => setState(() {
                  _inheritMinimumTaskFee = value;
                  _minimumTaskFeeError = null;
                })
              : null,
        ),
        if (!_inheritMinimumTaskFee)
          TextField(
            controller: _minimumTaskFee,
            readOnly: data?.archived ?? true,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(
              labelText: AppMessage.jobMinimumTaskFee.format(context, {
                'currency': localizedCurrencyName(
                  context,
                  widget.initial.currency,
                ),
              }),
              helperText: AppMessage.jobMinimumFeeHelp.of(context),
              errorText: _minimumTaskFeeError,
            ),
            onChanged: (_) {
              if (_minimumTaskFeeError != null) {
                setState(
                  () => _minimumTaskFeeError = _taskFeeError(
                    data!.digits,
                    data.currency,
                  ),
                );
              }
            },
          ),
        const SizedBox(height: 8),
        DropdownButtonFormField<bool?>(
          initialValue: _locationRecordingOverride,
          decoration: InputDecoration(
            labelText: AppMessage.workLocationRecording.of(context),
            helperText: AppMessage.jobLocationRecordingHelp.of(context),
          ),
          items: [
            DropdownMenuItem<bool?>(
              value: null,
              child: Text(
                (widget.business.settings.defaultLocationRecording
                        ? AppMessage.useGlobalLocationOn
                        : AppMessage.useGlobalLocationOff)
                    .of(context),
              ),
            ),
            DropdownMenuItem<bool?>(
              value: true,
              child: Text(AppMessage.locationOnForJob.of(context)),
            ),
            DropdownMenuItem<bool?>(
              value: false,
              child: Text(AppMessage.locationOffForJob.of(context)),
            ),
          ],
          onChanged: data?.archived == false
              ? (value) => setState(() => _locationRecordingOverride = value)
              : null,
        ),
        const SizedBox(height: 32),
        Text(
          AppMessage.jobCustomerSection.of(context),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 16),
        DropdownButtonFormField<String>(
          initialValue: _customer ?? '',
          isExpanded: true,
          decoration: InputDecoration(
            labelText: AppMessage.customer.of(context),
          ),
          items: [
            DropdownMenuItem(
              value: '',
              child: Text(AppMessage.noCustomer.of(context)),
            ),
            for (final c in customers.where(
              (c) => !c.archived || c.id == _customer,
            ))
              DropdownMenuItem(
                value: c.id,
                child: Text(
                  '${c.name}${c.archived ? ' · ${AppMessage.archived.of(context)}' : ''}',
                ),
              ),
          ],
          onChanged: data?.archived == false
              ? (v) => setState(() {
                  _customer = v == '' ? null : v;
                  if (_useCustomerEmail) {
                    _email.text =
                        customers
                            .where((c) => c.id == _customer)
                            .firstOrNull
                            ?.email ??
                        '';
                  }
                })
              : null,
        ),
        TextButton.icon(
          onPressed: () => Navigator.push(
            context,
            MaterialPageRoute<void>(builder: (_) => const CustomersScreen()),
          ),
          icon: const Icon(Icons.people_outline),
          label: Text(AppMessage.manageCustomers.of(context)),
        ),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: Text(AppMessage.useCustomerEmail.of(context)),
          subtitle: Text(AppMessage.useCustomerEmailHelp.of(context)),
          value: _useCustomerEmail,
          onChanged: data?.archived == false
              ? (v) => setState(() {
                  _useCustomerEmail = v;
                  if (v) {
                    _email.text =
                        customers
                            .where((c) => c.id == _customer)
                            .firstOrNull
                            ?.email ??
                        '';
                  }
                })
              : null,
        ),
        TextField(
          controller: _email,
          readOnly: _useCustomerEmail || (data?.archived ?? true),
          keyboardType: TextInputType.emailAddress,
          decoration: InputDecoration(
            labelText: AppMessage.jobCustomerEmail.of(context),
          ),
          maxLength: 254,
        ),
        const SizedBox(height: 24),
        BusinessCommand(
          label: AppMessage.saveJobSettings.of(context),
          enabled: data?.archived == false,
          create: () {
            if (_name.text.trim().isEmpty) {
              throw FormatException(AppMessage.validationJobName.of(context));
            }
            final taxError = _inheritTax
                ? null
                : settingsTaxInputError(context, _tax.text);
            final hoursError = _inheritMinimumHours
                ? null
                : settingsHoursInputError(context, _minimumHours.text);
            final feeError = _inheritMinimumTaskFee
                ? null
                : _taskFeeError(data!.digits, data.currency);
            setState(() {
              _taxError = taxError;
              _minimumHoursErrorText = hoursError;
              _minimumTaskFeeError = feeError;
            });
            if (taxError != null) throw FormatException(taxError);
            if (hoursError != null) throw FormatException(hoursError);
            if (feeError != null) throw FormatException(feeError);
            final id = newBusinessId();
            final p = JobPreferences(
              version: data!.version,
              id: data.id,
              name: _name.text.trim(),
              color: _color,
              mode: _mode,
              currency: data.currency,
              digits: data.digits,
              archived: data.archived,
              effectiveEmail: data.effectiveEmail,
              rate: parseMoney(_rate.text, data.digits),
              customerId: _customer,
              emailOverride: _useCustomerEmail ? null : _email.text.trim(),
              taxUnits: _inheritTax ? null : parseTaxPercent(_tax.text),
              effectiveTaxUnits: data.effectiveTaxUnits,
              locationRecordingOverride: _locationRecordingOverride,
              effectiveLocationRecording: data.effectiveLocationRecording,
              hourlyBillingMode: _inheritHourlyMode ? null : _hourlyBillingMode,
              minimumBillableHours: _inheritMinimumHours
                  ? null
                  : canonicalMinimumHours(_minimumHours.text),
              minimumTaskFeeMinor: _inheritMinimumTaskFee
                  ? null
                  : parseMoney(_minimumTaskFee.text, data.digits) ?? '0',
            );
            return () => ref.read(businessSettingsApiProvider).saveJob(id, p);
          },
          onCommitted: () {
            ref.invalidate(jobPreferencesProvider(widget.initial.id));
            ref.invalidate(boardProvider(widget.initial.id));
            Navigator.pop(context);
          },
        ),
        const SizedBox(height: 32),
        if (data?.archived == false)
          OutlinedButton.icon(
            icon: const Icon(Icons.archive_outlined),
            label: Text(AppMessage.archiveJob.of(context)),
            onPressed: () => showDialog<void>(
              context: context,
              barrierDismissible: false,
              builder: (dialog) => AlertDialog(
                title: Text(AppMessage.confirmArchiveJob.of(dialog)),
                content: Text(AppMessage.archiveJobWarning.of(dialog)),
                actions: [
                  BusinessCommand(
                    label: AppMessage.archiveJob.of(context),
                    create: () {
                      final id = newBusinessId();
                      final version = data!.version;
                      final api = ref.read(lifecycleApiProvider);
                      return () => api.archive(id, version, data.id);
                    },
                    onCommitted: () {
                      ref.invalidate(archiveProvider);
                      Navigator.pop(dialog);
                      Navigator.pop(context);
                    },
                  ),
                ],
              ),
            ),
          ),
        if (data?.archived == true)
          BusinessCommand(
            label: AppMessage.restoreJob.of(context),
            create: () {
              final id = newBusinessId();
              final api = ref.read(lifecycleApiProvider);
              return () => api.restore(id, data!.version, data.id);
            },
            onCommitted: () {
              ref.invalidate(archiveProvider);
              ref.invalidate(jobPreferencesProvider(widget.initial.id));
            },
          ),
        if (data?.archived == true && data?.canDelete == true)
          Padding(
            padding: const EdgeInsets.only(top: 24),
            child: OutlinedButton.icon(
              style: OutlinedButton.styleFrom(
                foregroundColor: Theme.of(context).colorScheme.error,
              ),
              icon: const Icon(Icons.delete_forever_outlined),
              label: Text(AppMessage.permanentlyDeleteJob.of(context)),
              onPressed: () async {
                final navigator = Navigator.of(context);
                final container = ProviderScope.containerOf(
                  context,
                  listen: false,
                );
                final api = ref.read(lifecycleApiProvider);
                final deleted = await confirmJobDeletion(
                  context,
                  api,
                  data!.version,
                  data.id,
                  data.name,
                );
                if (deleted == true) {
                  container.invalidate(archiveProvider);
                  if (navigator.mounted) {
                    navigator.popUntil((route) => route.isFirst);
                  }
                }
              },
            ),
          ),
        const SizedBox(height: 24),
        OutlinedButton.icon(
          onPressed: data?.archived != false
              ? null
              : () => Navigator.push(
                  context,
                  MaterialPageRoute<void>(
                    builder: (_) => AutomationScreen(
                      jobId: widget.initial.id,
                      jobName: data?.name ?? widget.initial.name,
                    ),
                  ),
                ),
          icon: const Icon(Icons.location_on_outlined),
          label: Text(AppMessage.worksitesAutomation.of(context)),
        ),
      ],
    );
  }
}
