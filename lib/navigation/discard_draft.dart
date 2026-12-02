import 'package:material_ui/material_ui.dart';

import '../l10n/app_localizations.dart';

Future<bool> confirmDiscardDraft(BuildContext context) async =>
    await showDialog<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(AppMessage.settingsDiscard.of(dialog)),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog, false),
            child: Text(AppMessage.keepEditing.of(dialog)),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialog, true),
            child: Text(AppMessage.settingsDiscardAction.of(dialog)),
          ),
        ],
      ),
    ) ??
    false;
