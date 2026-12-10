import 'dart:io';

import 'package:app/app/config/product.dart';
import 'package:flutter_test/flutter_test.dart';

/// project.toml `[product] name` is the single source; Gradle reads it for Android labels and
/// the gallery folder, and Dart must declare the same value.
void main() {
  test('Product.name matches project.toml', () {
    final toml = File('../project.toml').readAsStringSync();
    final start = toml.indexOf('\n[product]');
    expect(
      start,
      isNonNegative,
      reason: 'project.toml has no [product] section',
    );
    final next = toml.indexOf('\n[', start + 1);
    final section = toml.substring(start, next < 0 ? toml.length : next);
    final name = RegExp(
      r'^name\s*=\s*"([^"]+)"',
      multiLine: true,
    ).firstMatch(section);
    expect(name?.group(1), Product.name);
  });
}
