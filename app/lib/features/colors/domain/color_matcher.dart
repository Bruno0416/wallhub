import 'package:app/core/bridge/generated/api/mirror.dart';

/// Colour maths run by the engine (OKLab). Synchronous and cheap.
abstract interface class ColorMatcher {
  /// 0xRRGGBB from `#RGB`/`#RRGGBB` (with or without `#`); null when invalid.
  int? parseHex(String input);

  /// `#RRGGBB`, upper-case.
  String formatHex(int rgb);

  /// Nearest colour of [palette] to [rgb]; null for an empty palette.
  ColorMatch? nearest(List<int> palette, int rgb);
}
