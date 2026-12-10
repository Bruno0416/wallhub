import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:material_ui/material_ui.dart' show GlobalMaterialLocalizations;
import 'package:intl/intl.dart' as intl;

import 'app_localizations_en.dart';
import 'app_localizations_es.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AppLocalizations
/// returned by `AppLocalizations.of(context)`.
///
/// Applications need to include `AppLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'l10n/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AppLocalizations.localizationsDelegates,
///   supportedLocales: AppLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AppLocalizations.supportedLocales
/// property.
abstract class AppLocalizations {
  AppLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AppLocalizations of(BuildContext context) {
    return Localizations.of<AppLocalizations>(context, AppLocalizations)!;
  }

  static const LocalizationsDelegate<AppLocalizations> delegate =
      _AppLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegates.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        ...GlobalMaterialLocalizations.delegates,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('en'),
    Locale('es'),
  ];

  /// No description provided for @collectionsEmptyTitle.
  ///
  /// In en, this message translates to:
  /// **'No collections yet'**
  String get collectionsEmptyTitle;

  /// No description provided for @collectionsEmptyBody.
  ///
  /// In en, this message translates to:
  /// **'Group wallpapers from any provider into collections of your own.'**
  String get collectionsEmptyBody;

  /// No description provided for @collectionsNew.
  ///
  /// In en, this message translates to:
  /// **'New collection'**
  String get collectionsNew;

  /// No description provided for @collectionsNameLabel.
  ///
  /// In en, this message translates to:
  /// **'Name'**
  String get collectionsNameLabel;

  /// No description provided for @collectionsCreateTitle.
  ///
  /// In en, this message translates to:
  /// **'New collection'**
  String get collectionsCreateTitle;

  /// No description provided for @collectionsRenameTitle.
  ///
  /// In en, this message translates to:
  /// **'Rename collection'**
  String get collectionsRenameTitle;

  /// No description provided for @collectionsNameInvalid.
  ///
  /// In en, this message translates to:
  /// **'Enter a name for the collection.'**
  String get collectionsNameInvalid;

  /// No description provided for @collectionsNameTaken.
  ///
  /// In en, this message translates to:
  /// **'You already have a collection with that name.'**
  String get collectionsNameTaken;

  /// No description provided for @collectionsDeleteTitle.
  ///
  /// In en, this message translates to:
  /// **'Delete this collection?'**
  String get collectionsDeleteTitle;

  /// No description provided for @collectionsDeleteBody.
  ///
  /// In en, this message translates to:
  /// **'\"{name}\" will be deleted. The wallpapers in it are not deleted.'**
  String collectionsDeleteBody(String name);

  /// No description provided for @collectionsDeleted.
  ///
  /// In en, this message translates to:
  /// **'Collection deleted'**
  String get collectionsDeleted;

  /// No description provided for @collectionsItemCount.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =0{Empty} one{1 wallpaper} other{{count} wallpapers}}'**
  String collectionsItemCount(int count);

  /// No description provided for @collectionsOptionsTooltip.
  ///
  /// In en, this message translates to:
  /// **'Options for {name}'**
  String collectionsOptionsTooltip(String name);

  /// No description provided for @collectionsLoadErrorTitle.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load your collections'**
  String get collectionsLoadErrorTitle;

  /// No description provided for @collectionEmptyTitle.
  ///
  /// In en, this message translates to:
  /// **'This collection is empty'**
  String get collectionEmptyTitle;

  /// No description provided for @collectionEmptyBody.
  ///
  /// In en, this message translates to:
  /// **'Add wallpapers from their detail screen.'**
  String get collectionEmptyBody;

  /// No description provided for @collectionRemoveItemTooltip.
  ///
  /// In en, this message translates to:
  /// **'Remove from collection'**
  String get collectionRemoveItemTooltip;

  /// No description provided for @collectionItemRemoved.
  ///
  /// In en, this message translates to:
  /// **'Removed from collection'**
  String get collectionItemRemoved;

  /// No description provided for @collectionNotFoundTitle.
  ///
  /// In en, this message translates to:
  /// **'This collection no longer exists'**
  String get collectionNotFoundTitle;

  /// No description provided for @collectionLoadErrorTitle.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load this collection'**
  String get collectionLoadErrorTitle;

  /// No description provided for @colorsInfoTooltip.
  ///
  /// In en, this message translates to:
  /// **'About colour search'**
  String get colorsInfoTooltip;

  /// No description provided for @colorsInfoTitle.
  ///
  /// In en, this message translates to:
  /// **'How colour search works'**
  String get colorsInfoTitle;

  /// No description provided for @colorsInfoBody.
  ///
  /// In en, this message translates to:
  /// **'{provider} filters by a fixed palette of colours, not by any colour. If you enter a custom colour, the app picks the closest palette colour and tells you how close it is.'**
  String colorsInfoBody(String provider);

  /// No description provided for @colorsProviderLine.
  ///
  /// In en, this message translates to:
  /// **'{provider} colour filter · fixed palette of {count} colours'**
  String colorsProviderLine(String provider, int count);

  /// No description provided for @colorsPaletteTitle.
  ///
  /// In en, this message translates to:
  /// **'{provider} palette'**
  String colorsPaletteTitle(String provider);

  /// No description provided for @colorsCustomTitle.
  ///
  /// In en, this message translates to:
  /// **'Custom colour'**
  String get colorsCustomTitle;

  /// No description provided for @colorsHexLabel.
  ///
  /// In en, this message translates to:
  /// **'HEX colour'**
  String get colorsHexLabel;

  /// No description provided for @colorsHexHint.
  ///
  /// In en, this message translates to:
  /// **'#EC679C'**
  String get colorsHexHint;

  /// No description provided for @colorsHexSupporting.
  ///
  /// In en, this message translates to:
  /// **'3 or 6 hex digits, with or without #'**
  String get colorsHexSupporting;

  /// No description provided for @colorsHexInvalid.
  ///
  /// In en, this message translates to:
  /// **'Not a valid colour. Use 3 or 6 hex digits, such as #EC679C.'**
  String get colorsHexInvalid;

  /// No description provided for @colorsMatchSummary.
  ///
  /// In en, this message translates to:
  /// **'Requested {requested} → {provider} filter {matched}'**
  String colorsMatchSummary(String requested, String provider, String matched);

  /// No description provided for @colorsQualityExact.
  ///
  /// In en, this message translates to:
  /// **'Exact match'**
  String get colorsQualityExact;

  /// No description provided for @colorsQualityClose.
  ///
  /// In en, this message translates to:
  /// **'Close match'**
  String get colorsQualityClose;

  /// No description provided for @colorsQualityApproximate.
  ///
  /// In en, this message translates to:
  /// **'Approximate match'**
  String get colorsQualityApproximate;

  /// No description provided for @colorsQualityDistant.
  ///
  /// In en, this message translates to:
  /// **'Distant match'**
  String get colorsQualityDistant;

  /// No description provided for @colorsCopyHex.
  ///
  /// In en, this message translates to:
  /// **'Copy HEX'**
  String get colorsCopyHex;

  /// No description provided for @colorsCopied.
  ///
  /// In en, this message translates to:
  /// **'Copied {hex}'**
  String colorsCopied(String hex);

  /// No description provided for @colorsShowWallpapers.
  ///
  /// In en, this message translates to:
  /// **'Show wallpapers'**
  String get colorsShowWallpapers;

  /// No description provided for @colorsPickPrompt.
  ///
  /// In en, this message translates to:
  /// **'Pick a colour to see matching wallpapers.'**
  String get colorsPickPrompt;

  /// No description provided for @colorsResultsTitle.
  ///
  /// In en, this message translates to:
  /// **'Wallpapers for {hex}'**
  String colorsResultsTitle(String hex);

  /// No description provided for @colorsClear.
  ///
  /// In en, this message translates to:
  /// **'Clear colour'**
  String get colorsClear;

  /// No description provided for @colorsLoading.
  ///
  /// In en, this message translates to:
  /// **'Loading wallpapers'**
  String get colorsLoading;

  /// No description provided for @colorsEmptyTitle.
  ///
  /// In en, this message translates to:
  /// **'No wallpapers for this colour'**
  String get colorsEmptyTitle;

  /// No description provided for @colorsEmptyBody.
  ///
  /// In en, this message translates to:
  /// **'{provider} has nothing for this colour right now. Try another one.'**
  String colorsEmptyBody(String provider);

  /// No description provided for @colorsErrorTitle.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load wallpapers'**
  String get colorsErrorTitle;

  /// No description provided for @colorsUnsupportedTitle.
  ///
  /// In en, this message translates to:
  /// **'{provider} can\'t search by colour'**
  String colorsUnsupportedTitle(String provider);

  /// No description provided for @colorsUnsupportedBody.
  ///
  /// In en, this message translates to:
  /// **'Colour search is only offered when the provider supports it.'**
  String get colorsUnsupportedBody;

  /// No description provided for @colorPickerTitle.
  ///
  /// In en, this message translates to:
  /// **'Choose a colour'**
  String get colorPickerTitle;

  /// No description provided for @colorPickerNote.
  ///
  /// In en, this message translates to:
  /// **'Pick a colour from the {provider} palette, or enter a HEX colour and the app uses the closest one.'**
  String colorPickerNote(String provider);

  /// No description provided for @colorPickerUse.
  ///
  /// In en, this message translates to:
  /// **'Use this colour'**
  String get colorPickerUse;

  /// No description provided for @colorPickerUseNamed.
  ///
  /// In en, this message translates to:
  /// **'Use {color}'**
  String colorPickerUseNamed(String color);

  /// No description provided for @colorNameWithHex.
  ///
  /// In en, this message translates to:
  /// **'{name}, {hex}'**
  String colorNameWithHex(String name, String hex);

  /// No description provided for @colorName660000.
  ///
  /// In en, this message translates to:
  /// **'Maroon'**
  String get colorName660000;

  /// No description provided for @colorName990000.
  ///
  /// In en, this message translates to:
  /// **'Dark red'**
  String get colorName990000;

  /// No description provided for @colorNameCC0000.
  ///
  /// In en, this message translates to:
  /// **'Red'**
  String get colorNameCC0000;

  /// No description provided for @colorNameCC3333.
  ///
  /// In en, this message translates to:
  /// **'Light red'**
  String get colorNameCC3333;

  /// No description provided for @colorNameEA4C88.
  ///
  /// In en, this message translates to:
  /// **'Pink'**
  String get colorNameEA4C88;

  /// No description provided for @colorName993399.
  ///
  /// In en, this message translates to:
  /// **'Purple'**
  String get colorName993399;

  /// No description provided for @colorName663399.
  ///
  /// In en, this message translates to:
  /// **'Violet'**
  String get colorName663399;

  /// No description provided for @colorName333399.
  ///
  /// In en, this message translates to:
  /// **'Indigo'**
  String get colorName333399;

  /// No description provided for @colorName0066CC.
  ///
  /// In en, this message translates to:
  /// **'Blue'**
  String get colorName0066CC;

  /// No description provided for @colorName0099CC.
  ///
  /// In en, this message translates to:
  /// **'Sky blue'**
  String get colorName0099CC;

  /// No description provided for @colorName66CCCC.
  ///
  /// In en, this message translates to:
  /// **'Turquoise'**
  String get colorName66CCCC;

  /// No description provided for @colorName77CC33.
  ///
  /// In en, this message translates to:
  /// **'Lime green'**
  String get colorName77CC33;

  /// No description provided for @colorName669900.
  ///
  /// In en, this message translates to:
  /// **'Green'**
  String get colorName669900;

  /// No description provided for @colorName336600.
  ///
  /// In en, this message translates to:
  /// **'Dark green'**
  String get colorName336600;

  /// No description provided for @colorName666600.
  ///
  /// In en, this message translates to:
  /// **'Olive'**
  String get colorName666600;

  /// No description provided for @colorName999900.
  ///
  /// In en, this message translates to:
  /// **'Dark yellow'**
  String get colorName999900;

  /// No description provided for @colorNameCCCC33.
  ///
  /// In en, this message translates to:
  /// **'Yellow green'**
  String get colorNameCCCC33;

  /// No description provided for @colorNameFFFF00.
  ///
  /// In en, this message translates to:
  /// **'Yellow'**
  String get colorNameFFFF00;

  /// No description provided for @colorNameFFCC33.
  ///
  /// In en, this message translates to:
  /// **'Golden yellow'**
  String get colorNameFFCC33;

  /// No description provided for @colorNameFF9900.
  ///
  /// In en, this message translates to:
  /// **'Orange'**
  String get colorNameFF9900;

  /// No description provided for @colorNameFF6600.
  ///
  /// In en, this message translates to:
  /// **'Dark orange'**
  String get colorNameFF6600;

  /// No description provided for @colorNameCC6633.
  ///
  /// In en, this message translates to:
  /// **'Terracotta'**
  String get colorNameCC6633;

  /// No description provided for @colorName996633.
  ///
  /// In en, this message translates to:
  /// **'Light brown'**
  String get colorName996633;

  /// No description provided for @colorName663300.
  ///
  /// In en, this message translates to:
  /// **'Brown'**
  String get colorName663300;

  /// No description provided for @colorName000000.
  ///
  /// In en, this message translates to:
  /// **'Black'**
  String get colorName000000;

  /// No description provided for @colorName999999.
  ///
  /// In en, this message translates to:
  /// **'Grey'**
  String get colorName999999;

  /// No description provided for @colorNameCCCCCC.
  ///
  /// In en, this message translates to:
  /// **'Light grey'**
  String get colorNameCCCCCC;

  /// No description provided for @colorNameFFFFFF.
  ///
  /// In en, this message translates to:
  /// **'White'**
  String get colorNameFFFFFF;

  /// No description provided for @colorName424153.
  ///
  /// In en, this message translates to:
  /// **'Slate'**
  String get colorName424153;

  /// No description provided for @navExplore.
  ///
  /// In en, this message translates to:
  /// **'Explore'**
  String get navExplore;

  /// No description provided for @navLibrary.
  ///
  /// In en, this message translates to:
  /// **'Library'**
  String get navLibrary;

  /// No description provided for @navColors.
  ///
  /// In en, this message translates to:
  /// **'Colours'**
  String get navColors;

  /// No description provided for @actionRetry.
  ///
  /// In en, this message translates to:
  /// **'Retry'**
  String get actionRetry;

  /// No description provided for @actionCancel.
  ///
  /// In en, this message translates to:
  /// **'Cancel'**
  String get actionCancel;

  /// No description provided for @actionSave.
  ///
  /// In en, this message translates to:
  /// **'Save'**
  String get actionSave;

  /// No description provided for @actionDelete.
  ///
  /// In en, this message translates to:
  /// **'Delete'**
  String get actionDelete;

  /// No description provided for @actionClose.
  ///
  /// In en, this message translates to:
  /// **'Close'**
  String get actionClose;

  /// No description provided for @actionBack.
  ///
  /// In en, this message translates to:
  /// **'Back'**
  String get actionBack;

  /// No description provided for @actionDone.
  ///
  /// In en, this message translates to:
  /// **'Done'**
  String get actionDone;

  /// No description provided for @actionClear.
  ///
  /// In en, this message translates to:
  /// **'Clear'**
  String get actionClear;

  /// No description provided for @actionApply.
  ///
  /// In en, this message translates to:
  /// **'Apply'**
  String get actionApply;

  /// No description provided for @actionReset.
  ///
  /// In en, this message translates to:
  /// **'Reset'**
  String get actionReset;

  /// No description provided for @actionOpen.
  ///
  /// In en, this message translates to:
  /// **'Open'**
  String get actionOpen;

  /// No description provided for @actionCopy.
  ///
  /// In en, this message translates to:
  /// **'Copy'**
  String get actionCopy;

  /// No description provided for @actionRename.
  ///
  /// In en, this message translates to:
  /// **'Rename'**
  String get actionRename;

  /// No description provided for @actionCreate.
  ///
  /// In en, this message translates to:
  /// **'Create'**
  String get actionCreate;

  /// No description provided for @actionMore.
  ///
  /// In en, this message translates to:
  /// **'More options'**
  String get actionMore;

  /// Shown when the engine cannot start.
  ///
  /// In en, this message translates to:
  /// **'{product} could not start'**
  String startupErrorTitle(String product);

  /// No description provided for @startupErrorBody.
  ///
  /// In en, this message translates to:
  /// **'Local storage could not be opened. Try again; if it keeps failing, clear the app data from Android settings.'**
  String get startupErrorBody;

  /// No description provided for @errorOffline.
  ///
  /// In en, this message translates to:
  /// **'You\'re offline. Check your connection and try again.'**
  String get errorOffline;

  /// No description provided for @errorTimeout.
  ///
  /// In en, this message translates to:
  /// **'The provider took too long to answer.'**
  String get errorTimeout;

  /// No description provided for @errorConnection.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t reach the provider.'**
  String get errorConnection;

  /// No description provided for @errorRateLimited.
  ///
  /// In en, this message translates to:
  /// **'Too many requests. Wait a moment and try again.'**
  String get errorRateLimited;

  /// No description provided for @errorRateLimitedSeconds.
  ///
  /// In en, this message translates to:
  /// **'Too many requests. Try again in {seconds} s.'**
  String errorRateLimitedSeconds(int seconds);

  /// No description provided for @errorInvalidApiKey.
  ///
  /// In en, this message translates to:
  /// **'The API key was rejected by the provider.'**
  String get errorInvalidApiKey;

  /// No description provided for @errorAuthenticationRequired.
  ///
  /// In en, this message translates to:
  /// **'This content needs an API key.'**
  String get errorAuthenticationRequired;

  /// No description provided for @errorContentRestricted.
  ///
  /// In en, this message translates to:
  /// **'This content is restricted.'**
  String get errorContentRestricted;

  /// No description provided for @errorNotFound.
  ///
  /// In en, this message translates to:
  /// **'Not found. It may have been removed.'**
  String get errorNotFound;

  /// No description provided for @errorUnsupported.
  ///
  /// In en, this message translates to:
  /// **'This provider doesn\'t support that option.'**
  String get errorUnsupported;

  /// No description provided for @errorInvalidResponse.
  ///
  /// In en, this message translates to:
  /// **'The provider sent an unexpected answer.'**
  String get errorInvalidResponse;

  /// No description provided for @errorInvalidQuery.
  ///
  /// In en, this message translates to:
  /// **'This combination of filters isn\'t valid.'**
  String get errorInvalidQuery;

  /// No description provided for @errorInvalidInput.
  ///
  /// In en, this message translates to:
  /// **'Check the value and try again.'**
  String get errorInvalidInput;

  /// No description provided for @errorAlreadyExists.
  ///
  /// In en, this message translates to:
  /// **'That name is already in use.'**
  String get errorAlreadyExists;

  /// No description provided for @errorDatabase.
  ///
  /// In en, this message translates to:
  /// **'Local data couldn\'t be read or saved.'**
  String get errorDatabase;

  /// No description provided for @errorStorage.
  ///
  /// In en, this message translates to:
  /// **'The file couldn\'t be saved.'**
  String get errorStorage;

  /// No description provided for @errorInsufficientSpace.
  ///
  /// In en, this message translates to:
  /// **'Not enough free space on the device.'**
  String get errorInsufficientSpace;

  /// No description provided for @errorDownloadInterrupted.
  ///
  /// In en, this message translates to:
  /// **'The download was interrupted.'**
  String get errorDownloadInterrupted;

  /// No description provided for @errorIntegrity.
  ///
  /// In en, this message translates to:
  /// **'The file failed verification and was discarded.'**
  String get errorIntegrity;

  /// No description provided for @errorUnexpected.
  ///
  /// In en, this message translates to:
  /// **'Something went wrong.'**
  String get errorUnexpected;

  /// No description provided for @detailShareLink.
  ///
  /// In en, this message translates to:
  /// **'Share link'**
  String get detailShareLink;

  /// No description provided for @detailOpenSource.
  ///
  /// In en, this message translates to:
  /// **'Open source page'**
  String get detailOpenSource;

  /// No description provided for @detailOpenSourceFailed.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t open the page.'**
  String get detailOpenSourceFailed;

  /// No description provided for @detailDownload.
  ///
  /// In en, this message translates to:
  /// **'Download'**
  String get detailDownload;

  /// No description provided for @detailDownloadAgain.
  ///
  /// In en, this message translates to:
  /// **'Download again'**
  String get detailDownloadAgain;

  /// No description provided for @detailDownloadStarted.
  ///
  /// In en, this message translates to:
  /// **'Download started'**
  String get detailDownloadStarted;

  /// No description provided for @detailDownloadQueued.
  ///
  /// In en, this message translates to:
  /// **'Waiting to download'**
  String get detailDownloadQueued;

  /// No description provided for @detailDownloading.
  ///
  /// In en, this message translates to:
  /// **'Downloading {percent}%'**
  String detailDownloading(int percent);

  /// No description provided for @detailDownloadingUnknown.
  ///
  /// In en, this message translates to:
  /// **'Downloading'**
  String get detailDownloadingUnknown;

  /// No description provided for @detailDownloadSaving.
  ///
  /// In en, this message translates to:
  /// **'Verifying and saving'**
  String get detailDownloadSaving;

  /// No description provided for @detailDownloadCancel.
  ///
  /// In en, this message translates to:
  /// **'Cancel download'**
  String get detailDownloadCancel;

  /// No description provided for @detailDownloadedOpen.
  ///
  /// In en, this message translates to:
  /// **'Downloaded. Open wallpaper'**
  String get detailDownloadedOpen;

  /// No description provided for @detailDownloadCompleted.
  ///
  /// In en, this message translates to:
  /// **'Saved to your gallery'**
  String get detailDownloadCompleted;

  /// No description provided for @detailDownloadFailedReason.
  ///
  /// In en, this message translates to:
  /// **'Download failed. {reason}'**
  String detailDownloadFailedReason(String reason);

  /// No description provided for @detailDownloadOpenFailed.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t open the file. It may have been deleted.'**
  String get detailDownloadOpenFailed;

  /// No description provided for @detailImageLoading.
  ///
  /// In en, this message translates to:
  /// **'Loading preview'**
  String get detailImageLoading;

  /// No description provided for @detailImageError.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load the preview.'**
  String get detailImageError;

  /// No description provided for @detailFavouriteAdd.
  ///
  /// In en, this message translates to:
  /// **'Add to favourites'**
  String get detailFavouriteAdd;

  /// No description provided for @detailFavouriteRemove.
  ///
  /// In en, this message translates to:
  /// **'Remove from favourites'**
  String get detailFavouriteRemove;

  /// No description provided for @detailFavouriteAdded.
  ///
  /// In en, this message translates to:
  /// **'Added to favourites'**
  String get detailFavouriteAdded;

  /// No description provided for @detailFavouriteRemoved.
  ///
  /// In en, this message translates to:
  /// **'Removed from favourites'**
  String get detailFavouriteRemoved;

  /// No description provided for @detailCollectionAdd.
  ///
  /// In en, this message translates to:
  /// **'Add to collection'**
  String get detailCollectionAdd;

  /// No description provided for @detailCollectionTitle.
  ///
  /// In en, this message translates to:
  /// **'Add to collection'**
  String get detailCollectionTitle;

  /// No description provided for @detailCollectionNew.
  ///
  /// In en, this message translates to:
  /// **'New collection'**
  String get detailCollectionNew;

  /// No description provided for @detailCollectionNameLabel.
  ///
  /// In en, this message translates to:
  /// **'Name'**
  String get detailCollectionNameLabel;

  /// No description provided for @detailCollectionNameEmpty.
  ///
  /// In en, this message translates to:
  /// **'Enter a name.'**
  String get detailCollectionNameEmpty;

  /// No description provided for @detailCollectionNameTaken.
  ///
  /// In en, this message translates to:
  /// **'A collection with this name already exists.'**
  String get detailCollectionNameTaken;

  /// No description provided for @detailCollectionCount.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =0{Empty} =1{1 wallpaper} other{{count} wallpapers}}'**
  String detailCollectionCount(int count);

  /// No description provided for @detailCollectionAdded.
  ///
  /// In en, this message translates to:
  /// **'Added to {name}'**
  String detailCollectionAdded(String name);

  /// No description provided for @detailCollectionRemoved.
  ///
  /// In en, this message translates to:
  /// **'Removed from {name}'**
  String detailCollectionRemoved(String name);

  /// No description provided for @detailCollectionLoadError.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load your collections.'**
  String get detailCollectionLoadError;

  /// No description provided for @detailInfo.
  ///
  /// In en, this message translates to:
  /// **'Details'**
  String get detailInfo;

  /// No description provided for @detailTitleSize.
  ///
  /// In en, this message translates to:
  /// **'{width} × {height}'**
  String detailTitleSize(int width, int height);

  /// No description provided for @detailUploadedBy.
  ///
  /// In en, this message translates to:
  /// **'Uploaded by {name}'**
  String detailUploadedBy(String name);

  /// No description provided for @detailProvider.
  ///
  /// In en, this message translates to:
  /// **'Provider'**
  String get detailProvider;

  /// No description provided for @detailResolution.
  ///
  /// In en, this message translates to:
  /// **'Resolution'**
  String get detailResolution;

  /// No description provided for @detailAspectRatio.
  ///
  /// In en, this message translates to:
  /// **'Aspect ratio'**
  String get detailAspectRatio;

  /// No description provided for @detailFormat.
  ///
  /// In en, this message translates to:
  /// **'Format'**
  String get detailFormat;

  /// No description provided for @detailFileSize.
  ///
  /// In en, this message translates to:
  /// **'File size'**
  String get detailFileSize;

  /// No description provided for @detailCategory.
  ///
  /// In en, this message translates to:
  /// **'Category'**
  String get detailCategory;

  /// No description provided for @detailRating.
  ///
  /// In en, this message translates to:
  /// **'Rating'**
  String get detailRating;

  /// No description provided for @detailViews.
  ///
  /// In en, this message translates to:
  /// **'Views'**
  String get detailViews;

  /// No description provided for @detailFavouritesCount.
  ///
  /// In en, this message translates to:
  /// **'Favourites'**
  String get detailFavouritesCount;

  /// No description provided for @detailUploadedOn.
  ///
  /// In en, this message translates to:
  /// **'Uploaded'**
  String get detailUploadedOn;

  /// No description provided for @detailSource.
  ///
  /// In en, this message translates to:
  /// **'Source'**
  String get detailSource;

  /// No description provided for @detailTags.
  ///
  /// In en, this message translates to:
  /// **'Tags'**
  String get detailTags;

  /// No description provided for @detailPalette.
  ///
  /// In en, this message translates to:
  /// **'Colours'**
  String get detailPalette;

  /// No description provided for @detailPaletteSwatch.
  ///
  /// In en, this message translates to:
  /// **'Colour {hex}'**
  String detailPaletteSwatch(String hex);

  /// No description provided for @detailCategoryGeneral.
  ///
  /// In en, this message translates to:
  /// **'General'**
  String get detailCategoryGeneral;

  /// No description provided for @detailCategoryAnime.
  ///
  /// In en, this message translates to:
  /// **'Anime'**
  String get detailCategoryAnime;

  /// No description provided for @detailCategoryPeople.
  ///
  /// In en, this message translates to:
  /// **'People'**
  String get detailCategoryPeople;

  /// No description provided for @detailRatingSafe.
  ///
  /// In en, this message translates to:
  /// **'Safe'**
  String get detailRatingSafe;

  /// No description provided for @detailRatingSketchy.
  ///
  /// In en, this message translates to:
  /// **'Sketchy'**
  String get detailRatingSketchy;

  /// No description provided for @detailRatingRestricted.
  ///
  /// In en, this message translates to:
  /// **'Restricted'**
  String get detailRatingRestricted;

  /// No description provided for @detailMetadataError.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load more details.'**
  String get detailMetadataError;

  /// No description provided for @detailFitTitle.
  ///
  /// In en, this message translates to:
  /// **'Fit on this screen'**
  String get detailFitTitle;

  /// No description provided for @detailFitPerfect.
  ///
  /// In en, this message translates to:
  /// **'Perfect fit'**
  String get detailFitPerfect;

  /// No description provided for @detailFitExcellent.
  ///
  /// In en, this message translates to:
  /// **'Excellent fit'**
  String get detailFitExcellent;

  /// No description provided for @detailFitCompatible.
  ///
  /// In en, this message translates to:
  /// **'Good fit'**
  String get detailFitCompatible;

  /// No description provided for @detailFitFlexible.
  ///
  /// In en, this message translates to:
  /// **'Loose fit'**
  String get detailFitFlexible;

  /// No description provided for @detailFitAny.
  ///
  /// In en, this message translates to:
  /// **'Poor fit'**
  String get detailFitAny;

  /// No description provided for @detailFitNoCrop.
  ///
  /// In en, this message translates to:
  /// **'Fills your screen without cropping.'**
  String get detailFitNoCrop;

  /// No description provided for @detailFitCrop.
  ///
  /// In en, this message translates to:
  /// **'About {percent}% of the image is cropped to fill your screen.'**
  String detailFitCrop(int percent);

  /// No description provided for @detailFitUpscale.
  ///
  /// In en, this message translates to:
  /// **'Smaller than your screen: it is scaled up and may look soft.'**
  String get detailFitUpscale;

  /// No description provided for @detailSimilar.
  ///
  /// In en, this message translates to:
  /// **'Similar wallpapers'**
  String get detailSimilar;

  /// No description provided for @detailSimilarEmpty.
  ///
  /// In en, this message translates to:
  /// **'No similar wallpapers found.'**
  String get detailSimilarEmpty;

  /// No description provided for @detailSimilarOpen.
  ///
  /// In en, this message translates to:
  /// **'Open similar wallpaper {resolution}'**
  String detailSimilarOpen(String resolution);

  /// No description provided for @detailTagSearch.
  ///
  /// In en, this message translates to:
  /// **'Search tag {tag}'**
  String detailTagSearch(String tag);

  /// No description provided for @downloadsEmptyTitle.
  ///
  /// In en, this message translates to:
  /// **'No downloads yet'**
  String get downloadsEmptyTitle;

  /// No description provided for @downloadsEmptyBody.
  ///
  /// In en, this message translates to:
  /// **'Wallpapers you download appear here, whatever their provider.'**
  String get downloadsEmptyBody;

  /// No description provided for @downloadsEmptyAction.
  ///
  /// In en, this message translates to:
  /// **'Explore wallpapers'**
  String get downloadsEmptyAction;

  /// No description provided for @downloadsLoadErrorTitle.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load your downloads'**
  String get downloadsLoadErrorTitle;

  /// No description provided for @downloadsStateQueued.
  ///
  /// In en, this message translates to:
  /// **'Waiting'**
  String get downloadsStateQueued;

  /// No description provided for @downloadsStateRunning.
  ///
  /// In en, this message translates to:
  /// **'Downloading'**
  String get downloadsStateRunning;

  /// No description provided for @downloadsStateSaving.
  ///
  /// In en, this message translates to:
  /// **'Saving'**
  String get downloadsStateSaving;

  /// No description provided for @downloadsStateCompleted.
  ///
  /// In en, this message translates to:
  /// **'Saved'**
  String get downloadsStateCompleted;

  /// No description provided for @downloadsStateFailed.
  ///
  /// In en, this message translates to:
  /// **'Failed'**
  String get downloadsStateFailed;

  /// No description provided for @downloadsStateCancelled.
  ///
  /// In en, this message translates to:
  /// **'Cancelled'**
  String get downloadsStateCancelled;

  /// No description provided for @downloadsStateMissing.
  ///
  /// In en, this message translates to:
  /// **'File missing'**
  String get downloadsStateMissing;

  /// No description provided for @downloadsProgress.
  ///
  /// In en, this message translates to:
  /// **'{done} of {total}'**
  String downloadsProgress(String done, String total);

  /// No description provided for @downloadsCancel.
  ///
  /// In en, this message translates to:
  /// **'Cancel'**
  String get downloadsCancel;

  /// No description provided for @downloadsCancelTooltip.
  ///
  /// In en, this message translates to:
  /// **'Cancel download'**
  String get downloadsCancelTooltip;

  /// No description provided for @downloadsRemove.
  ///
  /// In en, this message translates to:
  /// **'Remove from history'**
  String get downloadsRemove;

  /// No description provided for @downloadsRemoved.
  ///
  /// In en, this message translates to:
  /// **'Removed from history'**
  String get downloadsRemoved;

  /// No description provided for @downloadsDownloadAgain.
  ///
  /// In en, this message translates to:
  /// **'Download again'**
  String get downloadsDownloadAgain;

  /// No description provided for @downloadsOpenFailed.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t open the file. It may have been moved or deleted.'**
  String get downloadsOpenFailed;

  /// No description provided for @downloadsMissingHint.
  ///
  /// In en, this message translates to:
  /// **'The file was deleted or moved outside {product}.'**
  String downloadsMissingHint(String product);

  /// No description provided for @downloadsItemLabel.
  ///
  /// In en, this message translates to:
  /// **'{provider}, {width} by {height}, {state}'**
  String downloadsItemLabel(
    String provider,
    int width,
    int height,
    String state,
  );

  /// No description provided for @downloadsProgressLabel.
  ///
  /// In en, this message translates to:
  /// **'Download progress'**
  String get downloadsProgressLabel;

  /// No description provided for @wallpaperTileLabel.
  ///
  /// In en, this message translates to:
  /// **'{width} by {height}, {provider}'**
  String wallpaperTileLabel(int width, int height, String provider);

  /// No description provided for @wallpaperFavoriteAdd.
  ///
  /// In en, this message translates to:
  /// **'Add to favourites'**
  String get wallpaperFavoriteAdd;

  /// No description provided for @wallpaperFavoriteRemove.
  ///
  /// In en, this message translates to:
  /// **'Remove from favourites'**
  String get wallpaperFavoriteRemove;

  /// No description provided for @wallpaperImageRetry.
  ///
  /// In en, this message translates to:
  /// **'Image didn\'t load. Tap to retry.'**
  String get wallpaperImageRetry;

  /// No description provided for @feedLoading.
  ///
  /// In en, this message translates to:
  /// **'Loading wallpapers'**
  String get feedLoading;

  /// No description provided for @feedLoadingMore.
  ///
  /// In en, this message translates to:
  /// **'Loading more wallpapers'**
  String get feedLoadingMore;

  /// No description provided for @feedEnd.
  ///
  /// In en, this message translates to:
  /// **'You\'ve reached the end'**
  String get feedEnd;

  /// No description provided for @feedPartialMatch.
  ///
  /// In en, this message translates to:
  /// **'Only part of the loaded results match the local filter'**
  String get feedPartialMatch;

  /// No description provided for @feedContinue.
  ///
  /// In en, this message translates to:
  /// **'Continue'**
  String get feedContinue;

  /// No description provided for @exploreMenuTooltip.
  ///
  /// In en, this message translates to:
  /// **'Open menu'**
  String get exploreMenuTooltip;

  /// No description provided for @exploreRefresh.
  ///
  /// In en, this message translates to:
  /// **'Refresh'**
  String get exploreRefresh;

  /// No description provided for @exploreSearchHint.
  ///
  /// In en, this message translates to:
  /// **'Search {provider}'**
  String exploreSearchHint(String provider);

  /// No description provided for @exploreSearchFilters.
  ///
  /// In en, this message translates to:
  /// **'Search and filters'**
  String get exploreSearchFilters;

  /// No description provided for @exploreClearSearch.
  ///
  /// In en, this message translates to:
  /// **'Clear search'**
  String get exploreClearSearch;

  /// No description provided for @exploreEmptyTitle.
  ///
  /// In en, this message translates to:
  /// **'No wallpapers found'**
  String get exploreEmptyTitle;

  /// No description provided for @exploreEmptyBody.
  ///
  /// In en, this message translates to:
  /// **'Try fewer filters or a different search.'**
  String get exploreEmptyBody;

  /// No description provided for @exploreEmptyAction.
  ///
  /// In en, this message translates to:
  /// **'Reset filters'**
  String get exploreEmptyAction;

  /// No description provided for @exploreErrorTitle.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load wallpapers'**
  String get exploreErrorTitle;

  /// No description provided for @exploreOfflineTitle.
  ///
  /// In en, this message translates to:
  /// **'You\'re offline'**
  String get exploreOfflineTitle;

  /// No description provided for @exploreRateLimitedTitle.
  ///
  /// In en, this message translates to:
  /// **'Too many requests'**
  String get exploreRateLimitedTitle;

  /// No description provided for @exploreChipsLabel.
  ///
  /// In en, this message translates to:
  /// **'Quick filters'**
  String get exploreChipsLabel;

  /// No description provided for @exploreSortTitle.
  ///
  /// In en, this message translates to:
  /// **'Sort by'**
  String get exploreSortTitle;

  /// No description provided for @exploreTimeRangeTitle.
  ///
  /// In en, this message translates to:
  /// **'Time range'**
  String get exploreTimeRangeTitle;

  /// No description provided for @exploreOrientationTitle.
  ///
  /// In en, this message translates to:
  /// **'Orientation'**
  String get exploreOrientationTitle;

  /// No description provided for @exploreOrientationChip.
  ///
  /// In en, this message translates to:
  /// **'Orientation'**
  String get exploreOrientationChip;

  /// No description provided for @exploreFitChip.
  ///
  /// In en, this message translates to:
  /// **'Fit my screen'**
  String get exploreFitChip;

  /// No description provided for @exploreFilterColor.
  ///
  /// In en, this message translates to:
  /// **'Colour {hex}'**
  String exploreFilterColor(String hex);

  /// No description provided for @exploreFilterMinResolution.
  ///
  /// In en, this message translates to:
  /// **'At least {width}×{height}'**
  String exploreFilterMinResolution(int width, int height);

  /// No description provided for @exploreFilterExactResolution.
  ///
  /// In en, this message translates to:
  /// **'{width}×{height}'**
  String exploreFilterExactResolution(int width, int height);

  /// No description provided for @orientationAny.
  ///
  /// In en, this message translates to:
  /// **'Any'**
  String get orientationAny;

  /// No description provided for @orientationPortrait.
  ///
  /// In en, this message translates to:
  /// **'Portrait'**
  String get orientationPortrait;

  /// No description provided for @orientationLandscape.
  ///
  /// In en, this message translates to:
  /// **'Landscape'**
  String get orientationLandscape;

  /// No description provided for @orientationSquare.
  ///
  /// In en, this message translates to:
  /// **'Square'**
  String get orientationSquare;

  /// No description provided for @sortDateAdded.
  ///
  /// In en, this message translates to:
  /// **'Latest'**
  String get sortDateAdded;

  /// No description provided for @sortRelevance.
  ///
  /// In en, this message translates to:
  /// **'Relevance'**
  String get sortRelevance;

  /// No description provided for @sortRandom.
  ///
  /// In en, this message translates to:
  /// **'Random'**
  String get sortRandom;

  /// No description provided for @sortViews.
  ///
  /// In en, this message translates to:
  /// **'Most viewed'**
  String get sortViews;

  /// No description provided for @sortFavorites.
  ///
  /// In en, this message translates to:
  /// **'Most favourited'**
  String get sortFavorites;

  /// No description provided for @sortToplist.
  ///
  /// In en, this message translates to:
  /// **'Top list'**
  String get sortToplist;

  /// No description provided for @timeRangeDay.
  ///
  /// In en, this message translates to:
  /// **'Last day'**
  String get timeRangeDay;

  /// No description provided for @timeRangeThreeDays.
  ///
  /// In en, this message translates to:
  /// **'Last 3 days'**
  String get timeRangeThreeDays;

  /// No description provided for @timeRangeWeek.
  ///
  /// In en, this message translates to:
  /// **'Last week'**
  String get timeRangeWeek;

  /// No description provided for @timeRangeMonth.
  ///
  /// In en, this message translates to:
  /// **'Last month'**
  String get timeRangeMonth;

  /// No description provided for @timeRangeThreeMonths.
  ///
  /// In en, this message translates to:
  /// **'Last 3 months'**
  String get timeRangeThreeMonths;

  /// No description provided for @timeRangeSixMonths.
  ///
  /// In en, this message translates to:
  /// **'Last 6 months'**
  String get timeRangeSixMonths;

  /// No description provided for @timeRangeYear.
  ///
  /// In en, this message translates to:
  /// **'Last year'**
  String get timeRangeYear;

  /// No description provided for @categoryGeneral.
  ///
  /// In en, this message translates to:
  /// **'General'**
  String get categoryGeneral;

  /// No description provided for @categoryAnime.
  ///
  /// In en, this message translates to:
  /// **'Anime'**
  String get categoryAnime;

  /// No description provided for @categoryPeople.
  ///
  /// In en, this message translates to:
  /// **'People'**
  String get categoryPeople;

  /// No description provided for @libraryTitle.
  ///
  /// In en, this message translates to:
  /// **'Library'**
  String get libraryTitle;

  /// No description provided for @libraryTabsLabel.
  ///
  /// In en, this message translates to:
  /// **'Library sections'**
  String get libraryTabsLabel;

  /// No description provided for @libraryTabFavorites.
  ///
  /// In en, this message translates to:
  /// **'Favourites'**
  String get libraryTabFavorites;

  /// No description provided for @libraryTabCollections.
  ///
  /// In en, this message translates to:
  /// **'Collections'**
  String get libraryTabCollections;

  /// No description provided for @libraryTabDownloads.
  ///
  /// In en, this message translates to:
  /// **'Downloads'**
  String get libraryTabDownloads;

  /// No description provided for @librarySettingsTooltip.
  ///
  /// In en, this message translates to:
  /// **'Settings'**
  String get librarySettingsTooltip;

  /// No description provided for @librarySortNewest.
  ///
  /// In en, this message translates to:
  /// **'Newest first'**
  String get librarySortNewest;

  /// No description provided for @librarySortOldest.
  ///
  /// In en, this message translates to:
  /// **'Oldest first'**
  String get librarySortOldest;

  /// No description provided for @librarySortLabel.
  ///
  /// In en, this message translates to:
  /// **'Sort favourites'**
  String get librarySortLabel;

  /// No description provided for @libraryFavoritesEmptyTitle.
  ///
  /// In en, this message translates to:
  /// **'No favourites yet'**
  String get libraryFavoritesEmptyTitle;

  /// No description provided for @libraryFavoritesEmptyBody.
  ///
  /// In en, this message translates to:
  /// **'Tap the heart on a wallpaper to keep it here.'**
  String get libraryFavoritesEmptyBody;

  /// No description provided for @libraryFavoritesEmptyAction.
  ///
  /// In en, this message translates to:
  /// **'Explore wallpapers'**
  String get libraryFavoritesEmptyAction;

  /// No description provided for @libraryLoadErrorTitle.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load your library'**
  String get libraryLoadErrorTitle;

  /// No description provided for @libraryFavoriteRemoved.
  ///
  /// In en, this message translates to:
  /// **'Removed from favourites'**
  String get libraryFavoriteRemoved;

  /// No description provided for @libraryUndo.
  ///
  /// In en, this message translates to:
  /// **'Undo'**
  String get libraryUndo;

  /// No description provided for @libraryRemoveFavoriteTooltip.
  ///
  /// In en, this message translates to:
  /// **'Remove from favourites'**
  String get libraryRemoveFavoriteTooltip;

  /// No description provided for @libraryLoadingMore.
  ///
  /// In en, this message translates to:
  /// **'Loading more'**
  String get libraryLoadingMore;

  /// No description provided for @providerScreenNotFound.
  ///
  /// In en, this message translates to:
  /// **'This provider isn\'t available.'**
  String get providerScreenNotFound;

  /// No description provided for @providerScreenLoadError.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load this provider.'**
  String get providerScreenLoadError;

  /// No description provided for @providerScreenWebsite.
  ///
  /// In en, this message translates to:
  /// **'Open the {provider} website'**
  String providerScreenWebsite(String provider);

  /// No description provided for @providerScreenKeySection.
  ///
  /// In en, this message translates to:
  /// **'API key'**
  String get providerScreenKeySection;

  /// No description provided for @providerScreenKeyAdded.
  ///
  /// In en, this message translates to:
  /// **'API key added'**
  String get providerScreenKeyAdded;

  /// No description provided for @providerScreenKeyNone.
  ///
  /// In en, this message translates to:
  /// **'No API key added'**
  String get providerScreenKeyNone;

  /// No description provided for @providerScreenKeyIntro.
  ///
  /// In en, this message translates to:
  /// **'A key lets {provider} serve content that needs an account. It is optional.'**
  String providerScreenKeyIntro(String provider);

  /// No description provided for @providerScreenKeyField.
  ///
  /// In en, this message translates to:
  /// **'API key'**
  String get providerScreenKeyField;

  /// No description provided for @providerScreenKeyFieldNew.
  ///
  /// In en, this message translates to:
  /// **'New API key'**
  String get providerScreenKeyFieldNew;

  /// No description provided for @providerScreenPaste.
  ///
  /// In en, this message translates to:
  /// **'Paste'**
  String get providerScreenPaste;

  /// No description provided for @providerScreenSave.
  ///
  /// In en, this message translates to:
  /// **'Save key'**
  String get providerScreenSave;

  /// No description provided for @providerScreenValidating.
  ///
  /// In en, this message translates to:
  /// **'Checking the key…'**
  String get providerScreenValidating;

  /// No description provided for @providerScreenValid.
  ///
  /// In en, this message translates to:
  /// **'Key accepted and saved.'**
  String get providerScreenValid;

  /// No description provided for @providerScreenRejected.
  ///
  /// In en, this message translates to:
  /// **'The provider rejected this key. Check it and try again.'**
  String get providerScreenRejected;

  /// No description provided for @providerScreenOffline.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t check the key because you\'re offline. Connect and try again.'**
  String get providerScreenOffline;

  /// No description provided for @providerScreenRemove.
  ///
  /// In en, this message translates to:
  /// **'Remove key'**
  String get providerScreenRemove;

  /// No description provided for @providerScreenRemoveTitle.
  ///
  /// In en, this message translates to:
  /// **'Remove the API key?'**
  String get providerScreenRemoveTitle;

  /// No description provided for @providerScreenRemoveBody.
  ///
  /// In en, this message translates to:
  /// **'Restricted content will be turned off. You can add a key again at any time.'**
  String get providerScreenRemoveBody;

  /// No description provided for @providerScreenRemoved.
  ///
  /// In en, this message translates to:
  /// **'API key removed'**
  String get providerScreenRemoved;

  /// No description provided for @providerScreenRatingsSection.
  ///
  /// In en, this message translates to:
  /// **'Content'**
  String get providerScreenRatingsSection;

  /// No description provided for @providerScreenRatingSafe.
  ///
  /// In en, this message translates to:
  /// **'Safe'**
  String get providerScreenRatingSafe;

  /// No description provided for @providerScreenRatingSketchy.
  ///
  /// In en, this message translates to:
  /// **'Sketchy'**
  String get providerScreenRatingSketchy;

  /// No description provided for @providerScreenRatingRestricted.
  ///
  /// In en, this message translates to:
  /// **'Restricted'**
  String get providerScreenRatingRestricted;

  /// No description provided for @providerScreenRestrictedNeedsKey.
  ///
  /// In en, this message translates to:
  /// **'Add an API key to allow restricted content.'**
  String get providerScreenRestrictedNeedsKey;

  /// No description provided for @providerScreenKeepOne.
  ///
  /// In en, this message translates to:
  /// **'Keep at least one type on.'**
  String get providerScreenKeepOne;

  /// No description provided for @providerScreenPrivacyNote.
  ///
  /// In en, this message translates to:
  /// **'Your key is stored encrypted on this device and sent only to the {provider} API.'**
  String providerScreenPrivacyNote(Object provider);

  /// No description provided for @searchFieldHint.
  ///
  /// In en, this message translates to:
  /// **'Search wallpapers'**
  String get searchFieldHint;

  /// No description provided for @searchFieldLabel.
  ///
  /// In en, this message translates to:
  /// **'Search text'**
  String get searchFieldLabel;

  /// No description provided for @searchProviderTitle.
  ///
  /// In en, this message translates to:
  /// **'Search {provider}'**
  String searchProviderTitle(String provider);

  /// No description provided for @searchProviderNote.
  ///
  /// In en, this message translates to:
  /// **'Results and filters come from {provider} only.'**
  String searchProviderNote(String provider);

  /// No description provided for @searchApply.
  ///
  /// In en, this message translates to:
  /// **'Search'**
  String get searchApply;

  /// No description provided for @searchSectionCategories.
  ///
  /// In en, this message translates to:
  /// **'Categories'**
  String get searchSectionCategories;

  /// No description provided for @searchSectionContent.
  ///
  /// In en, this message translates to:
  /// **'Content'**
  String get searchSectionContent;

  /// No description provided for @searchSectionSort.
  ///
  /// In en, this message translates to:
  /// **'Sort by'**
  String get searchSectionSort;

  /// No description provided for @searchSectionResolution.
  ///
  /// In en, this message translates to:
  /// **'Resolution'**
  String get searchSectionResolution;

  /// No description provided for @searchSectionDisplay.
  ///
  /// In en, this message translates to:
  /// **'Display'**
  String get searchSectionDisplay;

  /// No description provided for @searchSectionColor.
  ///
  /// In en, this message translates to:
  /// **'Colour'**
  String get searchSectionColor;

  /// No description provided for @searchSectionAdvanced.
  ///
  /// In en, this message translates to:
  /// **'Advanced'**
  String get searchSectionAdvanced;

  /// No description provided for @searchSectionRecent.
  ///
  /// In en, this message translates to:
  /// **'Recent searches'**
  String get searchSectionRecent;

  /// No description provided for @searchCategoryGeneral.
  ///
  /// In en, this message translates to:
  /// **'General'**
  String get searchCategoryGeneral;

  /// No description provided for @searchCategoryAnime.
  ///
  /// In en, this message translates to:
  /// **'Anime'**
  String get searchCategoryAnime;

  /// No description provided for @searchCategoryPeople.
  ///
  /// In en, this message translates to:
  /// **'People'**
  String get searchCategoryPeople;

  /// No description provided for @searchRatingSafe.
  ///
  /// In en, this message translates to:
  /// **'Safe'**
  String get searchRatingSafe;

  /// No description provided for @searchRatingSketchy.
  ///
  /// In en, this message translates to:
  /// **'Sketchy'**
  String get searchRatingSketchy;

  /// No description provided for @searchRatingRestricted.
  ///
  /// In en, this message translates to:
  /// **'Restricted'**
  String get searchRatingRestricted;

  /// No description provided for @searchRatingNeedsKey.
  ///
  /// In en, this message translates to:
  /// **'Restricted content needs a {provider} API key.'**
  String searchRatingNeedsKey(String provider);

  /// No description provided for @searchRatingDisabledInSettings.
  ///
  /// In en, this message translates to:
  /// **'Some content types are turned off in the {provider} settings.'**
  String searchRatingDisabledInSettings(String provider);

  /// No description provided for @searchOpenProviderSettings.
  ///
  /// In en, this message translates to:
  /// **'Open provider settings'**
  String get searchOpenProviderSettings;

  /// No description provided for @searchSortDateAdded.
  ///
  /// In en, this message translates to:
  /// **'Date added'**
  String get searchSortDateAdded;

  /// No description provided for @searchSortRelevance.
  ///
  /// In en, this message translates to:
  /// **'Relevance'**
  String get searchSortRelevance;

  /// No description provided for @searchSortRandom.
  ///
  /// In en, this message translates to:
  /// **'Random'**
  String get searchSortRandom;

  /// No description provided for @searchSortViews.
  ///
  /// In en, this message translates to:
  /// **'Views'**
  String get searchSortViews;

  /// No description provided for @searchSortFavorites.
  ///
  /// In en, this message translates to:
  /// **'Favorites'**
  String get searchSortFavorites;

  /// No description provided for @searchSortToplist.
  ///
  /// In en, this message translates to:
  /// **'Toplist'**
  String get searchSortToplist;

  /// No description provided for @searchTimeRangeLabel.
  ///
  /// In en, this message translates to:
  /// **'Toplist period'**
  String get searchTimeRangeLabel;

  /// No description provided for @searchRangeDay.
  ///
  /// In en, this message translates to:
  /// **'Last day'**
  String get searchRangeDay;

  /// No description provided for @searchRangeThreeDays.
  ///
  /// In en, this message translates to:
  /// **'3 days'**
  String get searchRangeThreeDays;

  /// No description provided for @searchRangeWeek.
  ///
  /// In en, this message translates to:
  /// **'Week'**
  String get searchRangeWeek;

  /// No description provided for @searchRangeMonth.
  ///
  /// In en, this message translates to:
  /// **'Month'**
  String get searchRangeMonth;

  /// No description provided for @searchRangeThreeMonths.
  ///
  /// In en, this message translates to:
  /// **'3 months'**
  String get searchRangeThreeMonths;

  /// No description provided for @searchRangeSixMonths.
  ///
  /// In en, this message translates to:
  /// **'6 months'**
  String get searchRangeSixMonths;

  /// No description provided for @searchRangeYear.
  ///
  /// In en, this message translates to:
  /// **'Year'**
  String get searchRangeYear;

  /// No description provided for @searchOrderLabel.
  ///
  /// In en, this message translates to:
  /// **'Order'**
  String get searchOrderLabel;

  /// No description provided for @searchOrderDescending.
  ///
  /// In en, this message translates to:
  /// **'Descending'**
  String get searchOrderDescending;

  /// No description provided for @searchOrderAscending.
  ///
  /// In en, this message translates to:
  /// **'Ascending'**
  String get searchOrderAscending;

  /// No description provided for @searchResolutionModeAtLeast.
  ///
  /// In en, this message translates to:
  /// **'At least'**
  String get searchResolutionModeAtLeast;

  /// No description provided for @searchResolutionModeExact.
  ///
  /// In en, this message translates to:
  /// **'Exactly'**
  String get searchResolutionModeExact;

  /// No description provided for @searchResolutionAny.
  ///
  /// In en, this message translates to:
  /// **'Any'**
  String get searchResolutionAny;

  /// No description provided for @searchResolutionCustom.
  ///
  /// In en, this message translates to:
  /// **'Custom'**
  String get searchResolutionCustom;

  /// No description provided for @searchResolutionMyScreen.
  ///
  /// In en, this message translates to:
  /// **'My screen ({size})'**
  String searchResolutionMyScreen(String size);

  /// No description provided for @searchResolutionWidth.
  ///
  /// In en, this message translates to:
  /// **'Width'**
  String get searchResolutionWidth;

  /// No description provided for @searchResolutionHeight.
  ///
  /// In en, this message translates to:
  /// **'Height'**
  String get searchResolutionHeight;

  /// No description provided for @searchResolutionInvalid.
  ///
  /// In en, this message translates to:
  /// **'Use 1 to 20000'**
  String get searchResolutionInvalid;

  /// No description provided for @searchResolutionSet.
  ///
  /// In en, this message translates to:
  /// **'Set'**
  String get searchResolutionSet;

  /// No description provided for @searchResolutionAdd.
  ///
  /// In en, this message translates to:
  /// **'Add'**
  String get searchResolutionAdd;

  /// No description provided for @searchFitTitle.
  ///
  /// In en, this message translates to:
  /// **'Fit my screen'**
  String get searchFitTitle;

  /// No description provided for @searchFitPerfect.
  ///
  /// In en, this message translates to:
  /// **'Perfect (up to 3% cropped)'**
  String get searchFitPerfect;

  /// No description provided for @searchFitExcellent.
  ///
  /// In en, this message translates to:
  /// **'Excellent (up to 10% cropped)'**
  String get searchFitExcellent;

  /// No description provided for @searchFitCompatible.
  ///
  /// In en, this message translates to:
  /// **'Compatible (up to 25% cropped)'**
  String get searchFitCompatible;

  /// No description provided for @searchFitFlexible.
  ///
  /// In en, this message translates to:
  /// **'Flexible (up to 40% cropped)'**
  String get searchFitFlexible;

  /// No description provided for @searchFitAny.
  ///
  /// In en, this message translates to:
  /// **'Any fit'**
  String get searchFitAny;

  /// No description provided for @searchFitHelp.
  ///
  /// In en, this message translates to:
  /// **'Keeps wallpapers that need little cropping on this screen ({size}).'**
  String searchFitHelp(String size);

  /// No description provided for @searchFitUpscaling.
  ///
  /// In en, this message translates to:
  /// **'Allow upscaling'**
  String get searchFitUpscaling;

  /// No description provided for @searchOrientationTitle.
  ///
  /// In en, this message translates to:
  /// **'Orientation'**
  String get searchOrientationTitle;

  /// No description provided for @searchOrientationAny.
  ///
  /// In en, this message translates to:
  /// **'Any'**
  String get searchOrientationAny;

  /// No description provided for @searchOrientationPortrait.
  ///
  /// In en, this message translates to:
  /// **'Portrait'**
  String get searchOrientationPortrait;

  /// No description provided for @searchOrientationLandscape.
  ///
  /// In en, this message translates to:
  /// **'Landscape'**
  String get searchOrientationLandscape;

  /// No description provided for @searchOrientationSquare.
  ///
  /// In en, this message translates to:
  /// **'Square'**
  String get searchOrientationSquare;

  /// No description provided for @searchRatioTitle.
  ///
  /// In en, this message translates to:
  /// **'Aspect ratio'**
  String get searchRatioTitle;

  /// No description provided for @searchLocalNote.
  ///
  /// In en, this message translates to:
  /// **'Applies to loaded results only, not the whole catalogue.'**
  String get searchLocalNote;

  /// No description provided for @searchColorNone.
  ///
  /// In en, this message translates to:
  /// **'Any colour'**
  String get searchColorNone;

  /// No description provided for @searchColorPick.
  ///
  /// In en, this message translates to:
  /// **'Pick'**
  String get searchColorPick;

  /// No description provided for @searchColorChange.
  ///
  /// In en, this message translates to:
  /// **'Change'**
  String get searchColorChange;

  /// No description provided for @searchColorRemove.
  ///
  /// In en, this message translates to:
  /// **'Remove colour'**
  String get searchColorRemove;

  /// No description provided for @searchColorChangeCurrent.
  ///
  /// In en, this message translates to:
  /// **'{color}, change colour'**
  String searchColorChangeCurrent(String color);

  /// No description provided for @searchRequiredTags.
  ///
  /// In en, this message translates to:
  /// **'Tags to include'**
  String get searchRequiredTags;

  /// No description provided for @searchExcludedTags.
  ///
  /// In en, this message translates to:
  /// **'Tags to exclude'**
  String get searchExcludedTags;

  /// No description provided for @searchTagAdd.
  ///
  /// In en, this message translates to:
  /// **'Add tag'**
  String get searchTagAdd;

  /// No description provided for @searchUploader.
  ///
  /// In en, this message translates to:
  /// **'Uploader'**
  String get searchUploader;

  /// No description provided for @searchFileType.
  ///
  /// In en, this message translates to:
  /// **'File type'**
  String get searchFileType;

  /// No description provided for @searchFileTypeAny.
  ///
  /// In en, this message translates to:
  /// **'Any'**
  String get searchFileTypeAny;

  /// No description provided for @searchFileTypePng.
  ///
  /// In en, this message translates to:
  /// **'PNG'**
  String get searchFileTypePng;

  /// No description provided for @searchFileTypeJpeg.
  ///
  /// In en, this message translates to:
  /// **'JPEG'**
  String get searchFileTypeJpeg;

  /// No description provided for @searchRecentClear.
  ///
  /// In en, this message translates to:
  /// **'Clear all'**
  String get searchRecentClear;

  /// No description provided for @searchRecentDelete.
  ///
  /// In en, this message translates to:
  /// **'Delete recent search {text}'**
  String searchRecentDelete(String text);

  /// No description provided for @settingsTitle.
  ///
  /// In en, this message translates to:
  /// **'Settings'**
  String get settingsTitle;

  /// No description provided for @settingsSectionAppearance.
  ///
  /// In en, this message translates to:
  /// **'Appearance'**
  String get settingsSectionAppearance;

  /// No description provided for @settingsThemeLabel.
  ///
  /// In en, this message translates to:
  /// **'Theme'**
  String get settingsThemeLabel;

  /// No description provided for @settingsThemeSystem.
  ///
  /// In en, this message translates to:
  /// **'System default'**
  String get settingsThemeSystem;

  /// No description provided for @settingsThemeLight.
  ///
  /// In en, this message translates to:
  /// **'Light'**
  String get settingsThemeLight;

  /// No description provided for @settingsThemeDark.
  ///
  /// In en, this message translates to:
  /// **'Dark'**
  String get settingsThemeDark;

  /// No description provided for @settingsDensityLabel.
  ///
  /// In en, this message translates to:
  /// **'Grid density'**
  String get settingsDensityLabel;

  /// No description provided for @settingsDensityCompact.
  ///
  /// In en, this message translates to:
  /// **'Compact'**
  String get settingsDensityCompact;

  /// No description provided for @settingsDensityComfortable.
  ///
  /// In en, this message translates to:
  /// **'Comfortable'**
  String get settingsDensityComfortable;

  /// No description provided for @settingsDensityLarge.
  ///
  /// In en, this message translates to:
  /// **'Large'**
  String get settingsDensityLarge;

  /// No description provided for @settingsSectionLanguage.
  ///
  /// In en, this message translates to:
  /// **'Language'**
  String get settingsSectionLanguage;

  /// No description provided for @settingsLanguageSystem.
  ///
  /// In en, this message translates to:
  /// **'System default'**
  String get settingsLanguageSystem;

  /// No description provided for @settingsLanguageEnglish.
  ///
  /// In en, this message translates to:
  /// **'English'**
  String get settingsLanguageEnglish;

  /// No description provided for @settingsLanguageSpanish.
  ///
  /// In en, this message translates to:
  /// **'Español'**
  String get settingsLanguageSpanish;

  /// No description provided for @settingsSectionProviders.
  ///
  /// In en, this message translates to:
  /// **'Providers'**
  String get settingsSectionProviders;

  /// No description provided for @settingsProviderKeyAdded.
  ///
  /// In en, this message translates to:
  /// **'API key added'**
  String get settingsProviderKeyAdded;

  /// No description provided for @settingsProviderNoKey.
  ///
  /// In en, this message translates to:
  /// **'No API key'**
  String get settingsProviderNoKey;

  /// No description provided for @settingsProvidersLoadError.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t load the providers.'**
  String get settingsProvidersLoadError;

  /// No description provided for @settingsSectionSearch.
  ///
  /// In en, this message translates to:
  /// **'Search'**
  String get settingsSectionSearch;

  /// No description provided for @settingsSearchHistory.
  ///
  /// In en, this message translates to:
  /// **'Save search history'**
  String get settingsSearchHistory;

  /// No description provided for @settingsSearchHistoryHint.
  ///
  /// In en, this message translates to:
  /// **'Recent searches stay on this device.'**
  String get settingsSearchHistoryHint;

  /// No description provided for @settingsClearHistory.
  ///
  /// In en, this message translates to:
  /// **'Clear search history'**
  String get settingsClearHistory;

  /// No description provided for @settingsClearHistoryTitle.
  ///
  /// In en, this message translates to:
  /// **'Clear search history?'**
  String get settingsClearHistoryTitle;

  /// No description provided for @settingsClearHistoryBody.
  ///
  /// In en, this message translates to:
  /// **'All recent searches will be removed from this device.'**
  String get settingsClearHistoryBody;

  /// No description provided for @settingsHistoryCleared.
  ///
  /// In en, this message translates to:
  /// **'Search history cleared'**
  String get settingsHistoryCleared;

  /// No description provided for @settingsSectionDownloads.
  ///
  /// In en, this message translates to:
  /// **'Downloads'**
  String get settingsSectionDownloads;

  /// No description provided for @settingsDuplicateLabel.
  ///
  /// In en, this message translates to:
  /// **'When a wallpaper was already downloaded'**
  String get settingsDuplicateLabel;

  /// No description provided for @settingsDuplicateSkip.
  ///
  /// In en, this message translates to:
  /// **'Skip it'**
  String get settingsDuplicateSkip;

  /// No description provided for @settingsDuplicateKeepBoth.
  ///
  /// In en, this message translates to:
  /// **'Keep both copies'**
  String get settingsDuplicateKeepBoth;

  /// No description provided for @settingsDestinationLabel.
  ///
  /// In en, this message translates to:
  /// **'Saved to'**
  String get settingsDestinationLabel;

  /// No description provided for @settingsSectionStorage.
  ///
  /// In en, this message translates to:
  /// **'Storage'**
  String get settingsSectionStorage;

  /// No description provided for @settingsCacheLabel.
  ///
  /// In en, this message translates to:
  /// **'Image cache'**
  String get settingsCacheLabel;

  /// No description provided for @settingsCacheValue.
  ///
  /// In en, this message translates to:
  /// **'{used} of {limit}'**
  String settingsCacheValue(String used, String limit);

  /// No description provided for @settingsCacheLoadError.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t read the cache size.'**
  String get settingsCacheLoadError;

  /// No description provided for @settingsClearCache.
  ///
  /// In en, this message translates to:
  /// **'Clear image cache'**
  String get settingsClearCache;

  /// No description provided for @settingsClearCacheTitle.
  ///
  /// In en, this message translates to:
  /// **'Clear the image cache?'**
  String get settingsClearCacheTitle;

  /// No description provided for @settingsClearCacheBody.
  ///
  /// In en, this message translates to:
  /// **'Thumbnails and previews download again when needed. Your library and downloads are not affected.'**
  String get settingsClearCacheBody;

  /// No description provided for @settingsCacheCleared.
  ///
  /// In en, this message translates to:
  /// **'Image cache cleared'**
  String get settingsCacheCleared;

  /// No description provided for @settingsSectionPrivacy.
  ///
  /// In en, this message translates to:
  /// **'Privacy'**
  String get settingsSectionPrivacy;

  /// No description provided for @settingsPrivacyNoAccount.
  ///
  /// In en, this message translates to:
  /// **'No account: {product} has no sign-in and no server of its own.'**
  String settingsPrivacyNoAccount(String product);

  /// No description provided for @settingsPrivacyNoTracking.
  ///
  /// In en, this message translates to:
  /// **'No tracking: no analytics and no ads.'**
  String get settingsPrivacyNoTracking;

  /// No description provided for @settingsPrivacyKeyStored.
  ///
  /// In en, this message translates to:
  /// **'API keys are stored encrypted on this device and sent only to the provider they belong to.'**
  String get settingsPrivacyKeyStored;

  /// No description provided for @settingsSectionAbout.
  ///
  /// In en, this message translates to:
  /// **'About'**
  String get settingsSectionAbout;

  /// No description provided for @settingsAboutRow.
  ///
  /// In en, this message translates to:
  /// **'About {product}'**
  String settingsAboutRow(String product);

  /// No description provided for @settingsAboutRowHint.
  ///
  /// In en, this message translates to:
  /// **'Version, credits and licences'**
  String get settingsAboutRowHint;

  /// No description provided for @aboutTitle.
  ///
  /// In en, this message translates to:
  /// **'About'**
  String get aboutTitle;

  /// No description provided for @aboutVersion.
  ///
  /// In en, this message translates to:
  /// **'Version {version}'**
  String aboutVersion(String version);

  /// No description provided for @aboutVersionUnavailable.
  ///
  /// In en, this message translates to:
  /// **'Version unavailable'**
  String get aboutVersionUnavailable;

  /// No description provided for @aboutTagline.
  ///
  /// In en, this message translates to:
  /// **'Discover, search, organise and download wallpapers from independent providers.'**
  String get aboutTagline;

  /// No description provided for @aboutSectionProviders.
  ///
  /// In en, this message translates to:
  /// **'Providers'**
  String get aboutSectionProviders;

  /// No description provided for @aboutProviderCredit.
  ///
  /// In en, this message translates to:
  /// **'Wallpapers and metadata from {provider}. Every wallpaper belongs to its author.'**
  String aboutProviderCredit(String provider);

  /// No description provided for @aboutProviderVisit.
  ///
  /// In en, this message translates to:
  /// **'Visit {provider}'**
  String aboutProviderVisit(String provider);

  /// No description provided for @aboutSectionLegal.
  ///
  /// In en, this message translates to:
  /// **'Licences'**
  String get aboutSectionLegal;

  /// No description provided for @aboutLicences.
  ///
  /// In en, this message translates to:
  /// **'Open-source licences'**
  String get aboutLicences;

  /// No description provided for @aboutFontCredit.
  ///
  /// In en, this message translates to:
  /// **'Typeface: Plus Jakarta Sans by the Plus Jakarta Sans Project Authors, under the SIL Open Font License 1.1.'**
  String get aboutFontCredit;

  /// No description provided for @aboutFontSource.
  ///
  /// In en, this message translates to:
  /// **'Typeface source'**
  String get aboutFontSource;

  /// No description provided for @aboutLinkFailed.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t open the link.'**
  String get aboutLinkFailed;

  /// No description provided for @drawerSectionProviders.
  ///
  /// In en, this message translates to:
  /// **'Providers'**
  String get drawerSectionProviders;

  /// No description provided for @drawerSectionLibrary.
  ///
  /// In en, this message translates to:
  /// **'Library'**
  String get drawerSectionLibrary;

  /// No description provided for @drawerSectionApp.
  ///
  /// In en, this message translates to:
  /// **'App'**
  String get drawerSectionApp;

  /// No description provided for @drawerFavourites.
  ///
  /// In en, this message translates to:
  /// **'Favourites'**
  String get drawerFavourites;

  /// No description provided for @drawerCollections.
  ///
  /// In en, this message translates to:
  /// **'Collections'**
  String get drawerCollections;

  /// No description provided for @drawerDownloads.
  ///
  /// In en, this message translates to:
  /// **'Downloads'**
  String get drawerDownloads;

  /// No description provided for @drawerSettings.
  ///
  /// In en, this message translates to:
  /// **'Settings'**
  String get drawerSettings;

  /// No description provided for @drawerAbout.
  ///
  /// In en, this message translates to:
  /// **'About and licences'**
  String get drawerAbout;

  /// No description provided for @providerStatusReady.
  ///
  /// In en, this message translates to:
  /// **'Ready · API key optional'**
  String get providerStatusReady;

  /// No description provided for @providerStatusKeyAdded.
  ///
  /// In en, this message translates to:
  /// **'API key added'**
  String get providerStatusKeyAdded;

  /// No description provided for @providerSettingsTooltip.
  ///
  /// In en, this message translates to:
  /// **'{provider} settings'**
  String providerSettingsTooltip(String provider);

  /// No description provided for @providerLoadFailed.
  ///
  /// In en, this message translates to:
  /// **'Providers couldn\'t be loaded.'**
  String get providerLoadFailed;
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  Future<AppLocalizations> load(Locale locale) {
    return SynchronousFuture<AppLocalizations>(lookupAppLocalizations(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['en', 'es'].contains(locale.languageCode);

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}

AppLocalizations lookupAppLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'en':
      return AppLocalizationsEn();
    case 'es':
      return AppLocalizationsEs();
  }

  throw FlutterError(
    'AppLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
