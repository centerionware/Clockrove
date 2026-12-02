import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../automation/automation_screen.dart';
import '../l10n/app_localizations.dart';
import '../navigation/destination_row.dart';
import '../tracking/history_screen.dart';
import 'board/board_view.dart';
import 'business_api.dart';
import 'invoice_history_screen.dart';
import 'job_settings_screen.dart';
import 'quote_screens.dart';
import 'report_screen.dart';

export 'board/board_view.dart' show JobBoardScreen;

class JobScreen extends ConsumerWidget {
  const JobScreen({super.key, required this.jobId, required this.jobName});

  final String jobId;
  final String jobName;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final name = ref.watch(boardProvider(jobId)).value?.name ?? jobName;
    Widget destination(IconData icon, AppMessage label, Widget screen) =>
        DestinationRow(
          icon: icon,
          label: label.of(context),
          onTap: () =>
              Navigator.of(context)
                  .push(MaterialPageRoute<void>(builder: (_) => screen)),
        );
    return Scaffold(
      appBar: AppBar(title: Text(name)),
      body: SafeArea(
        child: ListView(
          children: [
            destination(
              Icons.history,
              AppMessage.historyListTitle,
              HistoryScreen(jobId: jobId, jobName: name),
            ),
            destination(
              Icons.view_kanban_outlined,
              AppMessage.boardTitle,
              JobBoardScreen(jobId: jobId, jobName: name),
            ),
            destination(
              Icons.bar_chart,
              AppMessage.workReport,
              ReportScreen(jobId: jobId),
            ),
            destination(
              Icons.description_outlined,
              AppMessage.quotes,
              QuotesScreen(jobId: jobId, jobName: name),
            ),
            destination(
              Icons.receipt_long,
              AppMessage.invoices,
              InvoiceHistory(jobId: jobId),
            ),
            destination(
              Icons.location_on_outlined,
              AppMessage.automationTitle,
              AutomationScreen(jobId: jobId, jobName: name),
            ),
            destination(
              Icons.settings_outlined,
              AppMessage.jobSettings,
              JobSettingsScreen(jobId: jobId),
            ),
          ],
        ),
      ),
    );
  }
}
