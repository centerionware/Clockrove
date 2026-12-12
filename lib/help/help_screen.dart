import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

import '../l10n/app_localizations.dart';
import '../navigation/destination_row.dart';
import '../navigation/workspace_menu_button.dart';

enum HelpTopic {
  timekeeping(AppMessage.helpTimekeeping, AppMessage.helpTimekeepingBody),
  automation(AppMessage.helpAutomation, AppMessage.helpAutomationBody),
  backups(AppMessage.helpBackups, AppMessage.helpBackupsBody),
  boards(AppMessage.helpBoards, AppMessage.helpBoardsBody),
  reports(AppMessage.helpReports, AppMessage.helpReportsBody),
  billing(AppMessage.helpBilling, AppMessage.helpBillingBody),
  receipts(AppMessage.creditReceiptTitle, AppMessage.helpCreditReceiptBody),
  widgets(AppMessage.helpWidgets, AppMessage.helpWidgetsBody),
  locationHistory(
    AppMessage.helpLocationHistory,
    AppMessage.helpLocationHistoryBody,
  );

  const HelpTopic(this.title, this.bodyMessage);

  final AppMessage title;
  final AppMessage bodyMessage;

  IconData get icon => switch (this) {
    HelpTopic.timekeeping => Icons.schedule,
    HelpTopic.backups => Icons.backup_outlined,
    HelpTopic.boards => Icons.view_kanban_outlined,
    HelpTopic.reports => Icons.bar_chart,
    HelpTopic.billing => Icons.receipt_long,
    HelpTopic.receipts => Icons.receipt_outlined,
    HelpTopic.widgets => Icons.widgets_outlined,
    HelpTopic.automation => Icons.location_on_outlined,
    HelpTopic.locationHistory => Icons.history,
  };

  List<AppMessage> get path => switch (this) {
    HelpTopic.timekeeping => const [AppMessage.navTime],
    HelpTopic.backups => const [
      AppMessage.navMore,
      AppMessage.settings,
      AppMessage.backupAndRestore,
    ],
    HelpTopic.boards => const [AppMessage.jobs, AppMessage.boardTitle],
    HelpTopic.reports => const [AppMessage.reports],
    HelpTopic.billing => const [AppMessage.quotes],
    HelpTopic.automation => const [AppMessage.jobs, AppMessage.automationTitle],
    HelpTopic.locationHistory => const [
      AppMessage.jobs,
      AppMessage.historyListTitle,
    ],
    HelpTopic.receipts => const [
      AppMessage.jobs,
      AppMessage.jobCredits,
      AppMessage.creditReceiptOpen,
    ],
    HelpTopic.widgets => const [],
  };
  String get content => bodyMessage.english;
  String body(BuildContext context) => bodyMessage.of(context);
}

class HelpScreen extends StatefulWidget {
  const HelpScreen({super.key});

  @override
  State<HelpScreen> createState() => _HelpScreenState();
}

class _HelpScreenState extends State<HelpScreen> {
  String _query = '';

  late final Future<String?> _appVersion = _readAppVersion();

  Future<String?> _readAppVersion() async {
    const channel = MethodChannel('clockrove/help/v1');
    try {
      return await channel.invokeMethod<String>('appVersion');
    } on MissingPluginException {
      return null;
    } on PlatformException {
      return null;
    }
  }

  @override
  Widget build(BuildContext context) {
    final terms = _query.split(RegExp(r'\s+'));
    final topics = HelpTopic.values.where((topic) {
      final text = [
        topic.title.of(context),
        for (final step in topic.path) step.of(context),
        topic.body(context),
      ].join(' ').toLowerCase();
      return terms.every(text.contains);
    });
    return Scaffold(
      appBar: AppBar(
        title: Text(AppMessage.help.of(context)),
        actions: const [WorkspaceMenuButton()],
      ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          TextField(
            decoration: InputDecoration(
              labelText: AppMessage.helpSearch.of(context),
              prefixIcon: const Icon(Icons.search),
            ),
            onChanged: (value) =>
                setState(() => _query = value.trim().toLowerCase()),
          ),
          const SizedBox(height: 12),
          if (topics.isEmpty) Text(AppMessage.helpNoResults.of(context)),
          for (final topic in topics)
            DestinationRow(
              icon: topic.icon,
              label: topic.title.of(context),
              onTap: () => Navigator.of(context).push(
                MaterialPageRoute(
                  builder: (_) => HelpTopicScreen(topic: topic),
                ),
              ),
            ),
          FutureBuilder<String?>(
            future: _appVersion,
            builder: (context, snapshot) {
              final version = snapshot.data;
              return version == null || version.isEmpty
                  ? const SizedBox.shrink()
                  : ListTile(
                      title: Text(
                        AppMessage.helpVersion.format(context, {
                          'version': version,
                        }),
                      ),
                    );
            },
          ),
        ],
      ),
    );
  }
}

class HelpTopicScreen extends StatelessWidget {
  const HelpTopicScreen({super.key, required this.topic});

  final HelpTopic topic;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(AppMessage.help.of(context)),
      actions: const [WorkspaceMenuButton()],
    ),
    body: ListView(
      padding: const EdgeInsets.all(24),
      children: [
        Text(
          topic.title.of(context),
          style: Theme.of(context).textTheme.headlineSmall,
        ),
        const SizedBox(height: 12),
        if (topic.path.isNotEmpty)
          Padding(
            padding: const EdgeInsets.only(bottom: 12),
            child: Wrap(
              spacing: 4,
              runSpacing: 4,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                for (final (index, step) in topic.path.indexed) ...[
                  if (index > 0) const Icon(Icons.chevron_right, size: 18),
                  Text(step.of(context)),
                ],
              ],
            ),
          ),
        Text(topic.body(context), style: Theme.of(context).textTheme.bodyLarge),
      ],
    ),
  );
}

class HelpButton extends StatelessWidget {
  const HelpButton({super.key, this.topic, this.enabled = true});

  final HelpTopic? topic;
  final bool enabled;

  @override
  Widget build(BuildContext context) {
    final selected = topic;
    return Tooltip(
      excludeFromSemantics: true,
      message: selected == null
          ? AppMessage.help.of(context)
          : AppMessage.helpWith.format(context, {
              'topic': selected.title.of(context),
            }),
      child: TextButton.icon(
        icon: const Icon(Icons.help_outline),
        label: Text(AppMessage.help.of(context)),
        onPressed: enabled
            ? () => Navigator.of(context).push(
                MaterialPageRoute(
                  builder: (_) => selected == null
                      ? const HelpScreen()
                      : HelpTopicScreen(topic: selected),
                ),
              )
            : null,
      ),
    );
  }
}
