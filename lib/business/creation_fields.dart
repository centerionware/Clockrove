import 'package:material_ui/material_ui.dart';

import '../l10n/app_localizations.dart';
import 'settings_api.dart';

class CreationDraft {
  final name = TextEditingController();
  String? customerId;
}

class CreationCustomerField extends StatelessWidget {
  const CreationCustomerField({
    super.key,
    required this.customerId,
    required this.customers,
    required this.onChanged,
  });
  final String? customerId;
  final List<Customer> customers;
  final ValueChanged<String?>? onChanged;

  @override
  Widget build(BuildContext context) => DropdownButtonFormField<String>(
    key: ValueKey(customerId),
    initialValue: customerId,
    isExpanded: true,
    decoration: InputDecoration(
      labelText: AppMessage.optionalCustomer.of(context),
    ),
    items: [
      DropdownMenuItem(
        value: null,
        child: Text(AppMessage.noCustomer.of(context)),
      ),
      if (customerId != null && !customers.any((item) => item.id == customerId))
        DropdownMenuItem(
          value: customerId,
          child: Text(AppMessage.quoteCustomerUnavailable.of(context)),
        ),
      for (final item in customers.where(
        (item) => !item.archived || item.id == customerId,
      ))
        DropdownMenuItem(value: item.id, child: Text(item.name)),
    ],
    onChanged: onChanged,
  );
}
