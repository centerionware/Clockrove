import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/business/job_credit_api.dart';
import 'package:clockrove/business/report_api.dart';
import 'package:clockrove/business/settings_api.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

String _date(DateTime value) =>
    '${value.year.toString().padLeft(4, '0')}-'
    '${value.month.toString().padLeft(2, '0')}-'
    '${value.day.toString().padLeft(2, '0')}';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('credits reduce the next invoices and carry a remainder', (
    tester,
  ) async {
    final settingsApi = const BusinessSettingsApi();
    final timerApi = const TimerApi();
    final businessApi = const BusinessApi();
    final reportApi = const ReportApi();
    final creditApi = const JobCreditApi();
    final suffix = DateTime.now().microsecondsSinceEpoch;
    final jobId = 'credit-job-$suffix';
    final jobName = 'Synthetic credit job $suffix';

    final initial = await settingsApi.read();
    final seeded = await settingsApi.settings(
      'credit-seed-$suffix',
      initial.version,
      CompanySettings.decode({
        ...initial.settings.encode(),
        'fractionDigits': initial.settings.digits,
        'currency': 'USD',
        'defaultTaxUnits': 0,
        'defaultBillingMode': 'TASK',
        'minimumBillableHours': '0',
        'minimumTaskFeeMinor': '0',
      }),
    );
    expect(seeded.committed, isTrue);

    final beforeJob = await timerApi.snapshot();
    final created = await timerApi.createJob(
      id: 'credit-create-$suffix',
      version: beforeJob.version,
      jobId: jobId,
      name: jobName,
    );
    expect(created.committed, isTrue);

    final board = await businessApi.board(jobId);
    final done = board.columns.firstWhere((column) => column.completed);
    final firstTask = await businessApi.saveCard(
      'credit-task-one-$suffix',
      board,
      TaskCard(
        id: 'credit-card-one-$suffix',
        columnId: done.id,
        title: 'Synthetic credit task one',
        description: '',
        position: 0,
        billable: true,
        currency: 'USD',
        priceMinor: '2500',
      ),
    );
    expect(firstTask.committed, isTrue);

    final beforeCredit = await creditApi.read(jobId);
    final recorded = await creditApi.record(
      'credit-add-$suffix',
      beforeCredit.version,
      JobCreditDraft(
        creditId: 'credit-entry-$suffix',
        jobId: jobId,
        amountMinor: '5000',
        received: DateTime.now().millisecondsSinceEpoch,
        timezone: 'UTC',
        method: 'CHECK',
        note: 'Synthetic deposit',
      ),
    );
    expect(recorded.committed, isTrue);
    final funded = await creditApi.read(jobId);
    expect(funded.availableMinor, '5000');
    expect(funded.entries.single.note, 'Synthetic deposit');
    expect(funded.entries.single.method, 'CHECK');

    final context = await reportApi.context(jobIds: [jobId]);
    final selection = ReportSelection(
      _date(DateTime.now().subtract(const Duration(days: 1))),
      _date(DateTime.now()),
      context.timezone,
      [jobId],
    );
    final firstReport = await reportApi.report(selection);
    final firstPrepared = await reportApi.prepare(
      'credit-invoice-one-$suffix',
      firstReport.version,
      'credit-invoice-one-$suffix',
      selection,
      languageTag: 'en',
    );
    expect(firstPrepared.committed, isTrue);
    final firstInvoice = (await reportApi.invoices(jobId)).first;
    expect(firstInvoice.total, '25.00');
    expect(firstInvoice.due, '0');
    expect(firstInvoice.status, 'PAID');
    expect((await creditApi.read(jobId)).availableMinor, '2500');

    final nextBoard = await businessApi.board(jobId);
    final nextDone = nextBoard.columns.firstWhere((column) => column.completed);
    final secondTask = await businessApi.saveCard(
      'credit-task-two-$suffix',
      nextBoard,
      TaskCard(
        id: 'credit-card-two-$suffix',
        columnId: nextDone.id,
        title: 'Synthetic credit task two',
        description: '',
        position: 0,
        billable: true,
        currency: 'USD',
        priceMinor: '3000',
      ),
    );
    expect(secondTask.committed, isTrue);
    final secondReport = await reportApi.report(selection);
    final secondPrepared = await reportApi.prepare(
      'credit-invoice-two-$suffix',
      secondReport.version,
      'credit-invoice-two-$suffix',
      selection,
      languageTag: 'en',
    );
    expect(secondPrepared.committed, isTrue);
    final secondInvoice = (await reportApi.invoices(jobId)).first;
    expect(secondInvoice.total, '30.00');
    expect(secondInvoice.due, '500');
    expect(secondInvoice.status, 'PARTIALLY_PAID');
    expect((await creditApi.read(jobId)).availableMinor, '0');

    final extraId = 'credit-extra-$suffix';
    final beforeExtra = await creditApi.read(jobId);
    final extra = await creditApi.record(
      'credit-extra-add-$suffix',
      beforeExtra.version,
      JobCreditDraft(
        creditId: extraId,
        jobId: jobId,
        amountMinor: '1000',
        received: DateTime.now().millisecondsSinceEpoch,
        timezone: 'UTC',
        method: 'CASH',
        note: 'Synthetic editable credit',
      ),
    );
    expect(extra.committed, isTrue);
    final editable = await creditApi.read(jobId);
    expect(editable.availableMinor, '1000');

    final replacementId = 'credit-extra-edited-$suffix';
    final edited = await creditApi.update(
      'credit-extra-edit-$suffix',
      editable.version,
      extraId,
      JobCreditDraft(
        creditId: replacementId,
        jobId: jobId,
        amountMinor: '2000',
        received: DateTime.now().millisecondsSinceEpoch,
        timezone: 'UTC',
        method: 'ELECTRONIC',
        note: 'Synthetic edited credit',
      ),
    );
    expect(edited.committed, isTrue);
    final afterEdit = await creditApi.read(jobId);
    expect(afterEdit.availableMinor, '2000');
    final editedEntry = afterEdit.entries.singleWhere(
      (entry) => entry.id == replacementId,
    );
    expect(editedEntry.amountMinor, '2000');
    expect(editedEntry.method, 'ELECTRONIC');
    expect(editedEntry.note, 'Synthetic edited credit');
    expect(afterEdit.entries.any((entry) => entry.id == extraId), isFalse);

    final removed = await creditApi.remove(
      'credit-extra-delete-$suffix',
      afterEdit.version,
      replacementId,
    );
    expect(removed.committed, isTrue);
    final afterDelete = await creditApi.read(jobId);
    expect(afterDelete.availableMinor, '0');
    expect(
      afterDelete.entries.any((entry) => entry.id == replacementId),
      isFalse,
    );

    debugPrint(
      'CLOCKROVE_JOB_CREDITS credit=true invoice=true remainder=true edit=true delete=true',
    );
  });
}
