import 'package:material_ui/material_ui.dart';

import '../l10n/app_localizations.dart';
import 'business_api.dart';
import 'business_calendar_date.dart';
import 'quote_api.dart';

class QuoteHistoryTile extends StatelessWidget {
  const QuoteHistoryTile({super.key, required this.entry, required this.onTap});
  final QuoteHistoryEntry entry;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final format = businessDateFormat(context, withTime: true);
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
          'timestamp': format.format(created),
        }),
      ),
      trailing: const Icon(Icons.chevron_right),
      onTap: onTap,
    );
  }
}
