import 'package:material_ui/material_ui.dart';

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

enum WorkspaceTab {
  time(Icons.schedule, AppMessage.navTime),
  jobs(Icons.work_outline, AppMessage.jobs),
  quotes(Icons.description_outlined, AppMessage.quotes),
  reports(Icons.bar_chart, AppMessage.reports),
  more(Icons.apps, AppMessage.navMore);

  const WorkspaceTab(this.icon, this.label);
  final IconData icon;
  final AppMessage label;

  Widget screen() => switch (this) {
    WorkspaceTab.time => const TimerScreen(),
    WorkspaceTab.jobs => const TimerScreen(jobsOnly: true),
    WorkspaceTab.quotes => const QuotesScreen(),
    WorkspaceTab.reports => const ReportScreen(),
    WorkspaceTab.more => const _MoreScreen(),
  };
}

class WorkspaceShell extends StatefulWidget {
  const WorkspaceShell({super.key});

  @override
  State<WorkspaceShell> createState() => _WorkspaceShellState();
}

class _WorkspaceShellState extends State<WorkspaceShell> {
  var current = WorkspaceTab.time;
  final visited = {WorkspaceTab.time};

  void select(WorkspaceTab value) {
    setState(() {
      current = value;
      visited.add(value);
    });
  }

  @override
  Widget build(BuildContext context) => PopScope(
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
              child: visited.contains(tab) ? tab.screen() : const SizedBox(),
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
    final style = theme.textTheme.labelLarge!;
    return Material(
      color: theme.colorScheme.surfaceContainer,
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
                                    ? theme.colorScheme.primary
                                    : null,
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
    appBar: AppBar(title: Text(AppMessage.navMore.of(context))),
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
