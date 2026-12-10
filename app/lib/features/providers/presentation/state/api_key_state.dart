import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Where the add-API-key flow of one provider is.
enum ApiKeyPhase { idle, validating, saved, rejected, offline, failed }

class ApiKeyState {
  const ApiKeyState({this.phase = ApiKeyPhase.idle, this.error});

  final ApiKeyPhase phase;

  /// The error behind [ApiKeyPhase.failed].
  final Object? error;
}

/// Validates a key with the provider before keeping it, then stores it (secure storage first,
/// then the engine's memory copy). A key is never kept when the provider rejects it, and adding
/// a key never changes which content ratings are enabled.
class ApiKeyNotifier extends Notifier<ApiKeyState> {
  ApiKeyNotifier(this.providerId);

  final String providerId;

  @override
  ApiKeyState build() => const ApiKeyState();

  Future<void> submit(String key) async {
    final value = key.trim();
    if (value.isEmpty || state.phase == ApiKeyPhase.validating) return;
    state = const ApiKeyState(phase: ApiKeyPhase.validating);
    try {
      final accepted = await ref
          .read(providerRepositoryProvider)
          .validateCredential(providerId, value);
      if (!accepted) {
        state = const ApiKeyState(phase: ApiKeyPhase.rejected);
        return;
      }
      await updateProviderCredential(ref, providerId, value);
      state = const ApiKeyState(phase: ApiKeyPhase.saved);
    } on BridgeError catch (e) {
      state = switch (e.kind) {
        ErrorKind.invalidApiKey => const ApiKeyState(
          phase: ApiKeyPhase.rejected,
        ),
        ErrorKind.offline || ErrorKind.timeout || ErrorKind.connectionFailure =>
          const ApiKeyState(phase: ApiKeyPhase.offline),
        _ => ApiKeyState(phase: ApiKeyPhase.failed, error: e),
      };
    } catch (e) {
      state = ApiKeyState(phase: ApiKeyPhase.failed, error: e);
    }
  }

  /// Deletes the key and turns restricted content off, which needs the key.
  Future<void> remove() async {
    await updateProviderCredential(ref, providerId, null);
    final settings = await ref.read(
      providerSettingsProvider(providerId).future,
    );
    if (settings.enabledRatings.contains(ContentRating.restricted)) {
      await ref
          .read(providerSettingsProvider(providerId).notifier)
          .save(
            ProviderSettings(
              providerId: providerId,
              enabledRatings: [
                for (final r in settings.enabledRatings)
                  if (r != ContentRating.restricted) r,
              ],
            ),
          );
    }
    state = const ApiKeyState();
  }
}

final apiKeyProvider = NotifierProvider.autoDispose
    .family<ApiKeyNotifier, ApiKeyState, String>(ApiKeyNotifier.new);
