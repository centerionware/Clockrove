import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import 'workspace_section.dart';
import 'workspace_tabs.dart';

/// Lifts the workspace navigation menu off the page so it reads as a control in
/// both light and dark mode instead of blending into the AppBar background.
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

/// Opens the workspace tabs, plus the current job's or quote's destinations,
/// from the top-right corner of a workspace screen.
class WorkspaceMenuButton extends StatelessWidget {
  const WorkspaceMenuButton({super.key});

  @override
  Widget build(BuildContext context) {
    final scope = WorkspaceNavigationScope.maybeOf(context);
    if (scope == null) return const SizedBox.shrink();
    // Standalone Help and integration screens render without an app-level
    // ProviderScope. They still get the tab menu; only contextual destinations
    // need provider state.
    final hasProviders =
        context.findAncestorWidgetOfExactType<ProviderScope>() != null ||
        context.findAncestorWidgetOfExactType<UncontrolledProviderScope>() !=
            null;
    if (!hasProviders) return _MenuButton(scope: scope, section: null);
    return Consumer(
      builder: (context, ref, _) => _MenuButton(
        scope: scope,
        section: ref.watch(currentWorkspaceSectionProvider),
      ),
    );
  }
}

class _MenuButton extends StatelessWidget {
  const _MenuButton({required this.scope, required this.section});

  final WorkspaceNavigationScope scope;
  final WorkspaceSection? section;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsetsDirectional.only(end: 4),
      child: PopupMenuButton<Object>(
        tooltip: AppMessage.navMenu.of(context),
        icon: const Icon(Icons.menu),
        iconColor: colors.onPrimaryContainer,
        onSelected: (value) {
          if (value is WorkspaceTab) {
            scope.select(value);
          } else if (value is WorkspaceDestination) {
            Navigator.push<void>(
              context,
              MaterialPageRoute<void>(builder: value.builder),
            );
          }
        },
        style: navigationMenuButtonStyle(colors),
        itemBuilder: (_) => [
          if (section != null) ...[
            PopupMenuItem<Object>(
              enabled: false,
              child: Text(
                section!.title,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.labelLarge,
              ),
            ),
            for (final destination in section!.destinations)
              PopupMenuItem<Object>(
                value: destination,
                child: Row(
                  children: [
                    Icon(destination.icon),
                    const SizedBox(width: 12),
                    Flexible(
                      child: Text(
                        destination.label,
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                  ],
                ),
              ),
            const PopupMenuDivider(),
          ],
          for (final tab in WorkspaceTab.values)
            PopupMenuItem<Object>(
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
