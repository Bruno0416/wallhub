import 'package:app/app/theme/theme.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('light theme uses dark status bar icons on a transparent bar', () {
    final style = AppTheme.systemUiStyle(Brightness.light);
    expect(style.statusBarIconBrightness, Brightness.dark);
    expect(style.statusBarColor, const Color(0x00000000));
  });

  test('dark theme uses light status bar icons', () {
    final style = AppTheme.systemUiStyle(Brightness.dark);
    expect(style.statusBarIconBrightness, Brightness.light);
  });

  testWidgets('the app builder declares the default system bar region', (
    tester,
  ) async {
    await tester.pumpWidget(
      Builder(
        builder: (context) => AppTheme.builder(context, const SizedBox()),
      ),
    );
    expect(find.byType(AnnotatedRegion<SystemUiOverlayStyle>), findsOneWidget);
  });
}
