import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../l10n/app_localizations.dart';
import 'destination_row.dart';
import 'workspace_section.dart';

enum WorkspaceTab {
  time(Icons.schedule, AppMessage.navTime),
  jobs(Icons.work_outline, AppMessage.jobs),
  quotes(Icons.description_outlined, AppMessage.quotes),
  reports(Icons.bar_chart, AppMessage.reports),
  more(Icons.apps, AppMessage.navMore);

  const WorkspaceTab(this.icon, this.label);

  final IconData icon;
  final AppMessage label;
}

class WorkspaceTabState {
  const WorkspaceTabState(this.current, this.visited);

  final WorkspaceTab current;
  final Set<WorkspaceTab> visited;
}

class WorkspaceTabs extends Notifier<WorkspaceTabState> {
  @override
  WorkspaceTabState build() =>
      const WorkspaceTabState(WorkspaceTab.time, {WorkspaceTab.time});

  void select(WorkspaceTab tab) =>
      state = WorkspaceTabState(tab, {...state.visited, tab});
}

final workspaceTabProvider = NotifierProvider<WorkspaceTabs, WorkspaceTabState>(
  WorkspaceTabs.new,
);

/// Hosts the workspace shell and every screen opened from its tabs.
final rootNavigatorKey = GlobalKey<NavigatorState>();

/// Counts the workspace routes so a tab switch can stop when a screen keeps
/// itself open to confirm discarding work or finishing a pending action.
class WorkspaceRouteObserver extends NavigatorObserver {
  int depth = 0;

  @override
  void didPush(Route<dynamic> route, Route<dynamic>? previousRoute) => depth++;

  @override
  void didPop(Route<dynamic> route, Route<dynamic>? previousRoute) => depth--;

  @override
  void didRemove(Route<dynamic> route, Route<dynamic>? previousRoute) =>
      depth--;
}

final workspaceRouteObserver = WorkspaceRouteObserver();

/// Lets a screen ask the workspace to switch tabs.
class WorkspaceNavigationScope extends InheritedWidget {
  const WorkspaceNavigationScope({
    super.key,
    required this.current,
    required this.select,
    required super.child,
  });

  final WorkspaceTab current;
  final ValueChanged<WorkspaceTab> select;

  static WorkspaceNavigationScope? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<WorkspaceNavigationScope>();

  @override
  bool updateShouldNotify(WorkspaceNavigationScope oldWidget) =>
      current != oldWidget.current;
}

/// Provides the tab switcher and bottom navigation above the navigator so every
/// screen shows the same navigation controls.
class WorkspaceNavigationHost extends ConsumerWidget {
  const WorkspaceNavigationHost({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context, WidgetRef ref) => WorkspaceNavigationScope(
    current: ref.watch(workspaceTabProvider).current,
    select: (tab) => _select(ref, tab),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Expanded(
          // The bar below owns the bottom system inset. Route content must not
          // reserve it again, and side insets still keep content clear of a
          // display cutout.
          child: MediaQuery.removePadding(
            context: context,
            removeBottom: true,
            child: SafeArea(top: false, bottom: false, child: child),
          ),
        ),
        const WorkspaceNavigation(),
      ],
    ),
  );

  Future<void> _select(WidgetRef ref, WorkspaceTab tab) async {
    final tabs = ref.read(workspaceTabProvider.notifier);
    final navigator = rootNavigatorKey.currentState;
    while (navigator != null && navigator.canPop()) {
      final depth = workspaceRouteObserver.depth;
      await navigator.maybePop();
      if (workspaceRouteObserver.depth >= depth) return;
    }
    tabs.select(tab);
  }
}

/// The bottom workspace navigation bar. It stays above the navigator so every
/// screen keeps the same tab controls and compact menu.
class WorkspaceNavigation extends ConsumerWidget {
  const WorkspaceNavigation({super.key});

  Future<void> _choose(
    BuildContext context,
    WorkspaceTab current,
    WorkspaceSection? section,
  ) async {
    // This bar sits above the navigator, so a sheet needs the navigator's own
    // overlay context to open inside it rather than above the whole app.
    final navigator = rootNavigatorKey.currentState;
    final sheetContext = navigator?.overlay?.context;
    if (sheetContext == null) return;
    final selection = await showModalBottomSheet<Object>(
      context: sheetContext,
      useSafeArea: true,
      builder: (context) => ListView(
        shrinkWrap: true,
        children: [
          if (section != null) ...[
            Padding(
              padding: const EdgeInsets.fromLTRB(24, 20, 24, 8),
              child: Text(
                section.title,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.titleSmall,
              ),
            ),
            for (final destination in section.destinations)
              DestinationRow(
                icon: destination.icon,
                label: destination.label,
                onTap: () => Navigator.pop(context, destination),
              ),
            const Divider(),
          ],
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
    if (!context.mounted) return;
    if (selection is WorkspaceTab) {
      WorkspaceNavigationScope.maybeOf(context)?.select(selection);
    } else if (selection is WorkspaceDestination) {
      await navigator?.push<void>(
        MaterialPageRoute<void>(builder: selection.builder),
      );
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final current = ref.watch(workspaceTabProvider).current;
    final section = ref.watch(currentWorkspaceSectionProvider);
    final scope = WorkspaceNavigationScope.maybeOf(context);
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
            if (needed > constraints.maxWidth || scope == null) {
              return DestinationRow(
                icon: Icons.menu,
                label: AppMessage.navMenu.of(context),
                onTap: scope == null
                    ? null
                    : () => _choose(context, current, section),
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
                    onTap: () => scope.select(tab),
                    selected: current == tab,
                    child: InkWell(
                      onTap: () => scope.select(tab),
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
