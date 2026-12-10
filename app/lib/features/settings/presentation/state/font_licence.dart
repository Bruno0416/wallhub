import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart' show rootBundle;

/// Asset holding the licence of the bundled typeface (SIL Open Font License 1.1).
const fontLicenceAsset = 'assets/fonts/OFL.txt';

/// Package name the font licence is listed under on the licences page.
const fontLicencePackage = 'Plus Jakarta Sans';

bool _registered = false;

/// Adds the bundled font's licence to Flutter's [LicenseRegistry] (shown by `showLicensePage`).
/// Safe to call repeatedly; [load] reads the licence text and defaults to the asset bundle.
void registerFontLicence({Future<String> Function()? load}) {
  if (_registered) return;
  _registered = true;
  LicenseRegistry.addLicense(() async* {
    final text =
        await (load ?? () => rootBundle.loadString(fontLicenceAsset))();
    yield LicenseEntryWithLineBreaks(<String>[fontLicencePackage], text);
  });
}

/// Test hook: forget the registration so a test can register again.
@visibleForTesting
void resetFontLicenceRegistration() => _registered = false;
