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

/// Lets a screen inside the workspace switch the bottom navigation tab.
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
