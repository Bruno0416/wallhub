/// `#RRGGBB` upper-case for a colour stored as `0xRRGGBB`. Display formatting only; parsing and
/// palette matching live behind the `ColorMatcher` contract.
String hexText(int rgb) =>
    '#${(rgb & 0xFFFFFF).toRadixString(16).padLeft(6, '0').toUpperCase()}';
