import 'package:clockrove/app_theme.dart';
import 'package:clockrove/l10n/app_localizations.dart';
import 'package:clockrove/navigation/workspace_menu_button.dart';
import 'package:clockrove/navigation/workspace_section.dart';
import 'package:clockrove/navigation/workspace_tabs.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

Widget _empty(BuildContext context) => const SizedBox.shrink();

void main() {
  for (final dark in [false, true]) {
    final mode = dark ? 'dark' : 'light';
    testWidgets('menu stands apart on $mode pages', (tester) async {
      final selected = <WorkspaceTab>[];
      await tester.pumpWidget(
        ProviderScope(
          child: MaterialApp(
            theme: dark ? ClockroveTheme.dark() : ClockroveTheme.light(),
            home: WorkspaceNavigationScope(
              current: WorkspaceTab.time,
              select: selected.add,
              child: Scaffold(
                appBar: AppBar(
                  title: const Text('Clockrove'),
                  actions: const [WorkspaceMenuButton()],
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final menu = find.byTooltip(AppMessage.navMenu.english);
      expect(menu, findsOneWidget);
      final colors = Theme.of(tester.element(menu)).colorScheme;
      final button = tester.widget<PopupMenuButton<Object>>(
        find.byType(PopupMenuButton<Object>),
      );
      const states = <WidgetState>{};
      final style = button.style!;
      final background = style.backgroundColor!.resolve(states);
      expect(background, colors.primaryContainer);
      expect(background, isNot(colors.surface));
      final side = style.side!.resolve(states);
      expect(side!.color, colors.primary);
      expect(style.elevation!.resolve(states), 3);

      await tester.tap(menu);
      await tester.pumpAndSettle();
      for (final tab in WorkspaceTab.values) {
        expect(find.text(tab.label.english), findsOneWidget);
      }
      await tester.tap(find.text(WorkspaceTab.reports.label.english));
      await tester.pumpAndSettle();
      expect(selected, [WorkspaceTab.reports]);
    });
  }

  testWidgets('pushed screens offer the tab menu', (tester) async {
    final container = ProviderContainer();
    addTearDown(container.dispose);
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
        child: MaterialApp(
          navigatorKey: rootNavigatorKey,
          navigatorObservers: [workspaceRouteObserver],
          theme: ClockroveTheme.light(),
          builder: (context, child) =>
              WorkspaceNavigationHost(child: child ?? const SizedBox.shrink()),
          home: const Scaffold(body: Text('Shell')),
        ),
      ),
    );
    rootNavigatorKey.currentState!.push(
      MaterialPageRoute<void>(
        builder: (_) => Scaffold(
          appBar: AppBar(
            title: const Text('Job'),
            actions: const [WorkspaceMenuButton()],
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byType(WorkspaceMenuButton), findsOneWidget);
    expect(find.byType(WorkspaceNavigation), findsOneWidget);

    await tester.tap(find.byTooltip(AppMessage.navMenu.english));
    await tester.pumpAndSettle();
    await tester.tap(
      find.widgetWithText(
        PopupMenuItem<Object>,
        WorkspaceTab.reports.label.english,
      ),
    );
    await tester.pumpAndSettle();
    final current = container.read(workspaceTabProvider).current;
    expect(current, WorkspaceTab.reports);
    expect(rootNavigatorKey.currentState!.canPop(), isFalse);
    expect(find.text('Shell'), findsOneWidget);
  });

  testWidgets('menu stays out of the page without the shell', (tester) async {
    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          theme: ClockroveTheme.light(),
          home: Scaffold(
            appBar: AppBar(
              title: const Text('Clockrove'),
              actions: const [WorkspaceMenuButton()],
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byType(PopupMenuButton<Object>), findsNothing);
  });

  testWidgets('job section adds destinations to the menu', (tester) async {
    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          theme: ClockroveTheme.light(),
          home: WorkspaceNavigationScope(
            current: WorkspaceTab.jobs,
            select: (_) {},
            child: WorkspaceSectionScope(
              section: const WorkspaceSection(
                title: 'Job: Kitchen',
                destinations: [
                  WorkspaceDestination(
                    icon: Icons.history,
                    label: 'Job history',
                    builder: _empty,
                  ),
                ],
              ),
              child: Scaffold(
                appBar: AppBar(
                  title: const Text('Job'),
                  actions: const [WorkspaceMenuButton()],
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip(AppMessage.navMenu.english));
    await tester.pumpAndSettle();
    expect(find.text('Job: Kitchen'), findsOneWidget);
    expect(find.text('Job history'), findsOneWidget);
    expect(find.text(WorkspaceTab.reports.label.english), findsOneWidget);
  });
}
