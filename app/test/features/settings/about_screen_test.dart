import 'package:app/app/bootstrap/dependencies.dart' show packageInfoProvider;
import 'package:app/app/config/product.dart';
import 'package:app/features/settings/presentation/screens/about_screen.dart';
import 'package:app/features/settings/presentation/state/font_licence.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show LicensePage;
import 'package:package_info_plus/package_info_plus.dart';

import '../library/library_test_support.dart';

void main() {
  late FeatureFakes fakes;

  setUp(() {
    fakes = FeatureFakes();
    resetFontLicenceRegistration();
  });

  Future<void> pump(WidgetTester tester, {Object? version}) async {
    await pumpFeature(
      tester,
      const AboutScreen(),
      overrides: [
        ...fakes.overrides,
        packageInfoProvider.overrideWith(
          (ref) async => version is Exception
              ? throw version
              : PackageInfo(
                  appName: Product.name,
                  packageName: 'x',
                  version: '1.2.3',
                  buildNumber: '4',
                ),
        ),
      ],
    );
    await settle(tester);
  }

  testWidgets('shows the product name, version and provider credit', (
    tester,
  ) async {
    await pump(tester);
    expect(find.text(Product.name), findsOneWidget);
    expect(find.text('Version 1.2.3'), findsOneWidget);
    expect(find.text('Visit Wallhaven'), findsOneWidget);
    expect(
      find.text(
        'Wallpapers and metadata from Wallhaven. Every wallpaper belongs to its author.',
      ),
      findsOneWidget,
    );
    expect(find.textContaining('SIL Open Font License 1.1'), findsOneWidget);
  });

  testWidgets('says when the version cannot be read', (tester) async {
    await pump(tester, version: Exception('no package info'));
    expect(find.text('Version unavailable'), findsOneWidget);
  });

  testWidgets('opens Flutter\'s licence page', (tester) async {
    registerFontLicence(load: () async => 'OFL text');
    await pump(tester);
    await tester.tap(find.text('Open-source licences'));
    await settle(tester);
    expect(find.byType(LicensePage), findsOneWidget);
  });
}
