import 'package:clockrove/main.dart' show SystemBarSafeArea;
import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';

const _bar = 48.0;

MediaQuery _padded(EdgeInsets padding, Widget child) => MediaQuery(
  data: MediaQueryData(padding: padding, viewPadding: padding),
  child: SystemBarSafeArea(child: child),
);

Widget _control(String label) => SizedBox(
  width: 140,
  height: 40,
  child: Text(label, textDirection: TextDirection.ltr),
);

void main() {
  testWidgets('bottom controls stay above the navigation bar', (tester) async {
    await tester.pumpWidget(
      _padded(
        const EdgeInsets.only(bottom: _bar),
        Align(alignment: Alignment.bottomCenter, child: _control('bottom')),
      ),
    );

    final surface = tester.getSize(find.byType(SystemBarSafeArea));
    final control = tester.getRect(find.text('bottom'));
    expect(control.bottom, lessThanOrEqualTo(surface.height - _bar));
  });

  testWidgets('side insets stay clear of the display edge', (tester) async {
    await tester.pumpWidget(
      _padded(
        const EdgeInsets.all(32),
        Align(alignment: Alignment.centerLeft, child: _control('side')),
      ),
    );

    expect(tester.getRect(find.text('side')).left, 32);
  });

  testWidgets('the status bar inset stays with each screen app bar', (
    tester,
  ) async {
    await tester.pumpWidget(
      _padded(
        const EdgeInsets.only(top: 24, bottom: _bar),
        Align(alignment: Alignment.topCenter, child: _control('top')),
      ),
    );

    expect(tester.getRect(find.text('top')).top, 0);
  });
}
