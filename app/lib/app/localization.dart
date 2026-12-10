import 'package:app/l10n/app_localizations.dart';
import 'package:material_ui/material_ui.dart' show GlobalMaterialLocalizations;
import 'package:flutter/widgets.dart' show LocalizationsDelegate;

/// Every localisation delegate the app (and its widget tests) installs: the generated app strings
/// plus Flutter's recommended set (`GlobalMaterialLocalizations.delegates` = Cupertino, Material
/// and widgets), so no framework widget reports an unsupported locale.
const List<LocalizationsDelegate<dynamic>> appLocalizationsDelegates = [
  AppLocalizations.delegate,
  ...GlobalMaterialLocalizations.delegates,
];
