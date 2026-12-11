import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

/// Adds pinch-to-zoom and panning to a picture without claiming one-finger
/// drags from a surrounding [PageView]. The parent can pause paging while the
/// picture is zoomed by listening to [onZoomChanged].
class ZoomableImage extends StatefulWidget {
  const ZoomableImage({super.key, required this.child, this.onZoomChanged});

  final Widget child;

  /// Reports transitions between normal and zoomed scale.
  final ValueChanged<bool>? onZoomChanged;

  @override
  State<ZoomableImage> createState() => _ZoomableImageState();
}

class _ZoomableImageState extends State<ZoomableImage> {
  static const _maxScale = 5.0;

  final Map<int, Offset> _pointers = {};
  double _scale = 1;
  Offset _offset = Offset.zero;
  bool _reportedZoom = false;
  double _pinchStartDistance = 1;
  double _pinchStartScale = 1;
  Offset _pinchStartFocal = Offset.zero;
  Offset _pinchStartOffset = Offset.zero;
  Offset _lastSinglePointer = Offset.zero;

  bool get _zoomed => _scale > 1.001;

  void _beginPinch() {
    final positions = _pointers.values.toList();
    _pinchStartDistance = math.max(1.0, (positions[0] - positions[1]).distance);
    _pinchStartFocal = (positions[0] + positions[1]) / 2;
    _pinchStartScale = _scale;
    _pinchStartOffset = _offset;
  }

  Offset _clampOffset(Offset offset, Size size) {
    final maxX = size.width * (_scale - 1) / 2;
    final maxY = size.height * (_scale - 1) / 2;
    return Offset(
      offset.dx.clamp(-maxX, maxX).toDouble(),
      offset.dy.clamp(-maxY, maxY).toDouble(),
    );
  }

  void _notifyZoom() {
    if (_zoomed == _reportedZoom) return;
    _reportedZoom = _zoomed;
    widget.onZoomChanged?.call(_zoomed);
  }

  void _pointerDown(PointerDownEvent event) {
    _pointers[event.pointer] = event.localPosition;
    if (_pointers.length == 1) {
      _lastSinglePointer = event.localPosition;
    } else if (_pointers.length == 2) {
      _beginPinch();
    }
  }

  void _pointerMove(PointerMoveEvent event, Size size) {
    if (!_pointers.containsKey(event.pointer)) return;
    _pointers[event.pointer] = event.localPosition;
    if (_pointers.length >= 2) {
      final positions = _pointers.values.take(2).toList();
      final distance = math.max(1.0, (positions[0] - positions[1]).distance);
      final focal = (positions[0] + positions[1]) / 2;
      setState(() {
        _scale = (_pinchStartScale * distance / _pinchStartDistance)
            .clamp(1.0, _maxScale)
            .toDouble();
        _offset = _clampOffset(
          _pinchStartOffset + (focal - _pinchStartFocal),
          size,
        );
      });
      _notifyZoom();
      return;
    }
    final delta = event.localPosition - _lastSinglePointer;
    _lastSinglePointer = event.localPosition;
    if (!_zoomed) return;
    setState(() => _offset = _clampOffset(_offset + delta, size));
  }

  void _pointerUp(PointerEvent event) {
    _pointers.remove(event.pointer);
    if (_pointers.length == 1) {
      _lastSinglePointer = _pointers.values.first;
    } else if (_pointers.isEmpty) {
      if (_scale < 1.001) {
        setState(() {
          _scale = 1;
          _offset = Offset.zero;
        });
      }
      _notifyZoom();
    }
  }

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) {
      final size = constraints.biggest;
      return Listener(
        behavior: HitTestBehavior.opaque,
        onPointerDown: _pointerDown,
        onPointerMove: (event) => _pointerMove(event, size),
        onPointerUp: _pointerUp,
        onPointerCancel: _pointerUp,
        child: ClipRect(
          child: Transform(
            alignment: Alignment.center,
            transform: Matrix4.identity()
              ..translateByDouble(_offset.dx, _offset.dy, 0, 1)
              ..scaleByDouble(_scale, _scale, 1, 1),
            child: Center(child: widget.child),
          ),
        ),
      );
    },
  );
}
