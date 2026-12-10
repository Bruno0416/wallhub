import 'package:intl/intl.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Pure display helpers for the wallpaper detail screen. Everything here derives from provider
/// data; nothing is invented.

int _gcd(int a, int b) => b == 0 ? a : _gcd(b, a % b);

/// Conventional names for ratios whose reduced form is not what people say (8:5 is "16:10").
const _conventionalRatios = <(int, int), (int, int)>{
  (8, 5): (16, 10),
  (5, 8): (10, 16),
};

/// Largest side of a reduced ratio still shown as is; beyond that the closest common ratio (within
/// [_ratioTolerance]) is used, otherwise a decimal such as "2.35:1".
const _maxReducedSide = 32;
const _ratioTolerance = 0.03;
const _commonRatios = <(int, int)>[
  (16, 9),
  (16, 10),
  (21, 9),
  (32, 9),
  (4, 3),
  (3, 2),
  (5, 4),
  (1, 1),
  (9, 16),
  (10, 16),
  (9, 21),
  (9, 32),
  (3, 4),
  (2, 3),
  (4, 5),
  (9, 20),
  (9, 19),
];

/// Aspect ratio as "16:9", "9:20", ... Returns null for degenerate sizes.
String? aspectRatioLabel(int width, int height) {
  if (width <= 0 || height <= 0) return null;
  final g = _gcd(width, height);
  var ratio = (width ~/ g, height ~/ g);
  ratio = _conventionalRatios[ratio] ?? ratio;
  if (ratio.$1 <= _maxReducedSide && ratio.$2 <= _maxReducedSide) {
    return '${ratio.$1}:${ratio.$2}';
  }
  final value = width / height;
  for (final common in _commonRatios) {
    final target = common.$1 / common.$2;
    if ((value - target).abs() / target <= _ratioTolerance) {
      return '${common.$1}:${common.$2}';
    }
  }
  final decimal = NumberFormat('0.##', 'en').format(value);
  return value >= 1
      ? '$decimal:1'
      : '1:${NumberFormat('0.##', 'en').format(1 / value)}';
}

/// "JPEG", "PNG", ... from a mime type; null when unknown.
String? formatFromMime(String? mime) {
  if (mime == null) return null;
  final sub = mime.split('/').last.trim().toLowerCase();
  if (sub.isEmpty) return null;
  return switch (sub) {
    'jpeg' || 'jpg' => 'JPEG',
    _ => sub.toUpperCase(),
  };
}

/// Byte size as "950 B", "1.4 MB", "2.3 GB" (binary multiples) with the locale's decimal
/// separator. Unit symbols are international and not translated.
String formatBytes(int bytes, String locale) {
  if (bytes < 1024) return '$bytes B';
  const units = ['KB', 'MB', 'GB', 'TB'];
  var value = bytes / 1024;
  var unit = 0;
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024;
    unit++;
  }
  final fmt = NumberFormat(value >= 100 ? '#,##0' : '#,##0.0', locale);
  return '${fmt.format(value)} ${units[unit]}';
}

/// Compact count: 1.2K, 3.4M (localised).
String formatCount(int value, String locale) =>
    NumberFormat.compact(locale: locale).format(value);

/// Upload date, localised (for example "Dec 10, 2025").
String formatDate(int epochMillis, String locale) =>
    DateFormat.yMMMd(locale)
        .format(DateTime.fromMillisecondsSinceEpoch(epochMillis));

/// "1440 × 3200 · 9:20 · JPEG · 1.4 MB"; omits unknown parts.
String metadataLine(WallpaperSummary summary, String locale) {
  final parts = <String>[
    '${summary.width} × ${summary.height}',
    ?aspectRatioLabel(summary.width, summary.height),
    ?formatFromMime(summary.mime),
    if (summary.fileSize != null)
      formatBytes(summary.fileSize!.toInt(), locale),
  ];
  return parts.join(' · ');
}

/// "#RRGGBB" for a `0xRRGGBB` colour. Display only; colour work stays in Rust.
String hexOf(int rgb) =>
    '#${(rgb & 0xFFFFFF).toRadixString(16).padLeft(6, '0').toUpperCase()}';
