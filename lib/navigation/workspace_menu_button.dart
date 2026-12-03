import 'package:material_ui/material_ui.dart';

import '../l10n/app_localizations.dart';
import 'workspace_tabs.dart';

/// Lifts the "…" navigation menu off the page so it reads as a control in both
/// light and dark mode instead of blending into the AppBar background.
ButtonStyle navigationMenuButtonStyle(ColorScheme colors) =>
    IconButton.styleFrom(
      backgroundColor: colors.primaryContainer,
      foregroundColor: colors.onPrimaryContainer,
      side: BorderSide(color: colors.primary),
      elevation: 3,
      shadowColor: colors.shadow,
      shape: const CircleBorder(),
      minimumSize: const Size.square(44),
      tapTargetSize: MaterialTapTargetSize.padded,
    );

/// Opens the workspace tabs from the top-right corner of a workspace screen.
class WorkspaceMenuButton extends StatelessWidget {
  const WorkspaceMenuButton({super.key});

  @override
  Widget build(BuildContext context) {
    final scope = WorkspaceNavigationScope.maybeOf(context);
    if (scope == null) return const SizedBox.shrink();
    final colors = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsetsDirectional.only(end: 4),
      child: PopupMenuButton<WorkspaceTab>(
        tooltip: AppMessage.navMenu.of(context),
        icon: const Icon(Icons.more_horiz),
        iconColor: colors.onPrimaryContainer,
        onSelected: scope.select,
        style: navigationMenuButtonStyle(colors),
        itemBuilder: (_) => [
          for (final tab in WorkspaceTab.values)
            PopupMenuItem(
              value: tab,
              child: Row(
                children: [
                  Icon(tab.icon),
                  const SizedBox(width: 12),
                  Text(tab.label.of(context)),
                ],
              ),
            ),
        ],
      ),
    );
  }
}
