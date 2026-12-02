import 'dart:convert';

import 'package:clockrove/business/job_screen.dart';
import 'package:clockrove/business/quote_api.dart';
import 'package:clockrove/business/quote_detail_screen.dart';
import 'package:clockrove/business/quote_scope_api.dart';
import 'package:clockrove/business/quote_scope_form_screen.dart';
import 'package:clockrove/business/quote_scope_screen.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'support/localized_copy.dart';

QuoteScopeData _data({int version = 7, bool accepted = true}) =>
    QuoteScopeData({
      'version': version,
      'issued': {
        'quoteId': 'quote',
        'revision': 1,
        'number': 'Q-1000',
        'created': 1793494800000,
        'decision': accepted ? 'ACCEPTED' : null,
        'decisionNote': 'Explicit synthetic local acceptance',
        'payload': jsonEncode({
          'draft': {
            'id': 'quote',
            'title': 'Tile installation',
            'currency': 'USD',
            'taxUnits': 75000,
            'customerId': null,
            'jobId': null,
            'validUntil': null,
            'terms': '',
            'notes': '',
            'lines': [
              {
                'id': 'tile',
                'title': 'Install tile',
                'detail': '',
                'kind': 'ITEM',
                'quantity': '260000',
                'unitPrice': '1250',
              },
            ],
          },
          'total': '349.38',
          'subtotal': '325.00',
          'tax': '24.38',
          'customer': 'Synthetic customer',
          'digits': 2,
        }),
      },
      'latestRevision': 1,
      'linkedLines': <String>[],
      'bindings': <Object?>[],
      'jobs': <Object?>[],
      'target': null,
      'tasks': <Object?>[],
    });

class _Scope extends QuoteScopeApi {
  bool failRead = false;
  bool initiallyAccepted = true;
  final reads = <(String, int)>[];
  final calls = <({String id, int version, QuoteScopeDraft draft})>[];
  @override
  Future<QuoteScopeData> read(
    String quoteId,
    int revision, {
    String? jobId,
  }) async {
    if (failRead) {
      throw StateError('Synthetic read failure');
    }
    reads.add((quoteId, revision));
    return _data(
      version: calls.isEmpty ? 7 : 8,
      accepted: initiallyAccepted || calls.isNotEmpty,
    );
  }

  @override
  Future<TimerOutcome> apply(
    String id,
    int version,
    QuoteScopeDraft draft,
  ) async {
    calls.add((id: id, version: version, draft: draft));
    if (calls.length == 1) {
      throw StateError('Synthetic committed response lost');
    }
    return const TimerOutcome(8, null);
  }
}

class _ConversionQuotes extends QuoteApi {
  @override
  Future<List<QuoteHistoryEntry>> history(String id, {int? before}) async => [];
}

Future<void> _show(WidgetTester tester, _Scope api) async {
  tester.view.physicalSize = const Size(1000, 1600);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  await tester.pumpWidget(
    ProviderScope(
      overrides: [quoteScopeApiProvider.overrideWithValue(api)],
      child: const MaterialApp(
        home: QuoteScopeScreen(quoteId: 'quote', revision: 1),
      ),
    ),
  );
  await tester.pumpAndSettle();
  await tester.tap(find.text('Review group plan'));
  await tester.pumpAndSettle();
  await tester.enterText(
    find.widgetWithText(TextFormField, 'Private scope review note'),
    'Reviewed exact installation scope',
  );
}

void main() {
  testWidgets(
    'conversion keeps its reviewed job identity when a reply is lost',
    (tester) async {
      final api = _Scope()..initiallyAccepted = false;
      tester.view.physicalSize = const Size(1000, 1600);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            quoteApiProvider.overrideWithValue(_ConversionQuotes()),
            quoteScopeApiProvider.overrideWithValue(api),
            quoteProvider('quote').overrideWith(
              (ref) async => QuoteData(
                api.calls.isEmpty ? 7 : 8,
                null,
                _data(accepted: api.calls.isNotEmpty).issued,
                today: '2026-11-01',
                timezone: 'UTC',
              ),
            ),
          ],
          child: const MaterialApp(home: QuoteDetailScreen(quoteId: 'quote')),
        ),
      );
      await tester.pumpAndSettle();
      final convert = find.text('Accept and create job');
      await tester.scrollUntilVisible(
        convert,
        300,
        scrollable: find
            .descendant(
              of: find.byType(QuoteDetailScreen),
              matching: find.byType(Scrollable),
            )
            .first,
      );
      await tester.tap(convert);
      await tester.pumpAndSettle();
      expect(api.reads.first, ('quote', 1));
      final review = find.text('Review selected plan');
      await tester.scrollUntilVisible(
        review,
        400,
        scrollable: find
            .descendant(
              of: find.byType(QuoteScopeFormScreen),
              matching: find.byType(Scrollable),
            )
            .first,
      );
      await tester.tap(review);
      await tester.pumpAndSettle();
      expect(
        find.widgetWithText(AlertDialog, 'Accept and create job'),
        findsOneWidget,
      );
      expect(api.calls, isEmpty);
      await tester.tap(find.text('Confirm review'));
      await tester.pumpAndSettle();
      final apply = find.text('Accept and create job');
      await tester.ensureVisible(apply);
      await tester.tap(apply);
      await tester.pumpAndSettle();
      expect(find.byType(JobScreen), findsNothing);
      expect(api.calls.single.draft.acceptRevision, isTrue);
      final original = api.calls.single;
      await tester.ensureVisible(find.text('Retry same operation'));
      await tester.tap(find.text('Retry same operation'));
      await tester.pumpAndSettle();
      expect(api.calls.last.id, original.id);
      final job = tester.widget<JobScreen>(find.byType(JobScreen));
      expect(job.jobId, original.draft.jobId);
      expect(job.jobName, 'Tile installation');
      expect(api.calls, hasLength(2));
      await tester.pageBack();
      await tester.pumpAndSettle();
      expect(find.byType(QuoteDetailScreen), findsOneWidget);
      expect(find.text('Q-1000'), findsOneWidget);
    },
  );
  testWidgets(
    'scope review can be cancelled and lost outcome retries identical reviewed command',
    (tester) async {
      final api = _Scope();
      await _show(tester, api);
      await tester.ensureVisible(find.text('Review selected plan'));
      await tester.tap(find.text('Review selected plan'));
      await tester.pumpAndSettle();
      expect(find.text('Apply this reviewed plan?'), findsOneWidget);
      expect(api.calls, isEmpty);
      await tester.tap(find.text('Keep editing'));
      await tester.pumpAndSettle();
      expect(api.calls, isEmpty);
      await tester.tap(find.text('Review selected plan'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Confirm review'));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text('Apply reviewed plan'));
      await tester.tap(find.text('Apply reviewed plan'));
      await tester.pumpAndSettle();
      expect(api.calls, hasLength(1));
      final first = api.calls.single;
      expect(first.version, 7);
      expect(first.draft.items.single.lineId, 'tile');
      expect(first.draft.newJobName, 'Tile installation · tasks');
      expect(first.draft.items.single.existing, isFalse);
      await tester.pageBack();
      await tester.pumpAndSettle();
      expect(find.text('Review scope plan'), findsOneWidget);
      await tester.tap(find.text('Retry same operation'));
      await tester.pumpAndSettle();
      expect(api.calls, hasLength(2));
      expect(api.calls.last.id, first.id);
      expect(api.calls.last.version, first.version);
      expect(identical(api.calls.last.draft, first.draft), isTrue);
      expect(
        find.text(englishCopy(AppMessage.quoteScopeReviewGroupPlan)),
        findsOneWidget,
      );
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'failed scope refresh retains note and blocks review until successful read',
    (tester) async {
      final api = _Scope();
      await _show(tester, api);
      api.failRead = true;
      await tester.tap(find.byTooltip('Refresh scope review data'));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text('Review selected plan'));
      expect(
        tester
            .widget<OutlinedButton>(
              find.widgetWithText(OutlinedButton, 'Review selected plan'),
            )
            .onPressed,
        isNull,
      );
      expect(
        tester
            .widget<TextFormField>(
              find.widgetWithText(TextFormField, 'Private scope review note'),
            )
            .controller!
            .text,
        'Reviewed exact installation scope',
      );
      expect(api.calls, isEmpty);
      api.failRead = false;
      await tester.tap(find.byTooltip('Refresh scope review data'));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text('Review selected plan'));
      await tester.tap(find.text('Review selected plan'));
      await tester.pumpAndSettle();
      expect(find.text('Apply this reviewed plan?'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
}
