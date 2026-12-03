import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import '../navigation/workspace_menu_button.dart';
import 'business_api.dart';
import 'business_command.dart';
import 'settings_api.dart';

class CustomersScreen extends ConsumerWidget {
  const CustomersScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) => Scaffold(
    appBar: AppBar(
      title: Text(AppMessage.customers.of(context)),
      actions: const [WorkspaceMenuButton()],
    ),
    floatingActionButton: FloatingActionButton.extended(
      elevation: 0,
      focusElevation: 0,
      hoverElevation: 0,
      highlightElevation: 0,
      onPressed: () => Navigator.push(
        context,
        MaterialPageRoute<void>(builder: (_) => const CustomerEditor()),
      ),
      icon: const Icon(Icons.person_add_alt),
      label: Text(AppMessage.customer.of(context)),
    ),
    body: ref
        .watch(businessSettingsProvider)
        .when(
          skipLoadingOnReload: true,
          loading: () => const Center(child: CircularProgressIndicator()),
          error: (_, _) => Center(
            child: TextButton(
              onPressed: () => ref.invalidate(businessSettingsProvider),
              child: Text(AppMessage.retryCustomers.of(context)),
            ),
          ),
          data: (data) => data.customers.isEmpty
              ? Center(child: Text(AppMessage.customersEmptyHelp.of(context)))
              : ListView(
                  padding: const EdgeInsets.fromLTRB(20, 12, 20, 100),
                  children: [
                    for (final c in data.customers)
                      Card(
                        child: ListTile(
                          leading: CircleAvatar(
                            child: Icon(
                              c.archived
                                  ? Icons.archive_outlined
                                  : Icons.person_outline,
                            ),
                          ),
                          title: Text(c.name),
                          subtitle: Text(
                            [
                              if (c.archived)
                                AppMessage.customerArchived.of(context),
                              if (c.email.isNotEmpty) c.email,
                              if (c.phone.isNotEmpty) c.phone,
                            ].join(' · '),
                          ),
                          trailing: const Icon(Icons.chevron_right),
                          onTap: () => Navigator.push(
                            context,
                            MaterialPageRoute<void>(
                              builder: (_) => CustomerEditor(customer: c),
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
        ),
  );
}

class CustomerEditor extends ConsumerStatefulWidget {
  const CustomerEditor({super.key, this.customer});
  final Customer? customer;
  @override
  ConsumerState<CustomerEditor> createState() => _CustomerEditorState();
}

class _CustomerEditorState extends ConsumerState<CustomerEditor> {
  late final _id = widget.customer?.id ?? newBusinessId();
  late final _name = TextEditingController(text: widget.customer?.name ?? '');
  late final _email = TextEditingController(text: widget.customer?.email ?? '');
  late final _phone = TextEditingController(text: widget.customer?.phone ?? '');
  late final _address = TextEditingController(
    text: widget.customer?.address ?? '',
  );
  late final _notes = TextEditingController(text: widget.customer?.notes ?? '');
  late bool _archived = widget.customer?.archived ?? false;
  @override
  void dispose() {
    for (final c in [_name, _email, _phone, _address, _notes]) {
      c.dispose();
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final data = ref.watch(businessSettingsProvider).value;
    return Scaffold(
      appBar: AppBar(
        title: Text(
          widget.customer == null
              ? AppMessage.customerNew.of(context)
              : AppMessage.customerDetails.of(context),
        ),
        actions: const [WorkspaceMenuButton()],
      ),
      bottomNavigationBar: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(24, 12, 24, 12),
          child: BusinessCommand(
            key: ValueKey('save-customer/$_id'),
            label: AppMessage.save.of(context),
            enabled: data != null,
            create: () {
              if (_name.text.trim().isEmpty) {
                throw FormatException(
                  AppMessage.validationCustomerName.of(context),
                );
              }
              final id = newBusinessId();
              final version = data!.version;
              final c = Customer(
                id: _id,
                name: _name.text.trim(),
                email: _email.text.trim(),
                phone: _phone.text,
                address: _address.text,
                notes: _notes.text,
                archived: _archived,
              );
              return () => ref
                  .read(businessSettingsApiProvider)
                  .customer(id, version, c);
            },
            onCommitted: () {
              ref.invalidate(businessSettingsProvider);
              Navigator.pop(context);
            },
          ),
        ),
      ),
      body: ListView(
        padding: const EdgeInsets.all(24),
        children: [
          for (final (controller, label, lines, length) in [
            (_name, AppMessage.customerName.of(context), 1, 240),
            (_email, AppMessage.customerEmailLabel.of(context), 1, 254),
            (_phone, AppMessage.phone.of(context), 1, 120),
            (_address, AppMessage.billingAddress.of(context), 3, 4000),
            (_notes, AppMessage.customerNotes.of(context), 3, 20000),
          ])
            Padding(
              padding: const EdgeInsets.only(bottom: 16),
              child: TextField(
                controller: controller,
                decoration: InputDecoration(labelText: label),
                minLines: lines,
                maxLines: lines + 2,
                maxLength: length,
              ),
            ),
          SwitchListTile(
            contentPadding: EdgeInsets.zero,
            title: Text(AppMessage.archiveCustomer.of(context)),
            subtitle: Text(AppMessage.archiveCustomerHelp.of(context)),
            value: _archived,
            onChanged: (v) => setState(() => _archived = v),
          ),
          const SizedBox(height: 24),
          if (widget.customer != null) ...[
            const SizedBox(height: 32),
            OutlinedButton.icon(
              style: OutlinedButton.styleFrom(
                foregroundColor: Theme.of(context).colorScheme.error,
              ),
              icon: const Icon(Icons.delete_outline),
              label: Text(AppMessage.deleteUnusedCustomer.of(context)),
              onPressed: () => showDialog<void>(
                context: context,
                barrierDismissible: false,
                builder: (dialog) => AlertDialog(
                  title: Text(AppMessage.confirmDeleteCustomer.of(dialog)),
                  content: Text(AppMessage.deleteCustomerHelp.of(dialog)),
                  actions: [
                    BusinessCommand(
                      label: AppMessage.deleteCustomer.of(dialog),
                      enabled: data != null,
                      create: () {
                        final id = newBusinessId();
                        final version = data!.version;
                        return () => ref
                            .read(businessSettingsApiProvider)
                            .removeCustomer(id, version, _id);
                      },
                      onCommitted: () {
                        ref.invalidate(businessSettingsProvider);
                        Navigator.pop(dialog);
                        Navigator.pop(context);
                      },
                    ),
                  ],
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}
