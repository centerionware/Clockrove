import 'dart:async';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:clockrove/app_theme.dart';
import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/business/business_command.dart';
import 'package:clockrove/business/job_screen.dart';
import 'package:clockrove/business/task_conversation_screen.dart';
import 'package:clockrove/navigation/destination_row.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:clockrove/tracking/timer_providers.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support/localized_copy.dart';
import 'support/map_preview.dart';

class _Timer extends TimerApi {
  @override
  Stream<int> get committedVersions => const Stream.empty();
}

class _BoardApi extends BusinessApi {
  final data = const JobBoard(
    1,
    'job',
    'Riverside renovation',
    'USD',
    2,
    false,
    [
      BoardColumn('todo', 'To do', false),
      BoardColumn('doing', 'Doing', false),
      BoardColumn('done', 'Done', true),
    ],
    [
      TaskCard(
        id: 'tiles',
        columnId: 'todo',
        title: 'Install kitchen tiles',
        description: 'Prepare the surface and lay the tiles.',
        position: 0,
        billable: true,
        currency: 'USD',
        priceMinor: '125000',
        dueDate: '2026-11-20',
        chargeType: 'LABOR',
      ),
      TaskCard(
        id: 'grout',
        columnId: 'todo',
        title: 'Choose grout finish',
        description: '',
        position: 1,
        billable: true,
        currency: 'USD',
      ),
    ],
  );
  @override
  Future<JobBoard> board(String jobId) async => data;
  @override
  Future<TaskConversation> taskConversation(
    String jobId,
    String taskId,
  ) async => TaskConversation(
    version: 1,
    jobId: jobId,
    taskId: taskId,
    archived: false,
    taskAttachments: const [],
    comments: const [],
    events: const [],
  );
}

class _SavingApi extends _BoardApi {
  TaskCard? saved;
  @override
  Future<TimerOutcome> saveCard(String id, JobBoard b, TaskCard c) async {
    saved = c;
    return const TimerOutcome(2, null);
  }
}

class _MovingTimer extends TimerApi {
  final versions = StreamController<int>.broadcast();
  @override
  Stream<int> get committedVersions => versions.stream;
}

class _MovingApi extends _BoardApi {
  int current = 1;
  int? submittedVersion;
  @override
  Future<JobBoard> board(String jobId) async => JobBoard(
    current,
    data.jobId,
    data.name,
    data.currency,
    data.digits,
    data.archived,
    data.columns,
    data.cards,
  );
  @override
  Future<TimerOutcome> moveCard(
    String id,
    JobBoard b,
    TaskCard c,
    String destination,
    int position,
  ) async {
    submittedVersion = b.version;
    return TimerOutcome(current, b.version == current ? null : 'STALE_STATE');
  }
}

Future<void> _show(
  WidgetTester tester, {
  bool dark = false,
  double scale = 1,
  Key? boundary,
  BusinessApi? api,
}) async {
  await tester.pumpWidget(
    RepaintBoundary(
      key: boundary,
      child: ProviderScope(
        overrides: [
          businessApiProvider.overrideWithValue(api ?? _BoardApi()),
          timerApiProvider.overrideWithValue(_Timer()),
        ],
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: dark ? ClockroveTheme.dark() : ClockroveTheme.light(),
          home: MediaQuery(
            data: MediaQueryData.fromView(tester.view)
                .copyWith(textScaler: TextScaler.linear(scale)),
            child: const JobBoardScreen(
              jobId: 'job',
              jobName: 'Riverside renovation',
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('Board waits for initial window metrics then renders its cards', (
    tester,
  ) async {
    final size = ValueNotifier<Size>(Size.zero);
    addTearDown(size.dispose);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          timerApiProvider.overrideWithValue(_Timer()),
          businessApiProvider.overrideWithValue(_BoardApi()),
        ],
        child: MaterialApp(
          home: ValueListenableBuilder<Size>(
            valueListenable: size,
            builder: (context, value, _) => MediaQuery(
              data: MediaQuery.of(context).copyWith(size: value),
              child: const JobBoardScreen(jobId: 'job', jobName: 'Synthetic'),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    expect(find.text('To do'), findsNothing);
    size.value = const Size(390, 844);
    await tester.pumpAndSettle();
    expect(find.text('To do'), findsOneWidget);
    expect(find.text('Install kitchen tiles'), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });
  testWidgets('board shows a labeled conversation destination at large text', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          businessApiProvider.overrideWithValue(_BoardApi()),
          timerApiProvider.overrideWithValue(_Timer()),
        ],
        child: const MaterialApp(
          home: JobBoardScreen(jobId: 'job', jobName: 'Synthetic'),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final conversation = find.descendant(
      of: find.widgetWithText(Card, 'Install kitchen tiles'),
      matching: find.widgetWithText(
        DestinationRow,
        englishCopy(AppMessage.taskConversationTitle),
      ),
    );
    final column = find
        .byWidgetPredicate(
          (widget) =>
              widget is Scrollable &&
              widget.axisDirection == AxisDirection.down,
        )
        .first;
    await tester.scrollUntilVisible(
      conversation.hitTestable(),
      140,
      scrollable: column,
    );
    await tester.pumpAndSettle();
    expect(
      find.descendant(
        of: conversation,
        matching: find.byIcon(Icons.forum_outlined),
      ),
      findsOneWidget,
    );
    await tester.tap(conversation.hitTestable());
    await tester.pumpAndSettle();
    final route = tester.widget<TaskConversationScreen>(
      find.byType(TaskConversationScreen),
    );
    expect(route.jobId, 'job');
    expect(route.taskId, 'tiles');
    expect(tester.takeException(), isNull);
  });

  testWidgets('task move uses the latest board without a confirmation dialog', (
    tester,
  ) async {
    final api = _MovingApi();
    final timer = _MovingTimer();
    addTearDown(timer.versions.close);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          businessApiProvider.overrideWithValue(api),
          timerApiProvider.overrideWithValue(timer),
        ],
        child: MaterialApp(
          theme: ClockroveTheme.light(),
          home: const JobBoardScreen(jobId: 'job', jobName: 'Synthetic'),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip('Task actions').first);
    await tester.pumpAndSettle();
    api.current = 2;
    timer.versions.add(2);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Move to Doing'));
    await tester.pumpAndSettle();
    expect(api.submittedVersion, 2);
    expect(find.byType(AlertDialog), findsNothing);
    expect(tester.takeException(), isNull);
  });

  test('money parsing preserves exact values, blank and explicit zero', () {
    expect(parseMoney('', 2), isNull);
    expect(parseMoney('0', 2), '0');
    expect(parseMoney('.01', 2), '1');
    expect(money(parseMoney('.01', 2)!, 2), '0.01');
    expect(parseMoney('90071992547409.93', 2), '9007199254740993');
    expect(money('9007199254740993', 2), '90071992547409.93');
    expect(parseMoney('123', 0), '123');
    expect(parseMoney('92233720368547758.08', 2), '9223372036854775808');
    expect(
      parseMoney('1234567890123456789012345678.90', 2),
      '123456789012345678901234567890',
    );
    expect(() => parseMoney('1' * 1025, 0), throwsFormatException);
    expect(money('1', 3), '0.001');
    expect(money('-1', 2), '-0.01');
    expect(
      money('123456789012345678901234567890', 2),
      '1234567890123456789012345678.90',
    );
    for (final value in ['-1', 'NaN', '1e2', '1,00', '1.001']) {
      expect(() => parseMoney(value, 2), throwsFormatException);
    }
  });
  test('quantities are positive exact decimals and totals round half up', () {
    expect(parseTaskQuantity('26'), '260000');
    expect(parseTaskQuantity('26.125'), '261250');
    expect(taskQuantity('261250'), '26.125');
    expect(taskAmount('500', '260000'), '13000');
    expect(taskAmount('1', '5000'), '1');
    expect(taskAmount('1', '4999'), '0');
    expect(taskAmount('1', '1'), '0');
    expect(
      taskAmount('9223372036854775807', '9223372036854775807'),
      '8507059173023461584739690778423250',
    );
    expect(taskAmount(null, '10000'), isNull);
    for (final value in [
      '',
      '0',
      '-1',
      'NaN',
      '1e2',
      '1,5',
      '1.00001',
      '922337203685477.5808',
    ]) {
      expect(() => parseTaskQuantity(value), throwsFormatException);
    }
  });
  testWidgets(
    'one existing price field becomes unit price with quantity and calculated total',
    (tester) async {
      await _show(tester);
      await tester.tap(find.text('Install kitchen tiles'));
      await tester.pumpAndSettle();
      final price = find.widgetWithText(
        TextFormField,
        'Unit price (US Dollar)',
      );
      final quantity = find.widgetWithText(TextFormField, 'Quantity');
      expect(price, findsOneWidget);
      expect(
        find.widgetWithText(TextFormField, 'Fixed price (US Dollar)'),
        findsNothing,
      );
      expect(find.byType(TextFormField), findsNWidgets(4));
      await tester.enterText(price, '5.00');
      await tester.enterText(quantity, '26');
      await tester.pumpAndSettle();
      expect(find.text('Task total: \$ 130.00'), findsOneWidget);
      await tester.enterText(quantity, '0');
      await tester.ensureVisible(find.text(englishCopy(AppMessage.save)));
      await tester.tap(find.text(englishCopy(AppMessage.save)));
      await tester.pumpAndSettle();
      expect(
        find.text(englishCopy(AppMessage.quoteQuantityInvalid)),
        findsOneWidget,
      );
      expect(find.text('Install kitchen tiles'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets('saving quantity sends the existing price as unit price', (
    tester,
  ) async {
    final api = _SavingApi();
    await _show(tester, api: api);
    await tester.tap(find.text('Install kitchen tiles'));
    await tester.pumpAndSettle();
    await tester.enterText(
      find.widgetWithText(TextFormField, 'Unit price (US Dollar)'),
      '5.00',
    );
    await tester.enterText(
      find.widgetWithText(TextFormField, 'Quantity'),
      '26',
    );
    final supplies = find.widgetWithText(SwitchListTile, 'Supplies');
    await tester.ensureVisible(supplies);
    await tester.tap(supplies);
    await tester.ensureVisible(find.text(englishCopy(AppMessage.save)));
    await tester.tap(find.text(englishCopy(AppMessage.save)));
    await tester.pumpAndSettle();
    expect(api.saved?.quantityUnits, '260000');
    expect(api.saved?.priceMinor, '500');
    expect(api.saved?.amountMinor, '13000');
    expect(api.saved?.chargeType, 'SUPPLIES');
    expect(find.text('Edit task'), findsNothing);
    expect(tester.takeException(), isNull);
  });
  testWidgets(
    'legacy unclassified tasks require a clear labor or supplies choice',
    (tester) async {
      final api = _SavingApi();
      await _show(tester, api: api);
      await tester.tap(find.text('Choose grout finish'));
      await tester.pumpAndSettle();
      expect(
        find.text('Choose how this existing task is classified for reports.'),
        findsOneWidget,
      );
      await tester.ensureVisible(find.text(englishCopy(AppMessage.save)));
      await tester.tap(find.text(englishCopy(AppMessage.save)));
      await tester.pumpAndSettle();
      expect(
        find.text(englishCopy(AppMessage.boardChooseChargeType)),
        findsOneWidget,
      );
      await tester.tap(find.widgetWithText(ChoiceChip, 'Supplies'));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text(englishCopy(AppMessage.save)));
      await tester.tap(find.text(englishCopy(AppMessage.save)));
      await tester.pumpAndSettle();
      expect(api.saved?.chargeType, 'SUPPLIES');
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets(
    'real board screen exposes pricing, due dates and accessible moves',
    (tester) async {
      await _show(tester);
      expect(find.text('Task board'), findsOneWidget);
      expect(find.text(r'$1,250.00'), findsOneWidget);
      expect(find.text('Due 2026-11-20'), findsOneWidget);
      expect(find.text('Price not set'), findsOneWidget);
      await tester.tap(find.byTooltip('Task actions').first);
      await tester.pumpAndSettle();
      expect(find.text('Move down'), findsOneWidget);
      expect(find.text('Move to Doing'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets(
    'task editor preserves draft after validation and scrolls at large text',
    (tester) async {
      tester.view.physicalSize = const Size(420, 920);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await _show(tester, scale: 2);
      await tester.tap(find.text('Install kitchen tiles'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextFormField).at(2), '1.001');
      await tester.ensureVisible(find.text(englishCopy(AppMessage.save)));
      await tester.tap(find.text(englishCopy(AppMessage.save)));
      await tester.pumpAndSettle();
      expect(
        find.text(englishCopy(AppMessage.paymentAmountFormat, {'digits': '2'})),
        findsOneWidget,
      );
      expect(find.text('Install kitchen tiles'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets('unknown result retries the same closure and prevents leaving', (
    tester,
  ) async {
    var commands = 0;
    var attempts = 0;
    var committed = false;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: BusinessCommand(
            label: 'Save',
            create: () {
              commands++;
              return () async {
                attempts++;
                if (attempts == 1) throw StateError('synthetic response loss');
                return const TimerOutcome(2, null);
              };
            },
            onCommitted: () => committed = true,
          ),
        ),
      ),
    );
    await tester.tap(find.text('Save'));
    await tester.pumpAndSettle();
    expect(find.text('Retry same operation'), findsOneWidget);
    expect(committed, isFalse);
    await tester.tap(find.text('Retry same operation'));
    await tester.pumpAndSettle();
    expect(commands, 1);
    expect(attempts, 2);
    expect(committed, isTrue);
  });
  for (final dark in [false, true]) {
    testWidgets('render task board ${dark ? 'dark' : 'light'}', (tester) async {
      await tester.runAsync(loadMapPreviewFonts);
      tester.view.physicalSize = const Size(420, 920);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final boundary = GlobalKey();
      await _show(tester, dark: dark, boundary: boundary);
      await tester.runAsync(() async {
        final image =
            await (boundary.currentContext!.findRenderObject()!
                    as RenderRepaintBoundary)
                .toImage(pixelRatio: 2);
        final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
        Directory('build/ui-preview').createSync(recursive: true);
        await File(
          'build/ui-preview/clockrove-board-${dark ? 'dark' : 'light'}.png',
        ).writeAsBytes(bytes!.buffer.asUint8List());
        image.dispose();
      });
      await tester.tap(find.text('Install kitchen tiles'));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Unit price (US Dollar)'),
        '5.00',
      );
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Quantity'),
        '26',
      );
      tester.testTextInput.hide();
      await tester.pumpAndSettle();
      expect(find.text('Task total: \$ 130.00'), findsOneWidget);
      await tester.runAsync(
        () => saveMapPreview(
          boundary,
          'clockrove-task-quantity-${dark ? 'dark' : 'light'}',
        ),
      );
      expect(tester.takeException(), isNull);
    });
  }
}
