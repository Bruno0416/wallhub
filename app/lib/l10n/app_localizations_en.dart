// ignore: unused_import
import 'package:intl/intl.dart' as intl;

import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class AppLocalizationsEn extends AppLocalizations {
  AppLocalizationsEn([String locale = 'en']) : super(locale);

  @override
  String get collectionsEmptyTitle => 'No collections yet';

  @override
  String get collectionsEmptyBody =>
      'Group wallpapers from any provider into collections of your own.';

  @override
  String get collectionsNew => 'New collection';

  @override
  String get collectionsNameLabel => 'Name';

  @override
  String get collectionsCreateTitle => 'New collection';

  @override
  String get collectionsRenameTitle => 'Rename collection';

  @override
  String get collectionsNameInvalid => 'Enter a name for the collection.';

  @override
  String get collectionsNameTaken =>
      'You already have a collection with that name.';

  @override
  String get collectionsDeleteTitle => 'Delete this collection?';

  @override
  String collectionsDeleteBody(String name) {
    return '\"$name\" will be deleted. The wallpapers in it are not deleted.';
  }

  @override
  String get collectionsDeleted => 'Collection deleted';

  @override
  String collectionsItemCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count wallpapers',
      one: '1 wallpaper',
      zero: 'Empty',
    );
    return '$_temp0';
  }

  @override
  String collectionsOptionsTooltip(String name) {
    return 'Options for $name';
  }

  @override
  String get collectionsLoadErrorTitle => 'Couldn\'t load your collections';

  @override
  String get collectionEmptyTitle => 'This collection is empty';

  @override
  String get collectionEmptyBody => 'Add wallpapers from their detail screen.';

  @override
  String get collectionRemoveItemTooltip => 'Remove from collection';

  @override
  String get collectionItemRemoved => 'Removed from collection';

  @override
  String get collectionNotFoundTitle => 'This collection no longer exists';

  @override
  String get collectionLoadErrorTitle => 'Couldn\'t load this collection';

  @override
  String get colorsInfoTooltip => 'About colour search';

  @override
  String get colorsInfoTitle => 'How colour search works';

  @override
  String colorsInfoBody(String provider) {
    return '$provider filters by a fixed palette of colours, not by any colour. If you enter a custom colour, the app picks the closest palette colour and tells you how close it is.';
  }

  @override
  String colorsProviderLine(String provider, int count) {
    return '$provider colour filter · fixed palette of $count colours';
  }

  @override
  String colorsPaletteTitle(String provider) {
    return '$provider palette';
  }

  @override
  String get colorsCustomTitle => 'Custom colour';

  @override
  String get colorsHexLabel => 'HEX colour';

  @override
  String get colorsHexHint => '#EC679C';

  @override
  String get colorsHexSupporting => '3 or 6 hex digits, with or without #';

  @override
  String get colorsHexInvalid =>
      'Not a valid colour. Use 3 or 6 hex digits, such as #EC679C.';

  @override
  String colorsMatchSummary(String requested, String provider, String matched) {
    return 'Requested $requested → $provider filter $matched';
  }

  @override
  String get colorsQualityExact => 'Exact match';

  @override
  String get colorsQualityClose => 'Close match';

  @override
  String get colorsQualityApproximate => 'Approximate match';

  @override
  String get colorsQualityDistant => 'Distant match';

  @override
  String get colorsCopyHex => 'Copy HEX';

  @override
  String colorsCopied(String hex) {
    return 'Copied $hex';
  }

  @override
  String get colorsShowWallpapers => 'Show wallpapers';

  @override
  String get colorsPickPrompt => 'Pick a colour to see matching wallpapers.';

  @override
  String colorsResultsTitle(String hex) {
    return 'Wallpapers for $hex';
  }

  @override
  String get colorsClear => 'Clear colour';

  @override
  String get colorsLoading => 'Loading wallpapers';

  @override
  String get colorsEmptyTitle => 'No wallpapers for this colour';

  @override
  String colorsEmptyBody(String provider) {
    return '$provider has nothing for this colour right now. Try another one.';
  }

  @override
  String get colorsErrorTitle => 'Couldn\'t load wallpapers';

  @override
  String colorsUnsupportedTitle(String provider) {
    return '$provider can\'t search by colour';
  }

  @override
  String get colorsUnsupportedBody =>
      'Colour search is only offered when the provider supports it.';

  @override
  String get colorPickerTitle => 'Choose a colour';

  @override
  String colorPickerNote(String provider) {
    return 'Pick a colour from the $provider palette, or enter a HEX colour and the app uses the closest one.';
  }

  @override
  String get colorPickerUse => 'Use this colour';

  @override
  String colorPickerUseNamed(String color) {
    return 'Use $color';
  }

  @override
  String colorNameWithHex(String name, String hex) {
    return '$name, $hex';
  }

  @override
  String get colorName660000 => 'Maroon';

  @override
  String get colorName990000 => 'Dark red';

  @override
  String get colorNameCC0000 => 'Red';

  @override
  String get colorNameCC3333 => 'Light red';

  @override
  String get colorNameEA4C88 => 'Pink';

  @override
  String get colorName993399 => 'Purple';

  @override
  String get colorName663399 => 'Violet';

  @override
  String get colorName333399 => 'Indigo';

  @override
  String get colorName0066CC => 'Blue';

  @override
  String get colorName0099CC => 'Sky blue';

  @override
  String get colorName66CCCC => 'Turquoise';

  @override
  String get colorName77CC33 => 'Lime green';

  @override
  String get colorName669900 => 'Green';

  @override
  String get colorName336600 => 'Dark green';

  @override
  String get colorName666600 => 'Olive';

  @override
  String get colorName999900 => 'Dark yellow';

  @override
  String get colorNameCCCC33 => 'Yellow green';

  @override
  String get colorNameFFFF00 => 'Yellow';

  @override
  String get colorNameFFCC33 => 'Golden yellow';

  @override
  String get colorNameFF9900 => 'Orange';

  @override
  String get colorNameFF6600 => 'Dark orange';

  @override
  String get colorNameCC6633 => 'Terracotta';

  @override
  String get colorName996633 => 'Light brown';

  @override
  String get colorName663300 => 'Brown';

  @override
  String get colorName000000 => 'Black';

  @override
  String get colorName999999 => 'Grey';

  @override
  String get colorNameCCCCCC => 'Light grey';

  @override
  String get colorNameFFFFFF => 'White';

  @override
  String get colorName424153 => 'Slate';

  @override
  String get navExplore => 'Explore';

  @override
  String get navLibrary => 'Library';

  @override
  String get navColors => 'Colours';

  @override
  String get actionRetry => 'Retry';

  @override
  String get actionCancel => 'Cancel';

  @override
  String get actionSave => 'Save';

  @override
  String get actionDelete => 'Delete';

  @override
  String get actionClose => 'Close';

  @override
  String get actionBack => 'Back';

  @override
  String get actionDone => 'Done';

  @override
  String get actionClear => 'Clear';

  @override
  String get actionApply => 'Apply';

  @override
  String get actionReset => 'Reset';

  @override
  String get actionOpen => 'Open';

  @override
  String get actionCopy => 'Copy';

  @override
  String get actionRename => 'Rename';

  @override
  String get actionCreate => 'Create';

  @override
  String get actionMore => 'More options';

  @override
  String startupErrorTitle(String product) {
    return '$product could not start';
  }

  @override
  String get startupErrorBody =>
      'Local storage could not be opened. Try again; if it keeps failing, clear the app data from Android settings.';

  @override
  String get errorOffline =>
      'You\'re offline. Check your connection and try again.';

  @override
  String get errorTimeout => 'The provider took too long to answer.';

  @override
  String get errorConnection => 'Couldn\'t reach the provider.';

  @override
  String get errorRateLimited =>
      'Too many requests. Wait a moment and try again.';

  @override
  String errorRateLimitedSeconds(int seconds) {
    return 'Too many requests. Try again in $seconds s.';
  }

  @override
  String get errorInvalidApiKey => 'The API key was rejected by the provider.';

  @override
  String get errorAuthenticationRequired => 'This content needs an API key.';

  @override
  String get errorContentRestricted => 'This content is restricted.';

  @override
  String get errorNotFound => 'Not found. It may have been removed.';

  @override
  String get errorUnsupported => 'This provider doesn\'t support that option.';

  @override
  String get errorInvalidResponse => 'The provider sent an unexpected answer.';

  @override
  String get errorInvalidQuery => 'This combination of filters isn\'t valid.';

  @override
  String get errorInvalidInput => 'Check the value and try again.';

  @override
  String get errorAlreadyExists => 'That name is already in use.';

  @override
  String get errorDatabase => 'Local data couldn\'t be read or saved.';

  @override
  String get errorStorage => 'The file couldn\'t be saved.';

  @override
  String get errorInsufficientSpace => 'Not enough free space on the device.';

  @override
  String get errorDownloadInterrupted => 'The download was interrupted.';

  @override
  String get errorIntegrity =>
      'The file failed verification and was discarded.';

  @override
  String get errorUnexpected => 'Something went wrong.';

  @override
  String get detailShareLink => 'Share link';

  @override
  String get detailOpenSource => 'Open source page';

  @override
  String get detailOpenSourceFailed => 'Couldn\'t open the page.';

  @override
  String get detailDownload => 'Download';

  @override
  String get detailDownloadAgain => 'Download again';

  @override
  String get detailDownloadStarted => 'Download started';

  @override
  String get detailDownloadQueued => 'Waiting to download';

  @override
  String detailDownloading(int percent) {
    return 'Downloading $percent%';
  }

  @override
  String get detailDownloadingUnknown => 'Downloading';

  @override
  String get detailDownloadSaving => 'Verifying and saving';

  @override
  String get detailDownloadCancel => 'Cancel download';

  @override
  String get detailDownloadedOpen => 'Downloaded. Open wallpaper';

  @override
  String get detailDownloadCompleted => 'Saved to your gallery';

  @override
  String detailDownloadFailedReason(String reason) {
    return 'Download failed. $reason';
  }

  @override
  String get detailDownloadOpenFailed =>
      'Couldn\'t open the file. It may have been deleted.';

  @override
  String get detailImageLoading => 'Loading preview';

  @override
  String get detailImageError => 'Couldn\'t load the preview.';

  @override
  String get detailFavouriteAdd => 'Add to favourites';

  @override
  String get detailFavouriteRemove => 'Remove from favourites';

  @override
  String get detailFavouriteAdded => 'Added to favourites';

  @override
  String get detailFavouriteRemoved => 'Removed from favourites';

  @override
  String get detailCollectionAdd => 'Add to collection';

  @override
  String get detailCollectionTitle => 'Add to collection';

  @override
  String get detailCollectionNew => 'New collection';

  @override
  String get detailCollectionNameLabel => 'Name';

  @override
  String get detailCollectionNameEmpty => 'Enter a name.';

  @override
  String get detailCollectionNameTaken =>
      'A collection with this name already exists.';

  @override
  String detailCollectionCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count wallpapers',
      one: '1 wallpaper',
      zero: 'Empty',
    );
    return '$_temp0';
  }

  @override
  String detailCollectionAdded(String name) {
    return 'Added to $name';
  }

  @override
  String detailCollectionRemoved(String name) {
    return 'Removed from $name';
  }

  @override
  String get detailCollectionLoadError => 'Couldn\'t load your collections.';

  @override
  String get detailInfo => 'Details';

  @override
  String detailTitleSize(int width, int height) {
    return '$width × $height';
  }

  @override
  String detailUploadedBy(String name) {
    return 'Uploaded by $name';
  }

  @override
  String get detailProvider => 'Provider';

  @override
  String get detailResolution => 'Resolution';

  @override
  String get detailAspectRatio => 'Aspect ratio';

  @override
  String get detailFormat => 'Format';

  @override
  String get detailFileSize => 'File size';

  @override
  String get detailCategory => 'Category';

  @override
  String get detailRating => 'Rating';

  @override
  String get detailViews => 'Views';

  @override
  String get detailFavouritesCount => 'Favourites';

  @override
  String get detailUploadedOn => 'Uploaded';

  @override
  String get detailSource => 'Source';

  @override
  String get detailTags => 'Tags';

  @override
  String get detailPalette => 'Colours';

  @override
  String detailPaletteSwatch(String hex) {
    return 'Colour $hex';
  }

  @override
  String get detailCategoryGeneral => 'General';

  @override
  String get detailCategoryAnime => 'Anime';

  @override
  String get detailCategoryPeople => 'People';

  @override
  String get detailRatingSafe => 'Safe';

  @override
  String get detailRatingSketchy => 'Sketchy';

  @override
  String get detailRatingRestricted => 'Restricted';

  @override
  String get detailMetadataError => 'Couldn\'t load more details.';

  @override
  String get detailFitTitle => 'Fit on this screen';

  @override
  String get detailFitPerfect => 'Perfect fit';

  @override
  String get detailFitExcellent => 'Excellent fit';

  @override
  String get detailFitCompatible => 'Good fit';

  @override
  String get detailFitFlexible => 'Loose fit';

  @override
  String get detailFitAny => 'Poor fit';

  @override
  String get detailFitNoCrop => 'Fills your screen without cropping.';

  @override
  String detailFitCrop(int percent) {
    return 'About $percent% of the image is cropped to fill your screen.';
  }

  @override
  String get detailFitUpscale =>
      'Smaller than your screen: it is scaled up and may look soft.';

  @override
  String get detailSimilar => 'Similar wallpapers';

  @override
  String get detailSimilarEmpty => 'No similar wallpapers found.';

  @override
  String detailSimilarOpen(String resolution) {
    return 'Open similar wallpaper $resolution';
  }

  @override
  String detailTagSearch(String tag) {
    return 'Search tag $tag';
  }

  @override
  String get downloadsEmptyTitle => 'No downloads yet';

  @override
  String get downloadsEmptyBody =>
      'Wallpapers you download appear here, whatever their provider.';

  @override
  String get downloadsEmptyAction => 'Explore wallpapers';

  @override
  String get downloadsLoadErrorTitle => 'Couldn\'t load your downloads';

  @override
  String get downloadsStateQueued => 'Waiting';

  @override
  String get downloadsStateRunning => 'Downloading';

  @override
  String get downloadsStateSaving => 'Saving';

  @override
  String get downloadsStateCompleted => 'Saved';

  @override
  String get downloadsStateFailed => 'Failed';

  @override
  String get downloadsStateCancelled => 'Cancelled';

  @override
  String get downloadsStateMissing => 'File missing';

  @override
  String downloadsProgress(String done, String total) {
    return '$done of $total';
  }

  @override
  String get downloadsCancel => 'Cancel';

  @override
  String get downloadsCancelTooltip => 'Cancel download';

  @override
  String get downloadsRemove => 'Remove from history';

  @override
  String get downloadsRemoved => 'Removed from history';

  @override
  String get downloadsDownloadAgain => 'Download again';

  @override
  String get downloadsOpenFailed =>
      'Couldn\'t open the file. It may have been moved or deleted.';

  @override
  String downloadsMissingHint(String product) {
    return 'The file was deleted or moved outside $product.';
  }

  @override
  String downloadsItemLabel(
    String provider,
    int width,
    int height,
    String state,
  ) {
    return '$provider, $width by $height, $state';
  }

  @override
  String get downloadsProgressLabel => 'Download progress';

  @override
  String wallpaperTileLabel(int width, int height, String provider) {
    return '$width by $height, $provider';
  }

  @override
  String get wallpaperFavoriteAdd => 'Add to favourites';

  @override
  String get wallpaperFavoriteRemove => 'Remove from favourites';

  @override
  String get wallpaperImageRetry => 'Image didn\'t load. Tap to retry.';

  @override
  String get feedLoading => 'Loading wallpapers';

  @override
  String get feedLoadingMore => 'Loading more wallpapers';

  @override
  String get feedEnd => 'You\'ve reached the end';

  @override
  String get feedPartialMatch =>
      'Only part of the loaded results match the local filter';

  @override
  String get feedContinue => 'Continue';

  @override
  String get exploreMenuTooltip => 'Open menu';

  @override
  String get exploreRefresh => 'Refresh';

  @override
  String exploreSearchHint(String provider) {
    return 'Search $provider';
  }

  @override
  String get exploreSearchFilters => 'Search and filters';

  @override
  String get exploreClearSearch => 'Clear search';

  @override
  String get exploreEmptyTitle => 'No wallpapers found';

  @override
  String get exploreEmptyBody => 'Try fewer filters or a different search.';

  @override
  String get exploreEmptyAction => 'Reset filters';

  @override
  String get exploreErrorTitle => 'Couldn\'t load wallpapers';

  @override
  String get exploreOfflineTitle => 'You\'re offline';

  @override
  String get exploreRateLimitedTitle => 'Too many requests';

  @override
  String get exploreChipsLabel => 'Quick filters';

  @override
  String get exploreSortTitle => 'Sort by';

  @override
  String get exploreTimeRangeTitle => 'Time range';

  @override
  String get exploreOrientationTitle => 'Orientation';

  @override
  String get exploreOrientationChip => 'Orientation';

  @override
  String get exploreFitChip => 'Fit my screen';

  @override
  String exploreFilterColor(String hex) {
    return 'Colour $hex';
  }

  @override
  String exploreFilterMinResolution(int width, int height) {
    return 'At least $width×$height';
  }

  @override
  String exploreFilterExactResolution(int width, int height) {
    return '$width×$height';
  }

  @override
  String get orientationAny => 'Any';

  @override
  String get orientationPortrait => 'Portrait';

  @override
  String get orientationLandscape => 'Landscape';

  @override
  String get orientationSquare => 'Square';

  @override
  String get sortDateAdded => 'Latest';

  @override
  String get sortRelevance => 'Relevance';

  @override
  String get sortRandom => 'Random';

  @override
  String get sortViews => 'Most viewed';

  @override
  String get sortFavorites => 'Most favourited';

  @override
  String get sortToplist => 'Top list';

  @override
  String get timeRangeDay => 'Last day';

  @override
  String get timeRangeThreeDays => 'Last 3 days';

  @override
  String get timeRangeWeek => 'Last week';

  @override
  String get timeRangeMonth => 'Last month';

  @override
  String get timeRangeThreeMonths => 'Last 3 months';

  @override
  String get timeRangeSixMonths => 'Last 6 months';

  @override
  String get timeRangeYear => 'Last year';

  @override
  String get categoryGeneral => 'General';

  @override
  String get categoryAnime => 'Anime';

  @override
  String get categoryPeople => 'People';

  @override
  String get libraryTitle => 'Library';

  @override
  String get libraryTabsLabel => 'Library sections';

  @override
  String get libraryTabFavorites => 'Favourites';

  @override
  String get libraryTabCollections => 'Collections';

  @override
  String get libraryTabDownloads => 'Downloads';

  @override
  String get librarySettingsTooltip => 'Settings';

  @override
  String get librarySortNewest => 'Newest first';

  @override
  String get librarySortOldest => 'Oldest first';

  @override
  String get librarySortLabel => 'Sort favourites';

  @override
  String get libraryFavoritesEmptyTitle => 'No favourites yet';

  @override
  String get libraryFavoritesEmptyBody =>
      'Tap the heart on a wallpaper to keep it here.';

  @override
  String get libraryFavoritesEmptyAction => 'Explore wallpapers';

  @override
  String get libraryLoadErrorTitle => 'Couldn\'t load your library';

  @override
  String get libraryFavoriteRemoved => 'Removed from favourites';

  @override
  String get libraryUndo => 'Undo';

  @override
  String get libraryRemoveFavoriteTooltip => 'Remove from favourites';

  @override
  String get libraryLoadingMore => 'Loading more';

  @override
  String get providerScreenNotFound => 'This provider isn\'t available.';

  @override
  String get providerScreenLoadError => 'Couldn\'t load this provider.';

  @override
  String providerScreenWebsite(String provider) {
    return 'Open the $provider website';
  }

  @override
  String get providerScreenKeySection => 'API key';

  @override
  String get providerScreenKeyAdded => 'API key added';

  @override
  String get providerScreenKeyNone => 'No API key added';

  @override
  String providerScreenKeyIntro(String provider) {
    return 'A key lets $provider serve content that needs an account. It is optional.';
  }

  @override
  String get providerScreenKeyField => 'API key';

  @override
  String get providerScreenKeyFieldNew => 'New API key';

  @override
  String get providerScreenPaste => 'Paste';

  @override
  String get providerScreenSave => 'Save key';

  @override
  String get providerScreenValidating => 'Checking the key…';

  @override
  String get providerScreenValid => 'Key accepted and saved.';

  @override
  String get providerScreenRejected =>
      'The provider rejected this key. Check it and try again.';

  @override
  String get providerScreenOffline =>
      'Couldn\'t check the key because you\'re offline. Connect and try again.';

  @override
  String get providerScreenRemove => 'Remove key';

  @override
  String get providerScreenRemoveTitle => 'Remove the API key?';

  @override
  String get providerScreenRemoveBody =>
      'Restricted content will be turned off. You can add a key again at any time.';

  @override
  String get providerScreenRemoved => 'API key removed';

  @override
  String get providerScreenRatingsSection => 'Content';

  @override
  String get providerScreenRatingSafe => 'Safe';

  @override
  String get providerScreenRatingSketchy => 'Sketchy';

  @override
  String get providerScreenRatingRestricted => 'Restricted';

  @override
  String get providerScreenRestrictedNeedsKey =>
      'Add an API key to allow restricted content.';

  @override
  String get providerScreenKeepOne => 'Keep at least one type on.';

  @override
  String providerScreenPrivacyNote(Object provider) {
    return 'Your key is stored encrypted on this device and sent only to the $provider API.';
  }

  @override
  String get searchFieldHint => 'Search wallpapers';

  @override
  String get searchFieldLabel => 'Search text';

  @override
  String searchProviderTitle(String provider) {
    return 'Search $provider';
  }

  @override
  String searchProviderNote(String provider) {
    return 'Results and filters come from $provider only.';
  }

  @override
  String get searchApply => 'Search';

  @override
  String get searchSectionCategories => 'Categories';

  @override
  String get searchSectionContent => 'Content';

  @override
  String get searchSectionSort => 'Sort by';

  @override
  String get searchSectionResolution => 'Resolution';

  @override
  String get searchSectionDisplay => 'Display';

  @override
  String get searchSectionColor => 'Colour';

  @override
  String get searchSectionAdvanced => 'Advanced';

  @override
  String get searchSectionRecent => 'Recent searches';

  @override
  String get searchCategoryGeneral => 'General';

  @override
  String get searchCategoryAnime => 'Anime';

  @override
  String get searchCategoryPeople => 'People';

  @override
  String get searchRatingSafe => 'Safe';

  @override
  String get searchRatingSketchy => 'Sketchy';

  @override
  String get searchRatingRestricted => 'Restricted';

  @override
  String searchRatingNeedsKey(String provider) {
    return 'Restricted content needs a $provider API key.';
  }

  @override
  String searchRatingDisabledInSettings(String provider) {
    return 'Some content types are turned off in the $provider settings.';
  }

  @override
  String get searchOpenProviderSettings => 'Open provider settings';

  @override
  String get searchSortDateAdded => 'Date added';

  @override
  String get searchSortRelevance => 'Relevance';

  @override
  String get searchSortRandom => 'Random';

  @override
  String get searchSortViews => 'Views';

  @override
  String get searchSortFavorites => 'Favorites';

  @override
  String get searchSortToplist => 'Toplist';

  @override
  String get searchTimeRangeLabel => 'Toplist period';

  @override
  String get searchRangeDay => 'Last day';

  @override
  String get searchRangeThreeDays => '3 days';

  @override
  String get searchRangeWeek => 'Week';

  @override
  String get searchRangeMonth => 'Month';

  @override
  String get searchRangeThreeMonths => '3 months';

  @override
  String get searchRangeSixMonths => '6 months';

  @override
  String get searchRangeYear => 'Year';

  @override
  String get searchOrderLabel => 'Order';

  @override
  String get searchOrderDescending => 'Descending';

  @override
  String get searchOrderAscending => 'Ascending';

  @override
  String get searchResolutionModeAtLeast => 'At least';

  @override
  String get searchResolutionModeExact => 'Exactly';

  @override
  String get searchResolutionAny => 'Any';

  @override
  String get searchResolutionCustom => 'Custom';

  @override
  String searchResolutionMyScreen(String size) {
    return 'My screen ($size)';
  }

  @override
  String get searchResolutionWidth => 'Width';

  @override
  String get searchResolutionHeight => 'Height';

  @override
  String get searchResolutionInvalid => 'Use 1 to 20000';

  @override
  String get searchResolutionSet => 'Set';

  @override
  String get searchResolutionAdd => 'Add';

  @override
  String get searchFitTitle => 'Fit my screen';

  @override
  String get searchFitPerfect => 'Perfect (up to 3% cropped)';

  @override
  String get searchFitExcellent => 'Excellent (up to 10% cropped)';

  @override
  String get searchFitCompatible => 'Compatible (up to 25% cropped)';

  @override
  String get searchFitFlexible => 'Flexible (up to 40% cropped)';

  @override
  String get searchFitAny => 'Any fit';

  @override
  String searchFitHelp(String size) {
    return 'Keeps wallpapers that need little cropping on this screen ($size).';
  }

  @override
  String get searchFitUpscaling => 'Allow upscaling';

  @override
  String get searchOrientationTitle => 'Orientation';

  @override
  String get searchOrientationAny => 'Any';

  @override
  String get searchOrientationPortrait => 'Portrait';

  @override
  String get searchOrientationLandscape => 'Landscape';

  @override
  String get searchOrientationSquare => 'Square';

  @override
  String get searchRatioTitle => 'Aspect ratio';

  @override
  String get searchLocalNote =>
      'Applies to loaded results only, not the whole catalogue.';

  @override
  String get searchColorNone => 'Any colour';

  @override
  String get searchColorPick => 'Pick';

  @override
  String get searchColorChange => 'Change';

  @override
  String get searchColorRemove => 'Remove colour';

  @override
  String searchColorChangeCurrent(String color) {
    return '$color, change colour';
  }

  @override
  String get searchRequiredTags => 'Tags to include';

  @override
  String get searchExcludedTags => 'Tags to exclude';

  @override
  String get searchTagAdd => 'Add tag';

  @override
  String get searchUploader => 'Uploader';

  @override
  String get searchFileType => 'File type';

  @override
  String get searchFileTypeAny => 'Any';

  @override
  String get searchFileTypePng => 'PNG';

  @override
  String get searchFileTypeJpeg => 'JPEG';

  @override
  String get searchRecentClear => 'Clear all';

  @override
  String searchRecentDelete(String text) {
    return 'Delete recent search $text';
  }

  @override
  String get settingsTitle => 'Settings';

  @override
  String get settingsSectionAppearance => 'Appearance';

  @override
  String get settingsThemeLabel => 'Theme';

  @override
  String get settingsThemeSystem => 'System default';

  @override
  String get settingsThemeLight => 'Light';

  @override
  String get settingsThemeDark => 'Dark';

  @override
  String get settingsDensityLabel => 'Grid density';

  @override
  String get settingsDensityCompact => 'Compact';

  @override
  String get settingsDensityComfortable => 'Comfortable';

  @override
  String get settingsDensityLarge => 'Large';

  @override
  String get settingsSectionLanguage => 'Language';

  @override
  String get settingsLanguageSystem => 'System default';

  @override
  String get settingsLanguageEnglish => 'English';

  @override
  String get settingsLanguageSpanish => 'Español';

  @override
  String get settingsSectionProviders => 'Providers';

  @override
  String get settingsProviderKeyAdded => 'API key added';

  @override
  String get settingsProviderNoKey => 'No API key';

  @override
  String get settingsProvidersLoadError => 'Couldn\'t load the providers.';

  @override
  String get settingsSectionSearch => 'Search';

  @override
  String get settingsSearchHistory => 'Save search history';

  @override
  String get settingsSearchHistoryHint =>
      'Recent searches stay on this device.';

  @override
  String get settingsClearHistory => 'Clear search history';

  @override
  String get settingsClearHistoryTitle => 'Clear search history?';

  @override
  String get settingsClearHistoryBody =>
      'All recent searches will be removed from this device.';

  @override
  String get settingsHistoryCleared => 'Search history cleared';

  @override
  String get settingsSectionDownloads => 'Downloads';

  @override
  String get settingsDuplicateLabel =>
      'When a wallpaper was already downloaded';

  @override
  String get settingsDuplicateSkip => 'Skip it';

  @override
  String get settingsDuplicateKeepBoth => 'Keep both copies';

  @override
  String get settingsDestinationLabel => 'Saved to';

  @override
  String get settingsSectionStorage => 'Storage';

  @override
  String get settingsCacheLabel => 'Image cache';

  @override
  String settingsCacheValue(String used, String limit) {
    return '$used of $limit';
  }

  @override
  String get settingsCacheLoadError => 'Couldn\'t read the cache size.';

  @override
  String get settingsClearCache => 'Clear image cache';

  @override
  String get settingsClearCacheTitle => 'Clear the image cache?';

  @override
  String get settingsClearCacheBody =>
      'Thumbnails and previews download again when needed. Your library and downloads are not affected.';

  @override
  String get settingsCacheCleared => 'Image cache cleared';

  @override
  String get settingsSectionPrivacy => 'Privacy';

  @override
  String settingsPrivacyNoAccount(String product) {
    return 'No account: $product has no sign-in and no server of its own.';
  }

  @override
  String get settingsPrivacyNoTracking =>
      'No tracking: no analytics and no ads.';

  @override
  String get settingsPrivacyKeyStored =>
      'API keys are stored encrypted on this device and sent only to the provider they belong to.';

  @override
  String get settingsSectionAbout => 'About';

  @override
  String settingsAboutRow(String product) {
    return 'About $product';
  }

  @override
  String get settingsAboutRowHint => 'Version, credits and licences';

  @override
  String get aboutTitle => 'About';

  @override
  String aboutVersion(String version) {
    return 'Version $version';
  }

  @override
  String get aboutVersionUnavailable => 'Version unavailable';

  @override
  String get aboutTagline =>
      'Discover, search, organise and download wallpapers from independent providers.';

  @override
  String get aboutSectionProviders => 'Providers';

  @override
  String aboutProviderCredit(String provider) {
    return 'Wallpapers and metadata from $provider. Every wallpaper belongs to its author.';
  }

  @override
  String aboutProviderVisit(String provider) {
    return 'Visit $provider';
  }

  @override
  String get aboutSectionLegal => 'Licences';

  @override
  String get aboutLicences => 'Open-source licences';

  @override
  String get aboutFontCredit =>
      'Typeface: Plus Jakarta Sans by the Plus Jakarta Sans Project Authors, under the SIL Open Font License 1.1.';

  @override
  String get aboutFontSource => 'Typeface source';

  @override
  String get aboutLinkFailed => 'Couldn\'t open the link.';

  @override
  String get drawerSectionProviders => 'Providers';

  @override
  String get drawerSectionLibrary => 'Library';

  @override
  String get drawerSectionApp => 'App';

  @override
  String get drawerFavourites => 'Favourites';

  @override
  String get drawerCollections => 'Collections';

  @override
  String get drawerDownloads => 'Downloads';

  @override
  String get drawerSettings => 'Settings';

  @override
  String get drawerAbout => 'About and licences';

  @override
  String get providerStatusReady => 'Ready · API key optional';

  @override
  String get providerStatusKeyAdded => 'API key added';

  @override
  String providerSettingsTooltip(String provider) {
    return '$provider settings';
  }

  @override
  String get providerLoadFailed => 'Providers couldn\'t be loaded.';
}
