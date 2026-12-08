import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../automation/automation_screen.dart';
import '../l10n/app_localizations.dart';
import '../navigation/destination_row.dart';
import '../navigation/workspace_menu_button.dart';
import '../tracking/history_screen.dart';
import 'board/board_view.dart';
import 'business_api.dart';
import 'invoice_history_screen.dart';
import 'job_credits_screen.dart';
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
    return Scaffold(
      appBar: AppBar(title: Text(name), actions: const [WorkspaceMenuButton()]),
      body: SafeArea(
        child: JobDestinations(
          jobId: jobId,
          name: name,
          onSelected: (screen) => Navigator.push<void>(
            context,
            MaterialPageRoute(builder: (_) => screen),
          ),
        ),
      ),
    );
  }
}

class JobDestinations extends StatelessWidget {
  const JobDestinations({
    super.key,
    required this.jobId,
    required this.name,
    required this.onSelected,
    this.boardSelected = false,
  });
  final String jobId, name;
  final ValueChanged<Widget> onSelected;
  final bool boardSelected;
  @override
  Widget build(BuildContext context) {
    Widget destination(IconData icon, AppMessage label, Widget screen) =>
        DestinationRow(
          selected: boardSelected && screen is JobBoardScreen,
          icon: icon,
          label: label.of(context),
          onTap: () => onSelected(screen),
        );
    return ListView(
      shrinkWrap: true,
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
          Icons.account_balance_wallet_outlined,
          AppMessage.jobCredits,
          JobCreditsScreen(jobId: jobId, jobName: name),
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
    );
  }
}
