import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../l10n/app_localizations.dart';
import 'quote_api.dart';
import 'report_api.dart';
import '../navigation/workspace_menu_button.dart';

class QuoteDocumentScreen extends ConsumerStatefulWidget {
  const QuoteDocumentScreen({
    super.key,
    required this.quoteId,
    required this.revision,
    required this.number,
  });
  final String quoteId, number;
  final int revision;
  @override
  ConsumerState<QuoteDocumentScreen> createState() =>
      _QuoteDocumentScreenState();
}

class _QuoteDocumentScreenState extends ConsumerState<QuoteDocumentScreen> {
  late Future<InvoicePage> _page = _load(0);
  bool _busy = false;
  String? _languageTag;
  String get _documentLanguage =>
      Localizations.localeOf(context).toLanguageTag();
  Future<InvoicePage> _load(int page) => ref
      .read(quoteApiProvider)
      .preview(
        widget.quoteId,
        widget.revision,
        page,
        languageTag: _documentLanguage,
      );

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final tag = _documentLanguage;
    if (_languageTag != null && _languageTag != tag) _page = _load(0);
    _languageTag = tag;
  }

  void _feedback(AppMessage message) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(message.of(context))));
  }

  Future<void> _action(String action) async {
    if (_busy) {
      return;
    }
    setState(() => _busy = true);
    final api = ref.read(quoteApiProvider);
    try {
      final languageTag = _documentLanguage;
      if (action == 'email') {
        await api.email(
          widget.quoteId,
          widget.revision,
          languageTag: languageTag,
        );
        if (mounted) {
          _feedback(AppMessage.quoteEmailOpened);
        }
      } else if (action == 'share') {
        await api.share(
          widget.quoteId,
          widget.revision,
          languageTag: languageTag,
        );
      } else {
        final saved = await api.savePdf(
          widget.quoteId,
          widget.revision,
          languageTag: languageTag,
        );
        if (mounted) {
          _feedback(
            saved ? AppMessage.quotePdfSaved : AppMessage.quoteSaveCancelled,
          );
        }
      }
    } on PlatformException catch (error) {
      if (mounted) {
        _feedback(
          error.code == 'NO_DOCUMENT_PICKER'
              ? AppMessage.exportNoFilePicker
              : AppMessage.quoteDocumentOpenFailed,
        );
      }
    } catch (_) {
      if (mounted) {
        _feedback(AppMessage.quoteShareFailed);
      }
    } finally {
      if (mounted) {
        setState(() => _busy = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(
        AppMessage.quoteInvoiceRevisionRef.format(context, {
          'number': widget.number,
          'revision': widget.revision.toString(),
        }),
      ),
      actions: [
        IconButton(
          tooltip: AppMessage.quoteRefreshPdf.of(context),
          onPressed: _busy
              ? null
              : () => setState(() {
                  _page = _load(0);
                }),
          icon: const Icon(Icons.refresh),
        ),
        const WorkspaceMenuButton(),
      ],
    ),
    body: SafeArea(
      child: FutureBuilder<InvoicePage>(
        future: _page,
        builder: (context, snapshot) {
          if (snapshot.hasError) {
            return Center(
              child: TextButton(
                onPressed: () => setState(() {
                  _page = _load(0);
                }),
                child: Text(AppMessage.quoteRetryPdf.of(context)),
              ),
            );
          }
          if (!snapshot.hasData) {
            return const Center(child: CircularProgressIndicator());
          }
          final page = snapshot.data!;
          final loading = snapshot.connectionState == ConnectionState.waiting;
          return Column(
            children: [
              Flexible(
                child: SingleChildScrollView(
                  padding: const EdgeInsets.fromLTRB(20, 12, 20, 0),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        AppMessage.quoteDocumentEstimate.of(context),
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                      Text(
                        AppMessage.quoteDocumentAcceptanceNotice.of(context),
                      ),
                      if (page.notice != null)
                        Padding(
                          padding: const EdgeInsets.only(top: 8),
                          child: Text(
                            page.notice!,
                            style: TextStyle(
                              color: Theme.of(context).colorScheme.error,
                            ),
                          ),
                        ),
                      const SizedBox(height: 12),
                      Wrap(
                        spacing: 12,
                        runSpacing: 8,
                        children: [
                          FilledButton.icon(
                            onPressed: _busy ? null : () => _action('email'),
                            icon: const Icon(Icons.mail_outline),
                            label: Text(AppMessage.quoteEmail.of(context)),
                          ),
                          OutlinedButton.icon(
                            onPressed: _busy ? null : () => _action('save'),
                            icon: const Icon(Icons.download),
                            label: Text(AppMessage.documentSavePdf.of(context)),
                          ),
                          IconButton(
                            tooltip: AppMessage.quoteSharePdf.of(context),
                            onPressed: _busy ? null : () => _action('share'),
                            icon: const Icon(Icons.share_outlined),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
              if (_busy || loading) const LinearProgressIndicator(),
              Expanded(
                flex: 2,
                child: InteractiveViewer(
                  minScale: .5,
                  maxScale: 5,
                  child: Center(
                    child: Image.memory(
                      page.png,
                      fit: BoxFit.contain,
                      semanticLabel: AppMessage.quotePage.format(context, {
                        'page': '${page.index + 1}',
                        'total': '${page.pages}',
                      }),
                    ),
                  ),
                ),
              ),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  IconButton(
                    tooltip: AppMessage.quotePreviousPage.of(context),
                    onPressed: loading || page.index == 0
                        ? null
                        : () => setState(() {
                            _page = _load(page.index - 1);
                          }),
                    icon: const Icon(Icons.chevron_left),
                  ),
                  Text(
                    AppMessage.documentPage.format(context, {
                      'page': '${page.index + 1}',
                      'total': '${page.pages}',
                    }),
                  ),
                  IconButton(
                    tooltip: AppMessage.quoteNextPage.of(context),
                    onPressed: loading || page.index + 1 >= page.pages
                        ? null
                        : () => setState(() {
                            _page = _load(page.index + 1);
                          }),
                    icon: const Icon(Icons.chevron_right),
                  ),
                ],
              ),
            ],
          );
        },
      ),
    ),
  );
}
