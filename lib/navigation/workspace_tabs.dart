import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../l10n/app_localizations.dart';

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

/// Provides the tab switcher above the navigator so every screen can use it.
class WorkspaceNavigationHost extends ConsumerWidget {
  const WorkspaceNavigationHost({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context, WidgetRef ref) => WorkspaceNavigationScope(
    current: ref.watch(workspaceTabProvider).current,
    select: (tab) => _select(ref, tab),
    child: child,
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
