import 'package:clockrove/automation/automation_api.dart';
import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/tracking/history_api.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:flutter_test/flutter_test.dart';

Future<void> seedBackupDocumentFixture() async {
  const jobId = 'ci-document-source';
  final timer = TimerApi();
  final before = await timer.snapshot();
  expect(before.jobs, isEmpty);
  expect(before.running, isNull);
  final created = await timer.createJob(
    id: newBusinessId(),
    version: before.version,
    jobId: jobId,
    name: 'Synthetic restore source',
  );
  expect(created.committed, isTrue);

  final entry = await HistoryApi().create(
    newBusinessId(),
    created.version,
    const HistoryDraft(
      sessionId: 'ci-document-session',
      jobId: jobId,
      start: 1735689600000,
      end: 1735693200000,
      timezone: 'Etc/UTC',
      offsetSeconds: 0,
    ),
  );
  expect(entry.committed, isTrue);

  const automation = AutomationApi();
  final site = await automation.saveSite(
    newAutomationId(),
    entry.version,
    jobId,
    const WorkSite('ci-document-site', 'Synthetic site', 10, 20, 150, true),
  );
  expect(site.committed, isTrue);
  final policy = await automation.saveSettings(
    newAutomationId(),
    site.version,
    jobId,
    const SiteSettings(enabled: true, autoStart: true),
  );
  expect(policy.committed, isTrue);
}
