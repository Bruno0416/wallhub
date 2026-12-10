import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:app/app/theme/theme.dart';
import 'package:app/shared/widgets/section_header.dart';

import 'pump_app.dart';

void main() {
  testWidgets('renders title as a semantic header with token text style', (
    tester,
  ) async {
    final SemanticsHandle handle = tester.ensureSemantics();
    await pumpApp(tester, const SectionHeader(title: 'Folders'));
    expect(
      tester.getSemantics(find.text('Folders')),
      isSemantics(isHeader: true),
    );
    final Text text = tester.widget<Text>(find.text('Folders'));
    expect(text.style!.fontSize, TypeTokens.titleSmall.fontSize);
    expect(text.style!.color, lightColorTokens.onSurfaceVariant);
    handle.dispose();
  });

  testWidgets('shows the trailing widget at the end', (tester) async {
    await pumpApp(
      tester,
      const SectionHeader(title: 'Recent', trailing: Text('See all')),
    );
    expect(find.text('See all'), findsOneWidget);
    expect(
      tester.getTopLeft(find.text('See all')).dx,
      greaterThan(tester.getTopLeft(find.text('Recent')).dx),
    );
  });
}
