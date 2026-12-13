import 'dart:convert';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:clockrove/business/business_api.dart';
import 'package:clockrove/business/task_conversation_screen.dart';
import 'package:clockrove/tracking/timer_api.dart';
import 'package:clockrove/widgets/zoomable_photo_pager.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

final _pixel = base64Decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAEElEQVR4AQEFAPr/AP8AAP8FAAH/+lyI0QAAAABJRU5ErkJggg==',
);

Future<void> _waitUntil(WidgetTester tester, bool Function() ready) async {
  final deadline = DateTime.now().add(const Duration(seconds: 30));
  while (!ready() && DateTime.now().isBefore(deadline)) {
    await tester.pump(const Duration(milliseconds: 100));
  }
  expect(ready(), isTrue);
}

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('two fingers zoom a task photo instead of paging the viewer', (
    tester,
  ) async {
    final timerApi = const TimerApi();
    final businessApi = const BusinessApi();
    final suffix = DateTime.now().microsecondsSinceEpoch;
    final jobId = 'photo-zoom-job-$suffix';
    final taskId = 'photo-zoom-task-$suffix';

    final beforeJob = await timerApi.snapshot();
    final created = await timerApi.createJob(
      id: 'photo-zoom-create-$suffix',
      version: beforeJob.version,
      jobId: jobId,
      name: 'Synthetic photo zoom job $suffix',
    );
    expect(created.committed, isTrue);

    final board = await businessApi.board(jobId);
    final done = board.columns.firstWhere((column) => column.completed);
    final saved = await businessApi.saveCard(
      'photo-zoom-card-$suffix',
      board,
      TaskCard(
        id: taskId,
        columnId: done.id,
        title: 'Synthetic photo zoom task',
        description: '',
        position: 0,
        billable: false,
        currency: 'USD',
        priceMinor: '0',
      ),
    );
    expect(saved.committed, isTrue);

    final conversation = await businessApi.taskConversation(jobId, taskId);
    final attached = await businessApi.attachTaskImages(
      'photo-zoom-attach-$suffix',
      conversation,
      [
        MapEntry('photo-zoom-first-$suffix', Uint8List.fromList(_pixel)),
        MapEntry('photo-zoom-second-$suffix', Uint8List.fromList(_pixel)),
      ],
      null,
    );
    expect(attached.committed, isTrue);

    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          home: TaskConversationScreen(
            jobId: jobId,
            taskId: taskId,
            taskTitle: 'Synthetic photo zoom task',
          ),
        ),
      ),
    );

    final firstThumb = find.byKey(
      ValueKey('task-attachment-photo-zoom-first-$suffix'),
    );
    await _waitUntil(
      tester,
      () =>
          firstThumb.evaluate().isNotEmpty &&
          tester.widget<InkWell>(firstThumb).onTap != null,
    );
    await tester.tapAt(tester.getCenter(firstThumb) + const Offset(-20, 20));
    await tester.pumpAndSettle();
    final viewer = find.byType(PageView).last;
    await _waitUntil(
      tester,
      () =>
          find.text('Photo 1 of 2').evaluate().isNotEmpty &&
          find
              .descendant(of: viewer, matching: find.byType(Image))
              .evaluate()
              .isNotEmpty,
    );

    final scrollable = tester.state<ScrollableState>(
      find.descendant(of: viewer, matching: find.byType(Scrollable)),
    );
    final center = tester.getCenter(viewer);

    // One finger starts a real page swipe first. The move that crosses touch
    // slop starts the drag without moving the page, so follow it with a drag.
    final first = await tester.startGesture(center);
    await first.moveBy(const Offset(-20, 0));
    await tester.pump();
    await first.moveBy(const Offset(-60, 0));
    await tester.pump();
    expect(scrollable.position.pixels, greaterThan(0));

    // A second finger landing quickly cancels that swipe instead of paging.
    final second = await tester.startGesture(center + const Offset(20, 0));
    await tester.pump();
    expect(scrollable.position.pixels, 0);
    expect(find.text('Photo 1 of 2'), findsOneWidget);

    await first.moveBy(const Offset(-100, 0));
    await second.moveBy(const Offset(100, 0));
    await tester.pump();

    final scale = tester
        .widgetList<Transform>(
          find.descendant(
            of: find.byType(ZoomablePhotoPager),
            matching: find.byType(Transform),
          ),
        )
        .map((transform) => transform.transform.getMaxScaleOnAxis())
        .reduce(math.max);
    // The cancelled pager stays on the first photo while the pinch zooms.
    expect(scrollable.position.pixels, 0);
    expect(find.text('Photo 1 of 2'), findsOneWidget);
    expect(scale, greaterThan(1.5));

    await first.up();
    await second.up();
    await tester.pumpAndSettle();
    expect(find.text('Photo 1 of 2'), findsOneWidget);
    debugPrint(
      'CLOCKROVE_TASK_PHOTO_ZOOM page_held=true swipe_cancelled=true '
      'scale_zoomed=${scale > 1.5}',
    );
  });
}
