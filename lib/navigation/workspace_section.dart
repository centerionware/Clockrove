import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// A destination that belongs to the job or quote currently on screen.
class WorkspaceDestination {
  const WorkspaceDestination({
    required this.icon,
    required this.label,
    required this.builder,
    this.board = false,
  });

  final IconData icon;
  final String label;
  final WidgetBuilder builder;

  /// Marks the job board row so the job screen can highlight it.
  final bool board;
}

/// The contextual navigation level shown by the workspace menu and tab sheet.
class WorkspaceSection {
  const WorkspaceSection({required this.title, required this.destinations});

  final String title;
  final List<WorkspaceDestination> destinations;
}

class WorkspaceSectionBinding {
  const WorkspaceSectionBinding(this.token, this.section);

  final Object token;
  final WorkspaceSection section;
}

class WorkspaceSections extends Notifier<List<WorkspaceSectionBinding>> {
  @override
  List<WorkspaceSectionBinding> build() => const [];

  void push(Object token, WorkspaceSection section) =>
      state = [...state, WorkspaceSectionBinding(token, section)];

  void replace(Object token, WorkspaceSection section) => state = [
    for (final binding in state)
      if (binding.token == token)
        WorkspaceSectionBinding(token, section)
      else
        binding,
  ];

  void remove(Object token) =>
      state = state.where((binding) => binding.token != token).toList();

  /// Removes [token] only while this notifier is still alive, so a deferred
  /// scope cleanup cannot write to a disposed provider.
  void removeIfMounted(Object token) {
    if (!ref.mounted) return;
    remove(token);
  }
}

final workspaceSectionsProvider =
    NotifierProvider<WorkspaceSections, List<WorkspaceSectionBinding>>(
      WorkspaceSections.new,
    );

/// The innermost job or quote level. Null on workspace tabs and unrelated
/// screens.
final currentWorkspaceSectionProvider = Provider<WorkspaceSection?>((ref) {
  final stack = ref.watch(workspaceSectionsProvider);
  return stack.isEmpty ? null : stack.last.section;
});

/// Registers a job or quote level for as long as the screen is mounted. The
/// level is pushed after the frame so a rebuild is never started mid-build.
class WorkspaceSectionScope extends ConsumerStatefulWidget {
  const WorkspaceSectionScope({
    super.key,
    required this.section,
    required this.child,
  });

  final WorkspaceSection section;
  final Widget child;

  @override
  ConsumerState<WorkspaceSectionScope> createState() =>
      _WorkspaceSectionScopeState();
}

class _WorkspaceSectionScopeState extends ConsumerState<WorkspaceSectionScope> {
  final Object _token = Object();
  late final WorkspaceSections _sections;
  bool _registered = false;

  @override
  void initState() {
    super.initState();
    _sections = ref.read(workspaceSectionsProvider.notifier);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _registered = true;
      _sections.push(_token, widget.section);
    });
  }

  @override
  void didUpdateWidget(covariant WorkspaceSectionScope oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.section != widget.section && _registered) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _sections.replace(_token, widget.section);
      });
    }
  }

  @override
  void dispose() {
    if (_registered) {
      // Captured before unmount, so no `ref` access is needed. The removal runs
      // as a microtask because a provider cannot be changed during the build
      // in which the route is disposed; a microtask, unlike a timer, also does
      // not outlive a widget test.
      final sections = _sections;
      final token = _token;
      Future.microtask(() => sections.removeIfMounted(token));
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
