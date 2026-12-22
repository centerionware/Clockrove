import 'package:material_ui/material_ui.dart';

import '../l10n/app_localizations.dart';
import 'business_api.dart';
import 'currency_catalog.dart';

Future<TaskTemplate?> chooseQuoteTaskTemplate({
  required BuildContext context,
  required Future<List<TaskTemplate>> Function(String) searchTemplates,
  required Map<String, int> currencies,
  required int digits,
}) {
  var query = '';
  var results = searchTemplates(query);
  return showModalBottomSheet<TaskTemplate>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (sheetContext) => StatefulBuilder(
      builder: (context, updateSheet) => Padding(
        padding: EdgeInsets.only(
          bottom: MediaQuery.viewInsetsOf(context).bottom,
        ),
        child: SafeArea(
          child: SizedBox(
            height: MediaQuery.sizeOf(context).height * .78,
            child: CustomScrollView(
              slivers: [
                SliverPadding(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
                  sliver: SliverList.list(
                    children: [
                      Text(
                        AppMessage.quoteChooseTaskTemplate.of(context),
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      Text(AppMessage.quoteTemplateSeparateCopy.of(context)),
                      const SizedBox(height: 12),
                      TextField(
                        decoration: InputDecoration(
                          prefixIcon: const Icon(Icons.search),
                          labelText: AppMessage.quoteSearchSavedTasks.of(
                            context,
                          ),
                        ),
                        onChanged: (value) => updateSheet(() {
                          query = value;
                          results = searchTemplates(query);
                        }),
                      ),
                    ],
                  ),
                ),
                FutureBuilder<List<TaskTemplate>>(
                  future: results,
                  builder: (context, snapshot) {
                    final templates = snapshot.data;
                    if (snapshot.hasError ||
                        templates == null ||
                        templates.isEmpty) {
                      return SliverToBoxAdapter(
                        child: Center(
                          child: snapshot.hasError
                              ? TextButton(
                                  onPressed: () => updateSheet(() {
                                    results = searchTemplates(query);
                                  }),
                                  child: Text(
                                    AppMessage.quoteRetryTaskTemplates.of(
                                      context,
                                    ),
                                  ),
                                )
                              : templates == null
                              ? const CircularProgressIndicator()
                              : Text(
                                  AppMessage.quoteNoTaskTemplates.of(context),
                                ),
                        ),
                      );
                    }
                    return SliverList.builder(
                      itemCount: templates.length,
                      itemBuilder: (context, index) {
                        final template = templates[index];
                        return ListTile(
                          leading: const Icon(Icons.checklist_outlined),
                          title: Text(template.title),
                          subtitle: Text(
                            [
                              template.source ??
                                  AppMessage.quoteSavedTask.of(context),
                              (switch (template.chargeType) {
                                'SUPPLIES' => AppMessage.quoteChargeSupplies,
                                'LABOR' => AppMessage.quoteChargeLabor,
                                _ => AppMessage.quoteChargeUnclassified,
                              }).of(context),
                              AppMessage.quoteTemplateQuantity.format(context, {
                                'quantity': localizedDecimalValue(
                                  context,
                                  taskQuantity(template.quantityUnits),
                                ),
                              }),
                              if (template.priceMinor == null)
                                AppMessage.quoteTemplatePriceUnset.of(context)
                              else
                                AppMessage.quoteTemplateEach.format(context, {
                                  'currency': resolvedCurrencySymbol(
                                    context,
                                    template.currency,
                                  ),
                                  'amount': localizedDecimalValue(
                                    context,
                                    money(
                                      template.priceMinor,
                                      currencies[template.currency] ?? digits,
                                    ),
                                  ),
                                }),
                            ].join(' · '),
                          ),
                          onTap: () => Navigator.pop(sheetContext, template),
                        );
                      },
                    );
                  },
                ),
                SliverToBoxAdapter(
                  child: Center(
                    child: TextButton(
                      onPressed: () => Navigator.pop(sheetContext),
                      child: Text(AppMessage.cancel.of(context)),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}
