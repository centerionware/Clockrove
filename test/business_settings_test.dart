import 'dart:async';
import 'dart:convert';

import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:clockrove/app_theme.dart';
import 'package:clockrove/backup/backup_export_screen.dart';
import 'package:clockrove/business/job_settings_screen.dart';
import 'package:clockrove/business/settings_api.dart';
import 'package:clockrove/business/logo_controls.dart';
import 'package:clockrove/business/settings_screen.dart';
import 'package:clockrove/business/report_api.dart';
import 'package:clockrove/business/invoice_style_preview_screen.dart';
import 'package:clockrove/business/invoice_billing_policy.dart';
import 'package:clockrove/business/billing_mode.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:clockrove/tracking/timer_providers.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support/localized_copy.dart';
import 'support/map_preview.dart';

class _Timer extends TimerApi {
  _Timer([this.events = const Stream.empty()]);
  final Stream<int> events;
  @override
  Stream<int> get committedVersions => events;
}

class _LogoApi extends LogoApi {
  @override
  Future<CompanyLogo> read() async => const CompanyLogo(1, null, null);
}

class _PreviewReportApi extends ReportApi {
  static final pixel = base64Decode(
    'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADUlEQVR4nGP4z8AAAAMBAQDJ/pLvAAAAAElFTkSuQmCC',
  );
  final styles = <String>[];
  final languages = <String>[];

  @override
  Future<InvoicePage> previewStyle({
    required String style,
    required String currency,
    Map<String, String> currencySymbols = const {},
    required int digits,
    required Uint8List? logo,
    required int page,
    required String languageTag,
  }) async {
    styles.add(style);
    languages.add(languageTag);
    return InvoicePage(page, 1, Uint8List.fromList(pixel));
  }
}

class _SettingsApi extends BusinessSettingsApi {
  static const company = CompanySettings(
    currency: 'USD',
    digits: 2,
    defaultHourlyMinor: '8500',
    defaultTaxUnits: 75000,
    companyName: 'Riverside Studio',
    companyEmail: 'billing@example.test',
    companyPhone: '+1 555 0100',
    companyAddress: '12 Synthetic Street',
    companyWebsite: 'https://example.test',
    invoiceHeader: '',
    invoiceFooter: '',
    invoiceStyle: 'MODERN',
    emailSubject: 'Invoice {invoice_number}',
    emailBody: 'Hello {customer_name},\n\nPlease find your invoice attached.\n{company_name}',
  );
  static const contact = Customer(
    id: 'customer',
    name: 'Synthetic Customer',
    email: 'customer@example.test',
  );
  Future<TimerOutcome> Function()? onSave;
  CompanySettings? savedSettings;
  Customer? savedCustomer;
  JobPreferences? savedJob;
  @override
  Future<BusinessSettings> read() async => BusinessSettings(
    savedSettings == null ? 1 : 2,
    savedSettings ?? company,
    [contact],
  );
  @override
  Future<JobPreferences> job(String id) async => JobPreferences(
    version: 1,
    id: id,
    name: 'Riverside renovation',
    color: 0xff176b55,
    mode: 'HOURLY',
    currency: 'USD',
    digits: 2,
    archived: false,
    effectiveEmail: contact.email,
    customerId: contact.id,
    effectiveRate: '8500',
    effectiveTaxUnits: (savedSettings ?? company).defaultTaxUnits,
  );
  @override
  Future<TimerOutcome> settings(
    String id,
    int version,
    CompanySettings s,
  ) async {
    savedSettings = s;
    return onSave == null ? const TimerOutcome(2, null) : await onSave!();
  }

  @override
  Future<TimerOutcome> customer(String id, int version, Customer c) async {
    savedCustomer = c;
    return const TimerOutcome(2, null);
  }

  @override
  Future<TimerOutcome> saveJob(String id, JobPreferences p) async {
    savedJob = p;
    return const TimerOutcome(2, null);
  }
}

Future<void> _show(
  WidgetTester tester,
  _SettingsApi api,
  Widget screen, {
  bool dark = false,
  double scale = 1,
  Key? boundary,
  String? settingsGroup = 'Business and invoices',
  TimerApi? timer,
  ReportApi? reportApi,
}) async {
  await tester.pumpWidget(
    RepaintBoundary(
      key: boundary,
      child: ProviderScope(
        overrides: [
          businessSettingsApiProvider.overrideWithValue(api),
          logoApiProvider.overrideWithValue(_LogoApi()),
          timerApiProvider.overrideWithValue(timer ?? _Timer()),
          if (reportApi != null) reportApiProvider.overrideWithValue(reportApi),
        ],
        child: MaterialApp(
          // Mirror the app's resolved locale so native previews receive the
          // language the screen is showing, not the test host's default.
          locale: const Locale('en'),
          supportedLocales: const [Locale('en')],
          debugShowCheckedModeBanner: false,
          theme: dark ? ClockroveTheme.dark() : ClockroveTheme.light(),
          builder: (_, child) => MediaQuery(
            data: MediaQueryData(textScaler: TextScaler.linear(scale)),
            child: child!,
          ),
          home: Builder(
            builder: (context) => Scaffold(
              body: TextButton(
                onPressed: () => Navigator.push(
                  context,
                  MaterialPageRoute<void>(builder: (_) => screen),
                ),
                child: const Text('Open'),
              ),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  await tester.tap(find.text('Open'));
  await tester.pumpAndSettle();
  if (screen is SettingsScreen && settingsGroup != null) {
    await tester.tap(find.text(settingsGroup));
    await tester.pumpAndSettle();
  }
}

Future<void> _reveal(WidgetTester tester, String label) async {
  final scrollable = find.byType(Scrollable).first;
  tester.state<ScrollableState>(scrollable).position.jumpTo(0);
  await tester.pumpAndSettle();
  List<Element> matches = [];
  for (var attempts = 0; attempts < 40; attempts++) {
    matches = find.text(label).evaluate().toList();
    if (matches.isNotEmpty) break;
    await tester.drag(scrollable, const Offset(0, -250));
    await tester.pumpAndSettle();
  }
  expect(matches, isNotEmpty, reason: 'Could not reveal "$label".');
  await tester.ensureVisible(find.byWidget(matches.last.widget));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets(
    'back confirms an edited settings group and preserves a kept draft',
    (tester) async {
      final api = _SettingsApi();
      await _show(
        tester,
        api,
        const SettingsScreen(),
        settingsGroup: 'Maps and location',
      );
      await tester.tap(find.byType(SwitchListTile));
      await tester.pumpAndSettle();
      await tester.pageBack();
      await tester.pumpAndSettle();
      await tester.tap(find.text('Keep editing'));
      await tester.pumpAndSettle();
      expect(
        tester.widget<SwitchListTile>(find.byType(SwitchListTile)).value,
        isFalse,
      );
      await tester.pageBack();
      await tester.pumpAndSettle();
      await tester.tap(find.text('Discard changes'));
      await tester.pumpAndSettle();
      expect(find.text('Backup and restore'), findsOneWidget);
      expect(api.savedSettings, isNull);
    },
  );
  testWidgets('location save preserves every business setting', (tester) async {
    final api = _SettingsApi();
    await _show(
      tester,
      api,
      const SettingsScreen(),
      settingsGroup: 'Maps and location',
    );
    await tester.tap(find.byType(SwitchListTile));
    await tester.pumpAndSettle();
    await _reveal(tester, 'Save settings');
    await tester.tap(find.text('Save settings'));
    await tester.pumpAndSettle();
    expect(api.savedSettings!.encode(), {
      ..._SettingsApi.company.encode(),
      'defaultLocationRecording': false,
    });
    expect(find.text('Backup and restore'), findsOneWidget);
  });

  testWidgets('billing rule wraps and can be selected at large text', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await _show(tester, _SettingsApi(), const SettingsScreen(), scale: 2);

    await _reveal(tester, 'Hourly billing rule');
    await tester.tap(
      find
          .ancestor(
            of: find.text('Hourly billing rule'),
            matching: find.byType(InputDecorator),
          )
          .first,
    );
    await tester.pumpAndSettle();
    final choice = find.text('Round total time to the nearest hour');
    expect(choice.hitTestable(), findsOneWidget);
    await tester.tap(choice);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });

  testWidgets('Settings opens the encrypted backup export screen', (
    tester,
  ) async {
    await _show(
      tester,
      _SettingsApi(),
      const SettingsScreen(),
      settingsGroup: 'Backup and restore',
    );
    await _reveal(tester, 'Export encrypted backup');
    await tester.tap(find.byKey(const ValueKey('settings-export-backup')));
    await tester.pumpAndSettle();

    expect(find.byType(BackupExportScreen), findsOneWidget);
    expect(
      find.descendant(
        of: find.descendant(
          of: find.byType(BackupExportScreen),
          matching: find.byType(AppBar),
        ),
        matching: find.text('Create encrypted backup'),
      ),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('invoice style preview uses the selected style and sample data', (
    tester,
  ) async {
    final reports = _PreviewReportApi();
    await _show(
      tester,
      _SettingsApi(),
      const SettingsScreen(),
      reportApi: reports,
    );
    await _reveal(tester, 'Invoice style');
    await tester.tap(find.byType(DropdownButtonFormField<String>).last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Classic').last);
    await tester.pumpAndSettle();
    await _reveal(tester, 'Preview invoice');
    await tester.tap(find.text('Preview invoice'));
    await tester.pumpAndSettle();
    expect(find.byType(InvoiceStylePreviewScreen), findsOneWidget);
    expect(
      find.text(
        englishCopy(AppMessage.invoiceStyleSampleTitle, {
          'style': englishCopy(AppMessage.invoiceStyleClassic),
        }),
      ),
      findsOneWidget,
    );
    expect(
      find.text(englishCopy(AppMessage.invoiceStylePreviewDisclaimer)),
      findsOneWidget,
    );
    expect(find.text('Page 1 of 1'), findsOneWidget);
    expect(reports.styles, ['CLASSIC']);
    // The native sample document follows the app language, not the phone default.
    expect(reports.languages, ['en']);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'invalid receivables address keeps the draft and corrected address saves',
    (tester) async {
      final api = _SettingsApi();
      await _show(tester, api, const SettingsScreen());
      const label = 'Accounts receivable email (optional)';
      await _reveal(tester, label);
      await tester.enterText(
        find.widgetWithText(TextField, label),
        'accounts@example.test,other@example.test',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings, isNull);
      await _reveal(tester, label);
      final field = tester.widget<TextField>(
        find.widgetWithText(TextField, label),
      );
      expect(
        field.controller!.text,
        'accounts@example.test,other@example.test',
      );
      expect(field.decoration!.errorText, contains('one email address'));
      await tester.enterText(
        find.widgetWithText(TextField, label),
        'accounts@example.test',
      );
      FocusManager.instance.primaryFocus?.unfocus();
      await tester.pumpAndSettle();
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings!.receivablesEmail, 'accounts@example.test');
      expect(
        api.savedSettings!.companyEmail,
        _SettingsApi.company.companyEmail,
      );
      expect(tester.takeException(), isNull);
    },
  );
  test('receivables codec and validation retain optional fallback and one recipient', () {
    final encoded = _SettingsApi.company.encode();
    encoded['fractionDigits'] = 2;
    expect(CompanySettings.decode(encoded).receivablesEmail, isEmpty);
    expect(
      CompanySettings.decode(encoded).hourlyBillingMode,
      minimumThenExactBilling,
    );
    expect(CompanySettings.decode(encoded).minimumBillableHours, '0');
    expect(CompanySettings.decode(encoded).minimumTaskFeeMinor, '0');
    expect(CompanySettings.decode(encoded).defaultBillingMode, 'HOURLY');
    expect(
      CompanySettings.decode({
        ...encoded,
        'defaultBillingMode': combinedBillingMode,
      }).encode()['defaultBillingMode'],
      combinedBillingMode,
    );
    expect(
      CompanySettings.decode({
        ...encoded,
        'receivablesEmail': 'accounts@example.test',
        'hourlyBillingMode': roundTotalUpBilling,
        'minimumBillableHours': '1.25',
        'minimumTaskFeeMinor': '2500',
      }).encode()['receivablesEmail'],
      'accounts@example.test',
    );
    expect(isValidAccountingEmail(''), isTrue);
    expect(isValidAccountingEmail(' accounts@example.test '), isTrue);
    for (final value in [
      'bad',
      'a@example.test;b@example.test',
      'a@example.test\nBcc:b@example.test',
      'a@example.test\u0000',
    ]) {
      expect(isValidAccountingEmail(value), isFalse);
    }
  });
  testWidgets(
    'invalid global tax keeps the draft and corrected percentage saves exactly',
    (tester) async {
      final api = _SettingsApi();
      await _show(tester, api, const SettingsScreen());
      await _reveal(tester, 'Default tax (%)');
      await tester.enterText(
        find.widgetWithText(TextField, 'Default tax (%)'),
        '100.0001',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings, isNull);
      await _reveal(tester, 'Default tax (%)');
      final field = tester.widget<TextField>(
        find.widgetWithText(TextField, 'Default tax (%)'),
      );
      expect(field.controller!.text, '100.0001');
      expect(field.decoration!.errorText, contains('between 0 and 100'));
      await tester.enterText(
        find.widgetWithText(TextField, 'Default tax (%)'),
        '7.5',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings!.defaultTaxUnits, 75000);
      expect(api.savedSettings!.companyName, _SettingsApi.company.companyName);
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets('main settings saves the default billing mode for new jobs', (
    tester,
  ) async {
    final api = _SettingsApi();
    await _show(tester, api, const SettingsScreen());
    await _reveal(tester, 'Default billing mode');
    await tester.tap(
      find
          .ancestor(
            of: find.text('Default billing mode'),
            matching: find.byType(DropdownButtonFormField<String>),
          )
          .first,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Hourly + per task').last);
    await tester.pumpAndSettle();
    await _reveal(tester, 'Save settings');
    await tester.tap(find.text('Save settings'));
    await tester.pumpAndSettle();
    expect(api.savedSettings!.defaultBillingMode, combinedBillingMode);
    expect(api.savedSettings!.companyName, _SettingsApi.company.companyName);
    expect(tester.takeException(), isNull);
  });

  testWidgets('job uses combined billing and saves both bases', (tester) async {
    final api = _SettingsApi();
    await _show(tester, api, const JobSettingsScreen(jobId: 'job'));
    await tester.tap(find.text('Hourly + per task'));
    await tester.pumpAndSettle();
    expect(
      find.textContaining('plus completed billable task prices'),
      findsOneWidget,
    );
    await _reveal(tester, 'Save job settings');
    await tester.tap(find.text('Save job settings'));
    await tester.pumpAndSettle();
    expect(api.savedJob!.mode, combinedBillingMode);
    expect(tester.takeException(), isNull);
  });

  testWidgets('job tax can explicitly override a nonzero default with zero', (
    tester,
  ) async {
    final api = _SettingsApi();
    await _show(tester, api, const JobSettingsScreen(jobId: 'job'));
    await _reveal(tester, 'Use default tax rate');
    expect(find.text('7.5% of the invoice subtotal'), findsOneWidget);
    await tester.tap(find.text('Use default tax rate'));
    await tester.pumpAndSettle();
    await _reveal(tester, 'Job tax (%)');
    await tester.enterText(find.widgetWithText(TextField, 'Job tax (%)'), '-1');
    await _reveal(tester, 'Save job settings');
    await tester.tap(find.text('Save job settings'));
    await tester.pumpAndSettle();
    expect(api.savedJob, isNull);
    await _reveal(tester, 'Job tax (%)');
    expect(
      tester
          .widget<TextField>(find.widgetWithText(TextField, 'Job tax (%)'))
          .decoration!
          .errorText,
      isNotNull,
    );
    await tester.enterText(find.widgetWithText(TextField, 'Job tax (%)'), '0');
    await _reveal(tester, 'Save job settings');
    await tester.tap(find.text('Save job settings'));
    await tester.pumpAndSettle();
    expect(api.savedJob!.taxUnits, 0);
    expect(api.savedJob!.encode()['taxUnits'], 0);
    expect(tester.takeException(), isNull);
  });
  testWidgets(
    'main settings survives a committed native version event before its save reply',
    (tester) async {
      final events = StreamController<int>();
      addTearDown(events.close);
      final reply = Completer<TimerOutcome>();
      final api = _SettingsApi()
        ..onSave = () {
          events.add(2);
          return reply.future;
        };
      await _show(
        tester,
        api,
        const SettingsScreen(),
        timer: _Timer(events.stream),
      );
      await _reveal(tester, 'Default hourly rate (US Dollar)');
      await tester.enterText(
        find.widgetWithText(TextField, 'Default hourly rate (US Dollar)'),
        '123.45',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));
      expect(find.text('Business and invoices'), findsOneWidget);
      expect(api.savedSettings!.defaultHourlyMinor, '12345');
      reply.complete(const TimerOutcome(2, null));
      await tester.pumpAndSettle();
      expect(find.text('Settings'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets(
    'both email template errors are inline and block save until corrected',
    (tester) async {
      final api = _SettingsApi();
      await _show(tester, api, const SettingsScreen());
      await _reveal(tester, 'Email subject template');
      await tester.enterText(
        find.widgetWithText(TextField, 'Email subject template'),
        'Invoice {unknown}',
      );
      await _reveal(tester, 'Email body template');
      await tester.enterText(
        find.widgetWithText(TextField, 'Email body template'),
        'Hello {customer_name',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings, isNull);
      expect(
        find.text(englishCopy(AppMessage.invoiceEmailFixTemplates)),
        findsOneWidget,
      );
      await _reveal(tester, 'Email subject template');
      expect(
        tester
            .widget<TextField>(
              find.widgetWithText(TextField, 'Email subject template'),
            )
            .decoration!
            .errorText,
        contains('unknown placeholder'),
      );
      await tester.enterText(
        find.widgetWithText(TextField, 'Email subject template'),
        'Invoice {invoice_number}',
      );
      await _reveal(tester, 'Email body template');
      expect(
        tester
            .widget<TextField>(
              find.widgetWithText(TextField, 'Email body template'),
            )
            .decoration!
            .errorText,
        contains('unfinished placeholder'),
      );
      await tester.enterText(
        find.widgetWithText(TextField, 'Email body template'),
        'Hello {customer_name},\n{company_name}',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings!.emailSubject, 'Invoice {invoice_number}');
      expect(
        api.savedSettings!.emailBody,
        'Hello {customer_name},\n{company_name}',
      );
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets(
    'global hourly amount persists as exact minor units with company templates',
    (tester) async {
      final api = _SettingsApi();
      await _show(tester, api, const SettingsScreen());
      await _reveal(tester, 'Default hourly rate (US Dollar)');
      await tester.enterText(
        find.widgetWithText(TextField, 'Default hourly rate (US Dollar)'),
        '1234.56',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings!.defaultHourlyMinor, '123456');
      expect(api.savedSettings!.companyName, 'Riverside Studio');
      expect(api.savedSettings!.emailBody, _SettingsApi.company.emailBody);
      expect(api.savedSettings!.invoiceStyle, 'MODERN');
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets('currency symbol subfield saves a selected world symbol', (
    tester,
  ) async {
    final api = _SettingsApi();
    await _show(tester, api, const SettingsScreen());
    await _reveal(tester, 'Currency symbol');
    final field = find.ancestor(
      of: find.text('Currency symbol'),
      matching: find.byType(DropdownButtonFormField<String>),
    );
    expect(field, findsOneWidget);
    await tester.tap(field);
    await tester.pumpAndSettle();
    final option = find.text('؋ — Afghan Afghani (AFN)');
    if (option.evaluate().isEmpty) {
      await tester.scrollUntilVisible(
        option,
        120,
        scrollable: find.byType(Scrollable).last,
      );
    }
    await tester.tap(option.last);
    await tester.pumpAndSettle();
    await _reveal(tester, 'Save settings');
    await tester.tap(find.text('Save settings'));
    await tester.pumpAndSettle();
    expect(api.savedSettings!.currencySymbols, {'USD': '؋'});
    expect(tester.takeException(), isNull);
  });

  test('company settings wire round trips currency symbol overrides', () {
    const settings = CompanySettings(
      currency: 'USD',
      currencySymbols: {'USD': 'US\$'},
      digits: 2,
      defaultHourlyMinor: null,
      companyName: 'Riverside Studio',
      companyEmail: 'billing@example.test',
      companyPhone: '',
      companyAddress: '',
      companyWebsite: '',
      invoiceHeader: '',
      invoiceFooter: '',
      invoiceStyle: 'MODERN',
      emailSubject: 'Invoice {invoice_number}',
      emailBody: 'Hello {customer_name}',
    );
    final encoded = settings.encode();
    expect(encoded['currencySymbols'], {'USD': 'US\$'});
    final decoded = CompanySettings.decode({...encoded, 'fractionDigits': 2});
    expect(decoded.currencySymbols, {'USD': 'US\$'});
  });
  testWidgets(
    'global invoice billing policy validates and saves exact settings',
    (tester) async {
      final api = _SettingsApi();
      await _show(tester, api, const SettingsScreen());
      await _reveal(tester, 'Minimum billable hours');
      await tester.enterText(
        find.widgetWithText(TextField, 'Minimum billable hours'),
        '1e2',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings, isNull);
      await _reveal(tester, 'Minimum billable hours');
      expect(
        tester
            .widget<TextField>(
              find.widgetWithText(TextField, 'Minimum billable hours'),
            )
            .decoration!
            .errorText,
        isNotNull,
      );

      await tester.enterText(
        find.widgetWithText(TextField, 'Minimum billable hours'),
        '1.250000',
      );
      await _reveal(tester, 'Hourly billing rule');
      await tester.tap(
        find
            .ancestor(
              of: find.text('Hourly billing rule'),
              matching: find.byType(DropdownButtonFormField<String>),
            )
            .first,
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('Round total time to the nearest hour').last);
      await tester.pumpAndSettle();
      await _reveal(tester, 'Minimum per-task invoice fee (US Dollar)');
      await tester.enterText(
        find.widgetWithText(
          TextField,
          'Minimum per-task invoice fee (US Dollar)',
        ),
        '25.00',
      );
      await _reveal(tester, 'Save settings');
      await tester.tap(find.text('Save settings'));
      await tester.pumpAndSettle();
      expect(api.savedSettings!.hourlyBillingMode, roundTotalUpBilling);
      expect(api.savedSettings!.minimumBillableHours, '1.25');
      expect(api.savedSettings!.minimumTaskFeeMinor, '2500');
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets(
    'customer editing and archiving preserve independent contact identity',
    (tester) async {
      final api = _SettingsApi();
      await _show(
        tester,
        api,
        const CustomerEditor(customer: _SettingsApi.contact),
      );
      await tester.enterText(
        find.widgetWithText(TextField, 'Email'),
        'changed@example.test',
      );
      await _reveal(tester, 'Archive customer');
      await tester.tap(find.text('Archive customer'));
      await tester.pumpAndSettle();
      await _reveal(tester, englishCopy(AppMessage.save));
      await tester.tap(find.text(englishCopy(AppMessage.save)));
      await tester.pumpAndSettle();
      expect(api.savedCustomer!.id, 'customer');
      expect(api.savedCustomer!.email, 'changed@example.test');
      expect(api.savedCustomer!.archived, isTrue);
      expect(api.savedJob, isNull);
    },
  );
  testWidgets(
    'job uses task billing and a job-only email override without editing customer',
    (tester) async {
      final api = _SettingsApi();
      await _show(tester, api, const JobSettingsScreen(jobId: 'job'));
      await tester.tap(find.text('Per task'));
      await tester.pumpAndSettle();
      await _reveal(tester, 'Use customer email');
      await tester.tap(find.text('Use customer email'));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.widgetWithText(TextField, 'Customer email for this job'),
        'job@example.test',
      );
      await _reveal(tester, 'Save job settings');
      await tester.tap(find.text('Save job settings'));
      await tester.pumpAndSettle();
      expect(api.savedJob!.mode, 'TASK');
      expect(api.savedJob!.emailOverride, 'job@example.test');
      expect(api.savedJob!.rate, isNull);
      expect(api.savedJob!.taxUnits, isNull);
      expect(api.savedCustomer, isNull);
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets('job can override each invoice billing default independently', (
    tester,
  ) async {
    final api = _SettingsApi();
    await _show(tester, api, const JobSettingsScreen(jobId: 'job'));
    await _reveal(tester, 'Use default hourly billing rule');
    await tester.tap(find.text('Use default hourly billing rule'));
    await tester.pumpAndSettle();
    await _reveal(tester, 'Hourly billing rule');
    await tester.tap(
      find
          .ancestor(
            of: find.text('Hourly billing rule'),
            matching: find.byType(DropdownButtonFormField<String>),
          )
          .first,
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Round total time to the nearest hour').last);
    await tester.pumpAndSettle();

    await _reveal(tester, 'Use default minimum billable hours');
    await tester.tap(find.text('Use default minimum billable hours'));
    await tester.pumpAndSettle();
    await _reveal(tester, 'Minimum billable hours for this job');
    await tester.enterText(
      find.widgetWithText(TextField, 'Minimum billable hours for this job'),
      '2',
    );

    await _reveal(tester, 'Use default minimum per-task fee');
    await tester.tap(find.text('Use default minimum per-task fee'));
    await tester.pumpAndSettle();
    await _reveal(tester, 'Minimum task-rate invoice fee (US Dollar)');
    await tester.enterText(
      find.widgetWithText(
        TextField,
        'Minimum task-rate invoice fee (US Dollar)',
      ),
      '50.00',
    );
    await _reveal(tester, 'Save job settings');
    await tester.tap(find.text('Save job settings'));
    await tester.pumpAndSettle();
    expect(api.savedJob!.hourlyBillingMode, roundTotalUpBilling);
    expect(api.savedJob!.minimumBillableHours, '2');
    expect(api.savedJob!.minimumTaskFeeMinor, '5000');
    expect(tester.takeException(), isNull);
  });
  for (final dark in [false, true]) {
    testWidgets(
      'render settings customers and billing ${dark ? 'dark' : 'light'}',
      (tester) async {
        await tester.runAsync(loadMapPreviewFonts);
        tester.view.physicalSize = const Size(420, 920);
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);
        final api = _SettingsApi();
        for (final (name, screen) in [
          ('settings', const SettingsScreen()),
          ('customers', const CustomersScreen()),
          ('job-billing', const JobSettingsScreen(jobId: 'job')),
        ]) {
          await tester.pumpWidget(const SizedBox.shrink());
          await tester.pump();
          final boundary = GlobalKey();
          await _show(
            tester,
            api,
            screen,
            dark: dark,
            boundary: boundary,
            settingsGroup: null,
          );
          await tester.runAsync(() async {
            final image =
                await (boundary.currentContext!.findRenderObject()!
                        as RenderRepaintBoundary)
                    .toImage(pixelRatio: 2);
            final bytes = await image.toByteData(
              format: ui.ImageByteFormat.png,
            );
            Directory('build/ui-preview').createSync(recursive: true);
            await File(
              'build/ui-preview/clockrove-$name-${dark ? 'dark' : 'light'}.png',
            ).writeAsBytes(bytes!.buffer.asUint8List());
            image.dispose();
          });
          expect(tester.takeException(), isNull);
        }
      },
    );
  }
  testWidgets('job billing remains scrollable at large text', (tester) async {
    final api = _SettingsApi();
    await _show(tester, api, const JobSettingsScreen(jobId: 'job'), scale: 2);
    await _reveal(tester, 'Save job settings');
    expect(tester.takeException(), isNull);
  });
}
