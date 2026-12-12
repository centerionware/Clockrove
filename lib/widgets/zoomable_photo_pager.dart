import 'dart:math' as math;

import 'package:flutter/gestures.dart'
    show GestureDisposition, OneSequenceGestureRecognizer;
import 'package:material_ui/material_ui.dart';

/// A photo [PageView] where one finger swipes between photos and two fingers
/// pinch to zoom the photo being shown.
///
/// The gesture surface sits above the pager so a second finger still arrives
/// while the [Scrollable] is ignoring pointers during a swipe. That finger
/// cancels the swipe, returns to the current photo, and starts zooming instead.
class ZoomablePhotoPager extends StatefulWidget {
  const ZoomablePhotoPager({
    super.key,
    required this.controller,
    required this.index,
    required this.itemCount,
    required this.itemBuilder,
    this.onPageChanged,
  });

  final PageController controller;

  /// The photo currently shown. It also receives the zoom transform.
  final int index;
  final int itemCount;
  final IndexedWidgetBuilder itemBuilder;
  final ValueChanged<int>? onPageChanged;

  @override
  State<ZoomablePhotoPager> createState() => _ZoomablePhotoPagerState();
}

class _ZoomablePhotoPagerState extends State<ZoomablePhotoPager> {
  static const _maxScale = 5.0;

  final Map<int, Offset> _pointers = {};
  double _scale = 1;
  Offset _offset = Offset.zero;
  double _pinchStartDistance = 1;
  double _pinchStartScale = 1;
  Offset _pinchStartFocal = Offset.zero;
  Offset _pinchStartOffset = Offset.zero;
  Offset _lastSinglePointer = Offset.zero;
  int _pageAtGestureStart = 0;

  bool get _zoomed => _scale > 1.001;

  void _beginPinch() {
    final positions = _pointers.values.toList();
    _pinchStartDistance = math.max(1.0, (positions[0] - positions[1]).distance);
    _pinchStartFocal = (positions[0] + positions[1]) / 2;
    _pinchStartScale = _scale;
    _pinchStartOffset = _offset;
  }

  /// Returns to the photo the gesture began on, ending any swipe the first
  /// finger started. The pager may already have reported the next page while
  /// the drag was in progress, so track the starting page separately.
  void _cancelSwipe(int page) {
    if (!widget.controller.hasClients) return;
    final current = widget.controller.page;
    if (current != null && (current - page).abs() > 0.001) {
      widget.controller.jumpToPage(page);
    }
  }

  Offset _clampOffset(Offset offset, Size size) {
    final maxX = size.width * (_scale - 1) / 2;
    final maxY = size.height * (_scale - 1) / 2;
    return Offset(
      offset.dx.clamp(-maxX, maxX).toDouble(),
      offset.dy.clamp(-maxY, maxY).toDouble(),
    );
  }

  void _pointerDown(PointerDownEvent event) {
    _pointers[event.pointer] = event.localPosition;
    if (_pointers.length == 1) {
      _pageAtGestureStart = widget.index;
      _lastSinglePointer = event.localPosition;
    } else if (_pointers.length == 2) {
      _cancelSwipe(_pageAtGestureStart);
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
    } else if (_pointers.isEmpty && _scale < 1.001) {
      setState(() {
        _scale = 1;
        _offset = Offset.zero;
      });
    }
  }

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) {
      final size = constraints.biggest;
      return RawGestureDetector(
        behavior: HitTestBehavior.opaque,
        gestures: <Type, GestureRecognizerFactory>{
          _PinchGestureRecognizer:
              GestureRecognizerFactoryWithHandlers<_PinchGestureRecognizer>(
                _PinchGestureRecognizer.new,
                (_) {},
              ),
        },
        child: Listener(
          behavior: HitTestBehavior.opaque,
          onPointerDown: _pointerDown,
          onPointerMove: (event) => _pointerMove(event, size),
          onPointerUp: _pointerUp,
          onPointerCancel: _pointerUp,
          child: PageView.builder(
            controller: widget.controller,
            physics: _zoomed ? const NeverScrollableScrollPhysics() : null,
            itemCount: widget.itemCount,
            onPageChanged: widget.onPageChanged,
            itemBuilder: (context, index) {
              final child = widget.itemBuilder(context, index);
              if (index != widget.index ||
                  (!_zoomed && _offset == Offset.zero)) {
                return child;
              }
              return ClipRect(
                child: Transform(
                  alignment: Alignment.center,
                  transform: Matrix4.identity()
                    ..translateByDouble(_offset.dx, _offset.dy, 0, 1)
                    ..scaleByDouble(_scale, _scale, 1, 1),
                  child: child,
                ),
              );
            },
          ),
        ),
      );
    },
  );
}

/// Claims a two-finger gesture before the pager can turn the first finger into
/// a page swipe. One-finger drags are still left to the pager.
class _PinchGestureRecognizer extends OneSequenceGestureRecognizer {
  int _pointers = 0;

  @override
  void addAllowedPointer(PointerDownEvent event) {
    startTrackingPointer(event.pointer, event.transform);
    _pointers++;
    if (_pointers == 2) {
      resolve(GestureDisposition.accepted);
    }
  }

  @override
  void handleEvent(PointerEvent event) {
    if (event is PointerUpEvent || event is PointerCancelEvent) {
      _pointers = math.max(0, _pointers - 1);
    }
    stopTrackingIfPointerNoLongerDown(event);
  }

  @override
  void didStopTrackingLastPointer(int pointer) {
    _pointers = 0;
  }

  @override
  String get debugDescription => 'pinch to zoom';
}
