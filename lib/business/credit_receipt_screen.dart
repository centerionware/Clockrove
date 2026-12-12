import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import '../navigation/workspace_menu_button.dart';
import '../widgets/zoomable_image.dart';
import 'job_credit_api.dart';
import 'report_api.dart';

/// Renders one credit through the same prepared-document pipeline as invoices
/// and quotes, so it can be previewed, saved, emailed or shared.
class CreditReceiptScreen extends ConsumerStatefulWidget {
  const CreditReceiptScreen({
    super.key,
    required this.jobId,
    required this.creditId,
  });
  final String jobId, creditId;

  @override
  ConsumerState<CreditReceiptScreen> createState() =>
      _CreditReceiptScreenState();
}

class _CreditReceiptScreenState extends ConsumerState<CreditReceiptScreen> {
  String? _languageTag;
  bool _busy = false;
  AppMessage? _message;

  Future<InvoicePage> _load(int page) => ref
      .read(jobCreditApiProvider)
      .receiptPreview(
        widget.jobId,
        widget.creditId,
        page,
        languageTag: Localizations.localeOf(context).toLanguageTag(),
      );

  late Future<InvoicePage> _page = _load(0);

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final tag = Localizations.localeOf(context).toLanguageTag();
    if (_languageTag != null && _languageTag != tag) {
      _page = _load(0);
    }
    _languageTag = tag;
  }

  Future<void> _handoff(String kind) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _message = null;
    });
    try {
      final api = ref.read(jobCreditApiProvider);
      final languageTag = Localizations.localeOf(context).toLanguageTag();
      late AppMessage message;
      if (kind == 'email') {
        await api.emailReceipt(
          widget.jobId,
          widget.creditId,
          languageTag: languageTag,
        );
        message = AppMessage.creditReceiptEmailOpened;
      } else if (kind == 'share') {
        await api.shareReceipt(
          widget.jobId,
          widget.creditId,
          languageTag: languageTag,
        );
        message = AppMessage.documentShareOpened;
      } else {
        final saved = await api.saveReceipt(
          widget.jobId,
          widget.creditId,
          languageTag: languageTag,
        );
        message = saved
            ? AppMessage.reportPdfSaved
            : AppMessage.invoiceSaveCancelled;
      }
      if (mounted) setState(() => _message = message);
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _message = error.code == 'CUSTOMER_EMAIL_REQUIRED'
              ? AppMessage.creditReceiptNoCustomerEmail
              : AppMessage.creditReceiptHandoffFailed,
        );
      }
    } catch (_) {
      if (mounted) {
        setState(() => _message = AppMessage.creditReceiptPreparedFailed);
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(AppMessage.creditReceiptTitle.of(context)),
      actions: const [WorkspaceMenuButton()],
    ),
    body: SafeArea(
      child: Column(
        children: [
          ConstrainedBox(
            constraints: BoxConstraints(
              maxHeight: MediaQuery.sizeOf(context).height * .42,
            ),
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  if (_message != null) Text(_message!.of(context)),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 12,
                    runSpacing: 8,
                    children: [
                      FilledButton.icon(
                        onPressed: _busy ? null : () => _handoff('email'),
                        icon: const Icon(Icons.email_outlined),
                        label: Text(AppMessage.creditReceiptEmail.of(context)),
                      ),
                      OutlinedButton.icon(
                        onPressed: _busy ? null : () => _handoff('save'),
                        icon: const Icon(Icons.save_alt),
                        label: Text(AppMessage.documentSavePdf.of(context)),
                      ),
                      IconButton(
                        tooltip: AppMessage.creditReceiptShare.of(context),
                        onPressed: _busy ? null : () => _handoff('share'),
                        icon: const Icon(Icons.share_outlined),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
          Expanded(
            child: FutureBuilder<InvoicePage>(
              future: _page,
              builder: (context, snapshot) {
                if (snapshot.hasError) {
                  return Center(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          AppMessage.creditReceiptPreparedFailed.of(context),
                        ),
                        const SizedBox(height: 8),
                        TextButton(
                          onPressed: () => setState(() => _page = _load(0)),
                          child: Text(
                            AppMessage.creditReceiptRetry.of(context),
                          ),
                        ),
                      ],
                    ),
                  );
                }
                if (!snapshot.hasData) {
                  return const Center(child: CircularProgressIndicator());
                }
                final page = snapshot.data!;
                return Column(
                  children: [
                    Expanded(
                      child: ZoomableImage(
                        child: Image.memory(
                          page.png,
                          fit: BoxFit.contain,
                          semanticLabel: AppMessage.documentPage.format(
                            context,
                            {
                              'page': '${page.index + 1}',
                              'total': '${page.pages}',
                            },
                          ),
                        ),
                      ),
                    ),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        IconButton(
                          tooltip: AppMessage.documentPreviousPage.of(context),
                          onPressed:
                              snapshot.connectionState ==
                                      ConnectionState.waiting ||
                                  page.index == 0
                              ? null
                              : () => setState(
                                  () => _page = _load(page.index - 1),
                                ),
                          icon: const Icon(Icons.chevron_left),
                        ),
                        Text(
                          AppMessage.documentPage.format(context, {
                            'page': '${page.index + 1}',
                            'total': '${page.pages}',
                          }),
                        ),
                        IconButton(
                          tooltip: AppMessage.documentNextPage.of(context),
                          onPressed:
                              snapshot.connectionState ==
                                      ConnectionState.waiting ||
                                  page.index + 1 >= page.pages
                              ? null
                              : () => setState(
                                  () => _page = _load(page.index + 1),
                                ),
                          icon: const Icon(Icons.chevron_right),
                        ),
                      ],
                    ),
                  ],
                );
              },
            ),
          ),
        ],
      ),
    ),
  );
}
