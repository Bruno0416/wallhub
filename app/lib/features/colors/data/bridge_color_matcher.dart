import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/bridge/generated/api/tools.dart' as bridge;
import 'package:app/features/colors/domain/color_matcher.dart';

class BridgeColorMatcher implements ColorMatcher {
  const BridgeColorMatcher();

  @override
  int? parseHex(String input) => bridge.colorParseHex(input: input);

  @override
  String formatHex(int rgb) => bridge.colorFormatHex(rgb: rgb);

  @override
  ColorMatch? nearest(List<int> palette, int rgb) =>
      bridge.colorNearest(palette: palette, rgb: rgb);
}
