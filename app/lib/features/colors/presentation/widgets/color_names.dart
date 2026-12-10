import 'package:app/l10n/app_localizations.dart';
import 'package:app/features/colors/domain/color_format.dart';

/// Localised name of a provider palette color, or null for any other color. A color has no
/// name of its own, so screen readers get this plus the hex value.
String? colorName(AppLocalizations l10n, int rgb) => switch (rgb & 0xFFFFFF) {
  0x660000 => l10n.colorName660000,
  0x990000 => l10n.colorName990000,
  0xcc0000 => l10n.colorNameCC0000,
  0xcc3333 => l10n.colorNameCC3333,
  0xea4c88 => l10n.colorNameEA4C88,
  0x993399 => l10n.colorName993399,
  0x663399 => l10n.colorName663399,
  0x333399 => l10n.colorName333399,
  0x0066cc => l10n.colorName0066CC,
  0x0099cc => l10n.colorName0099CC,
  0x66cccc => l10n.colorName66CCCC,
  0x77cc33 => l10n.colorName77CC33,
  0x669900 => l10n.colorName669900,
  0x336600 => l10n.colorName336600,
  0x666600 => l10n.colorName666600,
  0x999900 => l10n.colorName999900,
  0xcccc33 => l10n.colorNameCCCC33,
  0xffff00 => l10n.colorNameFFFF00,
  0xffcc33 => l10n.colorNameFFCC33,
  0xff9900 => l10n.colorNameFF9900,
  0xff6600 => l10n.colorNameFF6600,
  0xcc6633 => l10n.colorNameCC6633,
  0x996633 => l10n.colorName996633,
  0x663300 => l10n.colorName663300,
  0x000000 => l10n.colorName000000,
  0x999999 => l10n.colorName999999,
  0xcccccc => l10n.colorNameCCCCCC,
  0xffffff => l10n.colorNameFFFFFF,
  0x424153 => l10n.colorName424153,
  _ => null,
};

/// Name and hex ("Pink, #EA4C88"), or only the hex when the color has no name.
String colorDescription(AppLocalizations l10n, int rgb) {
  final hex = hexText(rgb);
  final name = colorName(l10n, rgb);
  return name == null ? hex : l10n.colorNameWithHex(name, hex);
}
