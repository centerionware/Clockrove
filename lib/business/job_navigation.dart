import 'package:material_ui/material_ui.dart';

import '../automation/automation_screen.dart';
import '../l10n/app_localizations.dart';
import '../navigation/workspace_section.dart';
import '../tracking/history_screen.dart';
import 'board/board_view.dart';
import 'invoice_history_screen.dart';
import 'job_credits_screen.dart';
import 'job_settings_screen.dart';
import 'quote_screens.dart';
import 'report_screen.dart';

/// The shared job destinations used by the job screen and by the contextual
/// navigation shown inside job modals.
List<WorkspaceDestination> jobWorkspaceDestinations(
  BuildContext context, {
  required String jobId,
  required String jobName,
}) => [
  WorkspaceDestination(
    icon: Icons.history,
    label: AppMessage.historyListTitle.of(context),
    builder: (_) => HistoryScreen(jobId: jobId, jobName: jobName),
  ),
  WorkspaceDestination(
    icon: Icons.view_kanban_outlined,
    label: AppMessage.boardTitle.of(context),
    builder: (_) => JobBoardScreen(jobId: jobId, jobName: jobName),
    board: true,
  ),
  WorkspaceDestination(
    icon: Icons.bar_chart,
    label: AppMessage.workReport.of(context),
    builder: (_) => ReportScreen(jobId: jobId),
  ),
  WorkspaceDestination(
    icon: Icons.description_outlined,
    label: AppMessage.quotes.of(context),
    builder: (_) => QuotesScreen(jobId: jobId, jobName: jobName),
  ),
  WorkspaceDestination(
    icon: Icons.receipt_long,
    label: AppMessage.invoices.of(context),
    builder: (_) => InvoiceHistory(jobId: jobId),
  ),
  WorkspaceDestination(
    icon: Icons.account_balance_wallet_outlined,
    label: AppMessage.jobCredits.of(context),
    builder: (_) => JobCreditsScreen(jobId: jobId, jobName: jobName),
  ),
  WorkspaceDestination(
    icon: Icons.location_on_outlined,
    label: AppMessage.automationTitle.of(context),
    builder: (_) => AutomationScreen(jobId: jobId, jobName: jobName),
  ),
  WorkspaceDestination(
    icon: Icons.settings_outlined,
    label: AppMessage.jobSettings.of(context),
    builder: (_) => JobSettingsScreen(jobId: jobId),
  ),
];

WorkspaceSection jobWorkspaceSection(
  BuildContext context, {
  required String jobId,
  required String name,
}) => WorkspaceSection(
  title: AppMessage.workspaceJobSection.format(context, {'name': name}),
  destinations: jobWorkspaceDestinations(
    context,
    jobId: jobId,
    jobName: name,
  ),
);
