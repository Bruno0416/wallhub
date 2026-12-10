import 'package:app/features/colors/domain/color_matcher.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Bound in the composition root; overridden with fakes in tests.
final colorMatcherProvider = Provider<ColorMatcher>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);
