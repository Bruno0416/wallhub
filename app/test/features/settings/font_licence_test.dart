import 'package:app/features/settings/presentation/state/font_licence.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test(
    'the font licence is registered once with the licence registry',
    () async {
      registerFontLicence(
        load: () async => 'SIL OPEN FONT LICENSE Version 1.1',
      );
      var secondLoaderUsed = false;
      registerFontLicence(
        load: () async {
          secondLoaderUsed = true;
          return 'ignored';
        },
      );
      final entries = await LicenseRegistry.licenses.toList();
      final font = entries.where(
        (e) => e.packages.contains(fontLicencePackage),
      );
      expect(font, isNotEmpty);
      expect(
        font.first.paragraphs.map((p) => p.text).join(' '),
        contains('SIL OPEN FONT LICENSE'),
      );
      expect(secondLoaderUsed, isFalse);
    },
  );
}
