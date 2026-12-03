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
        bottomNavigationBar: WorkspaceNavigation(
          current: current,
          select: select,
        ),
      ),
    );
  }
}

class WorkspaceNavigation extends StatelessWidget {
  const WorkspaceNavigation({
    super.key,
    required this.current,
    required this.select,
  });
  final WorkspaceTab current;
  final ValueChanged<WorkspaceTab> select;

  Future<void> _choose(BuildContext context) async {
    final tab = await showModalBottomSheet<WorkspaceTab>(
      context: context,
      useSafeArea: true,
      builder: (context) => ListView(
        shrinkWrap: true,
        children: [
          for (final tab in WorkspaceTab.values)
            DestinationRow(
              icon: tab.icon,
              label: tab.label.of(context),
              selected: current == tab,
              onTap: () => Navigator.pop(context, tab),
            ),
        ],
      ),
    );
    if (tab != null && context.mounted) select(tab);
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    // Same tonal fill, outline and elevation as the top-right workspace menu so
    // the bottom bar separates from the page in both light and dark mode.
    final style = theme.textTheme.labelLarge!.copyWith(
      color: colors.onPrimaryContainer,
    );
    return Material(
      color: colors.primaryContainer,
      elevation: 3,
      shadowColor: colors.shadow,
      shape: Border(top: BorderSide(color: colors.primary)),
      child: SafeArea(
        top: false,
        child: LayoutBuilder(
          builder: (context, constraints) {
            double needed = 0;
            for (final tab in WorkspaceTab.values) {
              final painter = TextPainter(
                text: TextSpan(text: tab.label.of(context), style: style),
                textDirection: Directionality.of(context),
                textScaler: MediaQuery.textScalerOf(context),
                locale: Localizations.localeOf(context),
              )..layout();
              needed += 24 + 8 + painter.width.ceil() + 24;
              painter.dispose();
            }
            if (needed > constraints.maxWidth) {
              return DestinationRow(
                icon: Icons.menu,
                label: AppMessage.navMenu.of(context),
                onTap: () => _choose(context),
              );
            }
            return Row(
              mainAxisAlignment: MainAxisAlignment.spaceEvenly,
              children: [
                for (final tab in WorkspaceTab.values)
                  Semantics(
                    container: true,
                    excludeSemantics: true,
                    button: true,
                    label: tab.label.of(context),
                    onTap: () => select(tab),
                    selected: current == tab,
                    child: InkWell(
                      onTap: () => select(tab),
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(minHeight: 48),
                        child: Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 12),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                tab.icon,
                                color: current == tab
                                    ? colors.primary
                                    : colors.onPrimaryContainer,
                              ),
                              const SizedBox(width: 8),
                              Text(tab.label.of(context), style: style),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
              ],
            );
          },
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
