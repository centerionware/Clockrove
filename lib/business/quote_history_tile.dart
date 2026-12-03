import 'package:material_ui/material_ui.dart';
import 'package:intl/intl.dart';

import '../l10n/app_localizations.dart';
import 'business_api.dart';
import 'quote_api.dart';

class QuoteHistoryTile extends StatelessWidget {
  const QuoteHistoryTile({super.key, required this.entry, required this.onTap});
  final QuoteHistoryEntry entry;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final locale = Localizations.localeOf(context).toLanguageTag();
    final created = DateTime.fromMillisecondsSinceEpoch(
      entry.created,
      isUtc: true,
    );
    return ListTile(
      title: Text(
        AppMessage.quoteRevisionTitle.format(context, {
          'revision': localizedInteger(context, entry.revision),
        }),
      ),
      subtitle: Text(
        AppMessage.quoteHistoryEntry.format(context, {
          'decision': entry.decision == null
              ? AppMessage.quoteNoDecisionRecorded.of(context)
              : quoteStatusMessage(entry.decision!).of(context),
          'timestamp': DateFormat.yMMMd(locale).add_jm().format(created),
        }),
      ),
      trailing: const Icon(Icons.chevron_right),
      onTap: onTap,
    );
  }
}
