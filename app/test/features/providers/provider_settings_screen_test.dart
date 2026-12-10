import 'dart:async';

import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/providers/presentation/screens/provider_settings_screen.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:morph_expressive/morph_expressive.dart';

import '../library/library_test_support.dart';

const _secret = 'sk-test-0123456789';

void main() {
  late FeatureFakes fakes;

  setUp(() => fakes = FeatureFakes());

  Future<void> pump(
    WidgetTester tester, {
    String id = 'wallhaven',
    Locale locale = const Locale('en'),
    double textScale = 1.0,
  }) async {
    await pumpFeature(
      tester,
      ProviderSettingsScreen(providerId: id),
      overrides: fakes.overrides,
      locale: locale,
      textScale: textScale,
      size: const Size(400, 2000),
    );
    await settle(tester);
  }

  Future<void> enterKeyAndSave(
    WidgetTester tester, [
    String key = _secret,
  ]) async {
    await tester.enterText(find.byType(MorphTextField), key);
    await tester.pump();
    await tester.tap(find.widgetWithText(MorphButton, 'Save key'));
    await settle(tester);
  }

  /// The Switch of a content row, found through its semantic label.
  Finder ratingSwitch(String label) => find.byWidgetPredicate(
    (w) => w is MorphSwitch && w.semanticLabel == label,
  );

  bool switchValue(WidgetTester tester, String label) =>
      tester.widget<MorphSwitch>(ratingSwitch(label)).value;

  bool switchEnabled(WidgetTester tester, String label) =>
      tester.widget<MorphSwitch>(ratingSwitch(label)).onChanged != null;

  testWidgets('shows the provider, website link and a masked key field', (
    tester,
  ) async {
    await pump(tester);
    expect(find.text('Wallhaven'), findsWidgets);
    expect(find.text('Open the Wallhaven website'), findsOneWidget);
    expect(find.text('No API key added'), findsOneWidget);
    expect(
      find.textContaining('sent only to the Wallhaven API'),
      findsOneWidget,
    );
    final field = tester.widget<EditableText>(find.byType(EditableText));
    expect(field.obscureText, isTrue);
    // Saving is disabled until something is typed.
    expect(
      tester
          .widget<MorphButton>(find.widgetWithText(MorphButton, 'Save key'))
          .onPressed,
      isNull,
    );
  });

  testWidgets('a valid key is checked, stored and never shown again', (
    tester,
  ) async {
    fakes.providers.gate = Completer<void>();
    await pump(tester);
    await tester.enterText(find.byType(MorphTextField), _secret);
    await tester.pump();
    await tester.tap(find.widgetWithText(MorphButton, 'Save key'));
    await tester.pump();
    expect(find.text('Checking the key…'), findsOneWidget);

    fakes.providers.gate!.complete();
    await settle(tester);
    expect(fakes.providers.validated, [_secret]);
    expect(fakes.providers.applied, [_secret]);
    expect(fakes.credentials.values['wallhaven'], _secret);
    expect(find.text('Key accepted and saved.'), findsOneWidget);
    expect(find.text('API key added'), findsOneWidget);
    // The key is gone from the field and from the screen.
    expect(find.text(_secret), findsNothing);
    expect(
      tester.widget<EditableText>(find.byType(EditableText)).controller.text,
      isEmpty,
    );
  });

  testWidgets('adding a key never turns restricted content on', (tester) async {
    await pump(tester);
    expect(switchValue(tester, 'Restricted'), isFalse);
    expect(switchEnabled(tester, 'Restricted'), isFalse);
    expect(
      find.text('Add an API key to allow restricted content.'),
      findsOneWidget,
    );

    await enterKeyAndSave(tester);
    expect(fakes.providers.hasCredential, isTrue);
    // Now allowed, but still off, and nothing was written to the ratings.
    expect(switchEnabled(tester, 'Restricted'), isTrue);
    expect(switchValue(tester, 'Restricted'), isFalse);
    expect(fakes.providers.savedRatings, isEmpty);
    expect(fakes.providers.enabled, isNot(contains(ContentRating.restricted)));
  });

  testWidgets('a rejected key is not stored', (tester) async {
    fakes.providers.validation = false;
    await pump(tester);
    await enterKeyAndSave(tester);
    expect(
      find.text('The provider rejected this key. Check it and try again.'),
      findsOneWidget,
    );
    expect(fakes.providers.applied, isEmpty);
    expect(fakes.credentials.values, isEmpty);
    expect(find.text('No API key added'), findsOneWidget);
  });

  testWidgets('an invalidApiKey error counts as rejected', (tester) async {
    fakes.providers.validation = const BridgeError(
      kind: ErrorKind.invalidApiKey,
    );
    await pump(tester);
    await enterKeyAndSave(tester);
    expect(find.textContaining('rejected this key'), findsOneWidget);
    expect(fakes.credentials.values, isEmpty);
  });

  testWidgets('offline: says it could not check and keeps nothing', (
    tester,
  ) async {
    fakes.providers.validation = const BridgeError(kind: ErrorKind.offline);
    await pump(tester);
    await enterKeyAndSave(tester);
    expect(find.textContaining("you're offline"), findsOneWidget);
    expect(fakes.credentials.values, isEmpty);
    expect(fakes.providers.applied, isEmpty);
    // The typed key stays so the user can retry.
    expect(
      tester.widget<EditableText>(find.byType(EditableText)).controller.text,
      _secret,
    );
  });

  testWidgets('other errors use the common error text', (tester) async {
    fakes.providers.validation = const BridgeError(kind: ErrorKind.rateLimited);
    await pump(tester);
    await enterKeyAndSave(tester);
    expect(
      find.text('Too many requests. Wait a moment and try again.'),
      findsOneWidget,
    );
    expect(fakes.credentials.values, isEmpty);
  });

  testWidgets('removing the key asks first and turns restricted content off', (
    tester,
  ) async {
    fakes.providers
      ..hasCredential = true
      ..enabled = [ContentRating.safe, ContentRating.restricted];
    fakes.credentials.values['wallhaven'] = _secret;
    await pump(tester);
    expect(find.text('API key added'), findsOneWidget);

    await tester.tap(find.widgetWithText(MorphButton, 'Remove key'));
    await settle(tester);
    expect(find.text('Remove the API key?'), findsOneWidget);
    await tester.tap(find.text('Cancel'));
    await settle(tester);
    expect(fakes.credentials.values, isNotEmpty);

    await tester.tap(find.widgetWithText(MorphButton, 'Remove key'));
    await settle(tester);
    await tester.tap(find.widgetWithText(MorphButton, 'Remove key').last);
    await settle(tester);
    expect(fakes.credentials.values, isEmpty);
    expect(fakes.providers.applied, [null]);
    expect(fakes.providers.enabled, [ContentRating.safe]);
    expect(find.text('API key removed'), findsOneWidget);
    expect(find.text('No API key added'), findsOneWidget);
  });

  testWidgets('content switches save and keep at least one type on', (
    tester,
  ) async {
    await pump(tester);
    expect(switchValue(tester, 'Safe'), isTrue);
    expect(switchValue(tester, 'Sketchy'), isTrue);

    await tester.tap(ratingSwitch('Sketchy'));
    await settle(tester);
    expect(fakes.providers.enabled, [ContentRating.safe]);
    expect(switchValue(tester, 'Sketchy'), isFalse);
    // Safe is now the last one on and cannot be turned off.
    expect(switchEnabled(tester, 'Safe'), isFalse);
    expect(find.text('Keep at least one type on.'), findsOneWidget);
  });

  testWidgets('an unknown provider says so', (tester) async {
    await pump(tester, id: 'nope');
    expect(find.text("This provider isn't available."), findsOneWidget);
  });

  testWidgets('Spanish at 200% text scale does not overflow', (tester) async {
    await pump(tester, locale: const Locale('es'), textScale: 2.0);
    expect(find.text('Clave de API'), findsWidgets);
    expect(find.text('Guardar clave'), findsOneWidget);
    expect(
      '${tester.takeException() ?? 'Warning: This application'}',
      startsWith('Warning: This application'),
    );
  });
}
