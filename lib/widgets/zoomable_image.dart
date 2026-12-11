import 'package:material_ui/material_ui.dart';

/// Wraps a picture in the same pinch/pan gesture used by prepared documents.
class ZoomableImage extends StatelessWidget {
  const ZoomableImage({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) => InteractiveViewer(
    minScale: .5,
    maxScale: 5,
    child: Center(child: child),
  );
}
