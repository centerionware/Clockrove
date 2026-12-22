import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'auto_backup_worker.dart';
import 'l10n/app_localizations.dart';
import 'l10n/language_preference.dart';
import 'app_theme.dart';
import 'navigation/workspace_shell.dart';
import 'navigation/workspace_tabs.dart';
import 'business/currency_catalog.dart';
import 'business/job_screen.dart';
import 'business/settings_api.dart';
import 'widgets/widget_configuration_screen.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  if (kDebugMode) {
    final present = FlutterError.onError;
    FlutterError.onError = (details) {
      // Debug CI diagnostics contain only type/stack, never field values or a
      // widget dump. Release builds retain the normal Flutter error handler.
      unawaited(
        const MethodChannel('clockrove/debug/v1')
            .invokeMethod<void>('flutterError', {
              'type': details.exception.runtimeType.toString(),
              'stack': details.stack?.toString() ?? '',
            })
            .catchError((Object _) {}),
      );
      present?.call(details);
    };
  }
  runApp(const ProviderScope(child: ClockroveApp()));
}

/// Headless entrypoint for the automatic backup worker. It must live in the
/// app's root library: a release snapshot only contains libraries reachable
/// from `main`, so an entrypoint in a library no app code imports is absent at
/// runtime and the worker engine starts without running any Dart.
@pragma('vm:entry-point')
Future<void> autoBackupMain() => runAutoBackup();

/// Keeps full-screen content inside the area Android does not cover with its
/// system bars.
///
/// Android 15 and newer draw apps edge to edge for a target SDK of 35 or
/// higher, so content that does not reserve the insets places its bottom
/// controls under the back/home/menu bar. The workspace navigation bar owns the
/// bottom inset itself; this helper remains for content that fills the display.
/// The top inset stays with each screen's app bar, which already draws behind
/// it.
class SystemBarSafeArea extends StatelessWidget {
  const SystemBarSafeArea({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) => SafeArea(top: false, child: child);
}

/// Widget setup is a launcher-owned modal flow. It must not expose the
/// workspace tabs or their bottom system-inset handling.
Widget _workspaceNavigationHost(Widget? child) {
  final content = child ?? const SizedBox.shrink();
  final route = WidgetsBinding.instance.platformDispatcher.defaultRouteName;
  return Uri.parse(route).path == '/widget-configuration'
      ? content
      : WorkspaceNavigationHost(child: content);
}

class ClockroveApp extends ConsumerWidget {
  const ClockroveApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final currencySymbols =
        ref.watch(businessSettingsProvider).value?.settings.currencySymbols ??
        const <String, String>{};
    return MaterialApp(
      navigatorKey: rootNavigatorKey,
      navigatorObservers: [workspaceRouteObserver],
      initialRoute: WidgetsBinding.instance.platformDispatcher.defaultRouteName,
      locale: appLanguages[ref.watch(languagePreferenceProvider).value]?.$1,
      supportedLocales: AppLocalizations.supportedLocales,
      localeListResolutionCallback: AppLocalizations.resolveDeviceLocales,
      localizationsDelegates: [
        AppLocalizations.delegate,
        ...AppLocalizations.frameworkDelegates,
      ],
      debugShowCheckedModeBanner: false,
      builder: (context, child) => CurrencySymbolScope(
        symbols: currencySymbols,
        child: _workspaceNavigationHost(child),
      ),
      onGenerateTitle: AppMessage.appName.of,
      theme: ClockroveTheme.light(),
      darkTheme: ClockroveTheme.dark(),
      routes: {
        '/': (_) => const WorkspaceShell(),
        '/widget-configuration': (_) => const WidgetConfigurationScreen(),
      },
      onGenerateInitialRoutes: (name) {
        final uri = Uri.parse(name);
        final Widget screen;
        if (uri.path == '/widget-configuration') {
          screen = const WidgetConfigurationScreen();
        } else if (uri.path == '/widget-board' &&
            uri.queryParameters['job'] != null) {
          screen = Builder(
            builder: (context) => JobBoardScreen(
              jobId: uri.queryParameters['job']!,
              jobName:
                  uri.queryParameters['name'] ??
                  AppMessage.boardTitle.of(context),
            ),
          );
        } else if (uri.path == '/widget-unavailable') {
          screen = const _WidgetUnavailableScreen();
        } else {
          screen = const WorkspaceShell();
        }
        return [
          MaterialPageRoute<void>(
            settings: RouteSettings(name: name),
            builder: (_) => screen,
          ),
        ];
      },
    );
  }
}

class _WidgetUnavailableScreen extends StatelessWidget {
  const _WidgetUnavailableScreen();

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text(AppMessage.commandJobUnavailable.of(context))),
    body: Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Text(AppMessage.widgetSelectedJobUnavailable.of(context)),
      ),
    ),
  );
}
