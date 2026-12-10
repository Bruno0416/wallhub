import 'dart:async';

import 'package:app/app/navigation/router.dart';
import 'package:app/core/bridge/engine.dart';
import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';
import 'package:app/core/images/image_file_source.dart';
import 'package:app/features/collections/domain/collections_repository.dart';
import 'package:app/features/collections/presentation/state/collections_state.dart';
import 'package:app/features/downloads/domain/downloads_repository.dart';
import 'package:app/features/downloads/domain/gallery_publisher.dart';
import 'package:app/features/downloads/presentation/state/downloads_state.dart';
import 'package:app/features/feed/domain/feed_repository.dart';
import 'package:app/features/feed/presentation/state/feed_state.dart';
import 'package:app/features/library/domain/favorites_repository.dart';
import 'package:app/features/library/presentation/state/favorites_state.dart';
import 'package:app/features/providers/domain/provider_repository.dart';
import 'package:app/features/providers/presentation/state/provider_state.dart';
import 'package:app/features/wallpaper_details/domain/wallpaper_details_repository.dart';
import 'package:app/features/wallpaper_details/presentation/screens/wallpaper_details_screen.dart';
import 'package:app/features/wallpaper_details/presentation/state/wallpaper_details_state.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:morph_expressive/morph_expressive.dart' show MorphIconButton;
import 'package:material_ui/material_ui.dart' show Scaffold;

import '../../helpers/fake_images.dart';
import '../../helpers/pump_router_app.dart';
import '../../helpers/fake_rust.dart' show sampleSummary, wallhavenInfo;

class FakeDetailsRepository implements WallpaperDetailsRepository {
  /// Returned by `detail`, or thrown when it is an error.
  Object result = WallpaperDetail(
    summary: sampleSummary(0),
    tags: [
      Tag(id: '1', name: 'mountains', rating: ContentRating.safe),
      Tag(id: '2', name: 'lake', rating: ContentRating.safe),
    ],
    uploader: 'alice',
  );
  int calls = 0;
  FitResult? fit = const FitResult(
    scale: 1,
    cropFraction: 0.12,
    requiresUpscaling: true,
    class_: FitClass.compatible,
  );

  @override
  Future<WallpaperDetail> detail(WallpaperKey key) async {
    calls++;
    final r = result;
    if (r is WallpaperDetail) return r;
    throw r;
  }

  @override
  FitResult? evaluateFit(int width, int height, ScreenSpec screen) => fit;
}

class FakeCollections implements CollectionsRepository {
  FakeCollections(this.folders, {Set<int>? member}) : member = member ?? {};

  final List<Folder> folders;
  final Set<int> member;
  final List<String> calls = [];
  Object? failWith;
  int _nextId = 100;

  static Folder folder(int id, String name, {int count = 0}) => Folder(
    id: id,
    name: name,
    itemCount: count,
    coverThumbs: const [],
    createdAt: 0,
    updatedAt: 0,
  );

  @override
  Future<List<Folder>> list() async => [...folders];

  @override
  Future<Folder> create(String name) async {
    calls.add('create:$name');
    if (name.trim().isEmpty) {
      throw const BridgeError(kind: ErrorKind.invalidInput);
    }
    if (folders.any((f) => f.name.toLowerCase() == name.toLowerCase())) {
      throw const BridgeError(kind: ErrorKind.alreadyExists);
    }
    final created = folder(_nextId++, name);
    folders.insert(0, created);
    return created;
  }

  @override
  Future<void> add(int collectionId, WallpaperSummary summary) async {
    calls.add('add:$collectionId');
    if (failWith != null) throw failWith!;
    member.add(collectionId);
  }

  @override
  Future<void> remove(int collectionId, WallpaperKey key) async {
    calls.add('remove:$collectionId');
    if (failWith != null) throw failWith!;
    member.remove(collectionId);
  }

  @override
  Future<Set<int>> containing(WallpaperKey key) async => {...member};

  @override
  Future<Folder> rename(int collectionId, String name) =>
      throw UnimplementedError();

  @override
  Future<void> delete(int collectionId) => throw UnimplementedError();

  @override
  Future<List<LibraryItem>> items(
    int collectionId, {
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) => throw UnimplementedError();
}

class FakeFavorites implements FavoritesRepository {
  final Set<WallpaperKey> keysSet = {};
  Object? failWith;

  @override
  Future<bool> setFavorite(
    WallpaperSummary summary, {
    required bool favorite,
  }) async {
    if (failWith != null) throw failWith!;
    favorite ? keysSet.add(summary.key) : keysSet.remove(summary.key);
    return favorite;
  }

  @override
  Future<List<WallpaperKey>> keys() async => [...keysSet];

  @override
  Future<List<LibraryItem>> list({
    required LibrarySort sort,
    required int offset,
    required int limit,
  }) async => const [];
}

class FakeDownloads implements DownloadsRepository {
  final controller = StreamController<DownloadEvent>.broadcast();
  List<DownloadRecord> records = [];
  Object? startFailure;
  int starts = 0;
  int cancels = 0;
  int retries = 0;

  @override
  Stream<DownloadEvent> events() => controller.stream;

  @override
  Future<List<DownloadRecord>> list() async => [...records];

  @override
  Future<List<CommitRequest>> pendingCommits() async => const [];

  @override
  Future<DownloadRecord> start(WallpaperSummary summary) async {
    starts++;
    if (startFailure != null) throw startFailure!;
    return record(summary, DownloadState.queued);
  }

  @override
  Future<void> cancel(int downloadId) async => cancels++;

  @override
  Future<DownloadRecord> retry(int downloadId) async {
    retries++;
    return record(records.first.summary, DownloadState.queued);
  }

  @override
  Future<DownloadRecord> commitDone(int downloadId, String contentUri) =>
      throw UnimplementedError();

  @override
  Future<DownloadRecord> commitFailed(int downloadId, ErrorKind kind) =>
      throw UnimplementedError();

  @override
  Future<DownloadRecord> markMissing(int downloadId) =>
      throw UnimplementedError();

  @override
  Future<void> removeRecord(int downloadId) async {}

  /// Pushes a state change as the engine would.
  void emit(DownloadRecord r) => controller.add(
    DownloadEvent(
      kind: DownloadEventKind.changed,
      downloadId: r.id,
      bytesDone: r.bytesDone,
      record: r,
    ),
  );

  static DownloadRecord record(
    WallpaperSummary summary,
    DownloadState state, {
    int done = 0,
    int? total,
    ErrorKind? error,
    String? contentUri,
  }) => DownloadRecord(
    id: 1,
    summary: summary,
    state: state,
    bytesDone: BigInt.from(done),
    bytesTotal: total == null ? null : BigInt.from(total),
    displayName: 'wallpaper.jpg',
    mime: 'image/jpeg',
    contentUri: contentUri,
    error: error,
    createdAt: 0,
    updatedAt: 0,
  );
}

class FakeGallery implements GalleryPublisher {
  bool opens = true;
  int opened = 0;

  @override
  Future<PublishResult> publishImage({
    required String tempPath,
    required String displayName,
    required String mime,
  }) => throw UnimplementedError();

  @override
  Future<bool> exists(String contentUri) async => true;

  @override
  Future<bool> open(String contentUri, {String? mime}) async {
    opened++;
    return opens;
  }
}

class QuietFeed implements FeedRepository {
  final List<(String, SearchQuery)> opened = [];
  List<WallpaperSummary> items = const [];

  @override
  Future<FeedHandle> open({
    required String providerId,
    required String context,
    required SearchQuery query,
  }) async {
    opened.add((context, query));
    return FeedHandle(
      feedId: BigInt.from(opened.length),
      generation: BigInt.from(opened.length),
    );
  }

  @override
  Future<FeedPage> nextPage({
    required BigInt feedId,
    required BigInt generation,
  }) async =>
      FeedPage(generation: generation, items: items, page: 1, endReached: true);

  @override
  Future<void> close(BigInt feedId) async {}
}

class FakeProviders implements ProviderRepository {
  @override
  Future<List<ProviderInfo>> list() async => [wallhavenInfo()];

  @override
  Future<ProviderSettings> settings(String providerId) async =>
      ProviderSettings(
        providerId: providerId,
        enabledRatings: const [ContentRating.safe],
      );

  @override
  Future<void> saveSettings(ProviderSettings settings) async {}

  @override
  Future<void> applyCredential(String providerId, String? secret) async {}

  @override
  Future<bool> validateCredential(String providerId, String secret) async =>
      true;
}

class DetailsHarness {
  DetailsHarness({List<Folder>? folders})
    : collections = FakeCollections(
        folders ??
            [
              FakeCollections.folder(1, 'Nature', count: 3),
              FakeCollections.folder(2, 'Dark'),
            ],
      );

  final details = FakeDetailsRepository();
  final FakeCollections collections;
  final favorites = FakeFavorites();
  final downloads = FakeDownloads();
  final gallery = FakeGallery();
  final feed = QuietFeed();

  List<Override> get overrides => [
    engineProvider.overrideWith(
      (ref) async => const CoreInfo(schemaVersion: 1, interruptedDownloads: 0),
    ),
    wallpaperDetailsRepositoryProvider.overrideWithValue(details),
    collectionsRepositoryProvider.overrideWithValue(collections),
    favoritesRepositoryProvider.overrideWithValue(favorites),
    downloadsRepositoryProvider.overrideWithValue(downloads),
    galleryPublisherProvider.overrideWithValue(gallery),
    imageFileSourceProvider.overrideWithValue(FakeImageSource()),
    feedRepositoryProvider.overrideWithValue(feed),
    providerRepositoryProvider.overrideWithValue(FakeProviders()),
  ];
}

/// The Morph icon button labelled [tooltip] (Morph does not build a Material Tooltip).
Finder iconButton(String tooltip) => find.byWidgetPredicate(
  (w) => w is MorphIconButton && w.tooltip == tooltip,
  description: 'MorphIconButton($tooltip)',
);

/// Pumps the detail screen of [summary] as the route [Routes.wallpaper], with a home route below
/// it so back navigation is observable.
Future<GoRouter> pumpDetails(
  WidgetTester tester,
  DetailsHarness h,
  WallpaperSummary summary, {
  double textScale = 1.0,
  Size size = const Size(400, 900),
  Locale locale = const Locale('en'),
}) async {
  final router = GoRouter(
    initialLocation: '/',
    routes: [
      GoRoute(
        path: '/',
        builder: (context, state) => const Scaffold(body: Text('home')),
      ),
      GoRoute(
        path: Routes.wallpaper,
        builder: (context, state) =>
            WallpaperDetailsScreen(summary: state.extra! as WallpaperSummary),
      ),
      GoRoute(
        path: Routes.explore,
        builder: (context, state) =>
            const Scaffold(body: Text('explore-route')),
      ),
    ],
  );
  await pumpRouterApp(
    tester,
    router,
    overrides: h.overrides,
    locale: locale,
    textScale: textScale,
    size: size,
  );
  router.push(Routes.wallpaper, extra: summary);
  await tester.pumpAndSettle();
  return router;
}
