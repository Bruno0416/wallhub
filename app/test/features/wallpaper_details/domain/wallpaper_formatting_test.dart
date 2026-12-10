import 'package:app/shared/formatting/wallpaper_formatting.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('aspectRatioLabel', () {
    test('reduces common ratios', () {
      expect(aspectRatioLabel(3840, 2160), '16:9');
      expect(aspectRatioLabel(1440, 3200), '9:20');
      expect(aspectRatioLabel(1080, 1920), '9:16');
      expect(aspectRatioLabel(1000, 1000), '1:1');
    });

    test('uses the conventional name for 16:10', () {
      expect(aspectRatioLabel(1920, 1200), '16:10');
      expect(aspectRatioLabel(1200, 1920), '10:16');
    });

    test('maps awkward reductions to a nearby common ratio', () {
      expect(aspectRatioLabel(2560, 1080), '21:9');
      expect(aspectRatioLabel(3440, 1440), '21:9');
    });

    test('falls back to a decimal ratio', () {
      expect(aspectRatioLabel(2999, 1000), '3:1');
    });

    test('is null for degenerate sizes', () {
      expect(aspectRatioLabel(0, 100), isNull);
      expect(aspectRatioLabel(100, -1), isNull);
    });
  });

  group('formatBytes', () {
    test('formats units with the locale separator', () {
      expect(formatBytes(512, 'en'), '512 B');
      expect(formatBytes(1536, 'en'), '1.5 KB');
      expect(formatBytes(1500000, 'en'), '1.4 MB');
      expect(formatBytes(1500000, 'es'), '1,4 MB');
      expect(formatBytes(3 * 1024 * 1024 * 1024, 'en'), '3.0 GB');
    });
  });

  group('formatFromMime', () {
    test('names the format', () {
      expect(formatFromMime('image/jpeg'), 'JPEG');
      expect(formatFromMime('image/png'), 'PNG');
      expect(formatFromMime('image/webp'), 'WEBP');
      expect(formatFromMime(null), isNull);
    });
  });

  test('hexOf is upper-case and padded', () {
    expect(hexOf(0x0066cc), '#0066CC');
    expect(hexOf(0), '#000000');
  });
}
