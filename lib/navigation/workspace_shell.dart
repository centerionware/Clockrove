import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../business/archive_screen.dart';
import '../business/business_financial_report_screen.dart';
import '../business/invoice_history_screen.dart';
import '../business/quote_screens.dart';
import '../business/report_screen.dart';
import '../business/settings_screen.dart';
import '../help/help_screen.dart';
import '../l10n/app_localizations.dart';
import '../tracking/timer_screen.dart';
import 'destination_row.dart';
import 'workspace_menu_button.dart';
import 'workspace_tabs.dart';

Widget _screen(WorkspaceTab tab) => switch (tab) {
  WorkspaceTab.time => const TimerScreen(),
  WorkspaceTab.jobs => const TimerScreen(jobsOnly: true),
  WorkspaceTab.quotes => const QuotesScreen(),
  WorkspaceTab.reports => const ReportScreen(),
  WorkspaceTab.more => const _MoreScreen(),
};

class WorkspaceShell extends ConsumerWidget {
  const WorkspaceShell({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final tabs = ref.watch(workspaceTabProvider);
    final current = tabs.current;
    void select(WorkspaceTab tab) =>
        ref.read(workspaceTabProvider.notifier).select(tab);
    return PopScope(
      canPop: current == WorkspaceTab.time,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) select(WorkspaceTab.time);
      },
      child: Scaffold(
        body: IndexedStack(
          index: current.index,
          children: [
            for (final tab in WorkspaceTab.values)
              TickerMode(
                enabled: tab == current,
                child: tabs.visited.contains(tab)
                    ? _screen(tab)
                    : const SizedBox(),
              ),
          ],
        ),
      ),
    );
  }
}

class _MoreScreen extends StatelessWidget {
  const _MoreScreen();

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(AppMessage.navMore.of(context)),
      actions: const [WorkspaceMenuButton()],
    ),
    body: ListView(
      children: [
        for (final (icon, label, screen) in const [
          (Icons.people_outline, AppMessage.customers, CustomersScreen()),
          (Icons.receipt_long, AppMessage.invoices, InvoiceHistory()),
          (
            Icons.assessment_outlined,
            AppMessage.taxFinances,
            BusinessFinancialReportScreen(),
          ),
          (Icons.archive_outlined, AppMessage.archivedJobs, ArchiveScreen()),
          (Icons.settings_outlined, AppMessage.settings, SettingsScreen()),
          (Icons.help_outline, AppMessage.help, HelpScreen()),
        ])
          DestinationRow(
            icon: icon,
            label: label.of(context),
            onTap: () => Navigator.push(
              context,
              MaterialPageRoute<void>(builder: (_) => screen),
            ),
          ),
      ],
    ),
  );
}
