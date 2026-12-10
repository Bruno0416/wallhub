import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/features/providers/domain/credential_store.dart';
import 'package:app/features/providers/domain/provider_repository.dart';

final providerRepositoryProvider = Provider<ProviderRepository>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);

final credentialStoreProvider = Provider<CredentialStore>(
  (ref) => throw UnimplementedError('bound in app/bootstrap/dependencies.dart'),
);

/// Providers of this build with their credential state. Invalidate after credential changes.
final providerCatalogProvider = FutureProvider<List<ProviderInfo>>((ref) async {
  await ref.watch(engineProvider.future);
  return ref.read(providerRepositoryProvider).list();
});

/// The single active remote provider (ADR-0003). Changed only from the drawer.
class ActiveProviderNotifier extends Notifier<String> {
  @override
  String build() => 'wallhaven';

  void select(String providerId) => state = providerId;
}

final activeProviderIdProvider =
    NotifierProvider<ActiveProviderNotifier, String>(
      ActiveProviderNotifier.new,
    );

/// Descriptor of the active provider (null until the catalogue loads).
final activeProviderProvider = Provider<ProviderInfo?>((ref) {
  final id = ref.watch(activeProviderIdProvider);
  final catalog = ref.watch(providerCatalogProvider).value;
  if (catalog == null) return null;
  for (final p in catalog) {
    if (p.descriptor.id == id) return p;
  }
  return catalog.isEmpty ? null : catalog.first;
});

/// Non-secret per-provider settings (enabled content ratings).
class ProviderSettingsNotifier extends AsyncNotifier<ProviderSettings> {
  ProviderSettingsNotifier(this.providerId);

  final String providerId;

  @override
  Future<ProviderSettings> build() async {
    await ref.watch(engineProvider.future);
    return ref.read(providerRepositoryProvider).settings(providerId);
  }

  Future<void> save(ProviderSettings settings) async {
    final previous = state;
    state = AsyncData(settings);
    try {
      await ref.read(providerRepositoryProvider).saveSettings(settings);
    } catch (e) {
      state = previous;
      rethrow;
    }
  }
}

final providerSettingsProvider =
    AsyncNotifierProvider.family<
      ProviderSettingsNotifier,
      ProviderSettings,
      String
    >(ProviderSettingsNotifier.new);

/// Saves or removes a provider API key: secure storage first, then the in-memory copy in Rust
/// (which invalidates that provider's feeds so restricted results never stay visible).
Future<void> updateProviderCredential(
  Ref ref,
  String providerId,
  String? secret,
) async {
  final store = ref.read(credentialStoreProvider);
  final providers = ref.read(providerRepositoryProvider);
  final value = secret?.trim() ?? '';
  if (value.isEmpty) {
    await store.delete(providerId);
    await providers.applyCredential(providerId, null);
  } else {
    await store.write(providerId, value);
    await providers.applyCredential(providerId, value);
  }
  ref.invalidate(providerCatalogProvider);
  ref.read(credentialRevisionProvider.notifier).bump();
}

/// Bumped whenever a credential changes; feed controllers watch it to reopen their sessions.
class CredentialRevision extends Notifier<int> {
  @override
  int build() => 0;

  void bump() => state++;
}

final credentialRevisionProvider = NotifierProvider<CredentialRevision, int>(
  CredentialRevision.new,
);
