// ignore: unused_import
import 'package:intl/intl.dart' as intl;

import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Spanish Castilian (`es`).
class AppLocalizationsEs extends AppLocalizations {
  AppLocalizationsEs([String locale = 'es']) : super(locale);

  @override
  String get collectionsEmptyTitle => 'Aún no tienes colecciones';

  @override
  String get collectionsEmptyBody =>
      'Agrupa fondos de cualquier proveedor en tus propias colecciones.';

  @override
  String get collectionsNew => 'Nueva colección';

  @override
  String get collectionsNameLabel => 'Nombre';

  @override
  String get collectionsCreateTitle => 'Nueva colección';

  @override
  String get collectionsRenameTitle => 'Renombrar colección';

  @override
  String get collectionsNameInvalid => 'Escribe un nombre para la colección.';

  @override
  String get collectionsNameTaken => 'Ya tienes una colección con ese nombre.';

  @override
  String get collectionsDeleteTitle => '¿Eliminar esta colección?';

  @override
  String collectionsDeleteBody(String name) {
    return 'Se eliminará \"$name\". Los fondos que contiene no se eliminan.';
  }

  @override
  String get collectionsDeleted => 'Colección eliminada';

  @override
  String collectionsItemCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count fondos',
      one: '1 fondo',
      zero: 'Vacía',
    );
    return '$_temp0';
  }

  @override
  String collectionsOptionsTooltip(String name) {
    return 'Opciones de $name';
  }

  @override
  String get collectionsLoadErrorTitle =>
      'No se pudieron cargar tus colecciones';

  @override
  String get collectionEmptyTitle => 'Esta colección está vacía';

  @override
  String get collectionEmptyBody =>
      'Añade fondos desde su pantalla de detalle.';

  @override
  String get collectionRemoveItemTooltip => 'Quitar de la colección';

  @override
  String get collectionItemRemoved => 'Quitado de la colección';

  @override
  String get collectionNotFoundTitle => 'Esta colección ya no existe';

  @override
  String get collectionLoadErrorTitle => 'No se pudo cargar esta colección';

  @override
  String get colorsInfoTooltip => 'Sobre la búsqueda por color';

  @override
  String get colorsInfoTitle => 'Cómo funciona la búsqueda por color';

  @override
  String colorsInfoBody(String provider) {
    return '$provider filtra con una paleta fija de colores, no con cualquier color. Si escribes un color personalizado, la aplicación elige el color de la paleta más cercano y te dice cuánto se parece.';
  }

  @override
  String colorsProviderLine(String provider, int count) {
    return 'Filtro de color de $provider · paleta fija de $count colores';
  }

  @override
  String colorsPaletteTitle(String provider) {
    return 'Paleta de $provider';
  }

  @override
  String get colorsCustomTitle => 'Color personalizado';

  @override
  String get colorsHexLabel => 'Color HEX';

  @override
  String get colorsHexHint => '#EC679C';

  @override
  String get colorsHexSupporting => '3 o 6 dígitos hexadecimales, con o sin #';

  @override
  String get colorsHexInvalid =>
      'Color no válido. Usa 3 o 6 dígitos hexadecimales, como #EC679C.';

  @override
  String colorsMatchSummary(String requested, String provider, String matched) {
    return 'Pedido $requested → filtro de $provider $matched';
  }

  @override
  String get colorsQualityExact => 'Coincidencia exacta';

  @override
  String get colorsQualityClose => 'Coincidencia cercana';

  @override
  String get colorsQualityApproximate => 'Coincidencia aproximada';

  @override
  String get colorsQualityDistant => 'Coincidencia lejana';

  @override
  String get colorsCopyHex => 'Copiar HEX';

  @override
  String colorsCopied(String hex) {
    return 'Copiado $hex';
  }

  @override
  String get colorsShowWallpapers => 'Ver fondos';

  @override
  String get colorsPickPrompt =>
      'Elige un color para ver los fondos que coinciden.';

  @override
  String colorsResultsTitle(String hex) {
    return 'Fondos para $hex';
  }

  @override
  String get colorsClear => 'Quitar color';

  @override
  String get colorsLoading => 'Cargando fondos';

  @override
  String get colorsEmptyTitle => 'No hay fondos de este color';

  @override
  String colorsEmptyBody(String provider) {
    return '$provider no tiene nada para este color ahora mismo. Prueba con otro.';
  }

  @override
  String get colorsErrorTitle => 'No se pudieron cargar los fondos';

  @override
  String colorsUnsupportedTitle(String provider) {
    return '$provider no busca por color';
  }

  @override
  String get colorsUnsupportedBody =>
      'La búsqueda por color solo se ofrece cuando el proveedor la admite.';

  @override
  String get colorPickerTitle => 'Elegir un color';

  @override
  String colorPickerNote(String provider) {
    return 'Elige un color de la paleta de $provider, o escribe un color HEX y la aplicación usará el más cercano.';
  }

  @override
  String get colorPickerUse => 'Usar este color';

  @override
  String colorPickerUseNamed(String color) {
    return 'Usar $color';
  }

  @override
  String colorNameWithHex(String name, String hex) {
    return '$name, $hex';
  }

  @override
  String get colorName660000 => 'Granate';

  @override
  String get colorName990000 => 'Rojo oscuro';

  @override
  String get colorNameCC0000 => 'Rojo';

  @override
  String get colorNameCC3333 => 'Rojo claro';

  @override
  String get colorNameEA4C88 => 'Rosa';

  @override
  String get colorName993399 => 'Púrpura';

  @override
  String get colorName663399 => 'Violeta';

  @override
  String get colorName333399 => 'Índigo';

  @override
  String get colorName0066CC => 'Azul';

  @override
  String get colorName0099CC => 'Azul cielo';

  @override
  String get colorName66CCCC => 'Turquesa';

  @override
  String get colorName77CC33 => 'Verde lima';

  @override
  String get colorName669900 => 'Verde';

  @override
  String get colorName336600 => 'Verde oscuro';

  @override
  String get colorName666600 => 'Oliva';

  @override
  String get colorName999900 => 'Amarillo oscuro';

  @override
  String get colorNameCCCC33 => 'Amarillo verdoso';

  @override
  String get colorNameFFFF00 => 'Amarillo';

  @override
  String get colorNameFFCC33 => 'Amarillo dorado';

  @override
  String get colorNameFF9900 => 'Naranja';

  @override
  String get colorNameFF6600 => 'Naranja oscuro';

  @override
  String get colorNameCC6633 => 'Terracota';

  @override
  String get colorName996633 => 'Marrón claro';

  @override
  String get colorName663300 => 'Marrón';

  @override
  String get colorName000000 => 'Negro';

  @override
  String get colorName999999 => 'Gris';

  @override
  String get colorNameCCCCCC => 'Gris claro';

  @override
  String get colorNameFFFFFF => 'Blanco';

  @override
  String get colorName424153 => 'Gris pizarra';

  @override
  String get navExplore => 'Explorar';

  @override
  String get navLibrary => 'Biblioteca';

  @override
  String get navColors => 'Colores';

  @override
  String get actionRetry => 'Reintentar';

  @override
  String get actionCancel => 'Cancelar';

  @override
  String get actionSave => 'Guardar';

  @override
  String get actionDelete => 'Eliminar';

  @override
  String get actionClose => 'Cerrar';

  @override
  String get actionBack => 'Atrás';

  @override
  String get actionDone => 'Listo';

  @override
  String get actionClear => 'Borrar';

  @override
  String get actionApply => 'Aplicar';

  @override
  String get actionReset => 'Restablecer';

  @override
  String get actionOpen => 'Abrir';

  @override
  String get actionCopy => 'Copiar';

  @override
  String get actionRename => 'Renombrar';

  @override
  String get actionCreate => 'Crear';

  @override
  String get actionMore => 'Más opciones';

  @override
  String startupErrorTitle(String product) {
    return '$product no pudo iniciarse';
  }

  @override
  String get startupErrorBody =>
      'No se pudo abrir el almacenamiento local. Inténtalo de nuevo; si sigue fallando, borra los datos de la app desde los ajustes de Android.';

  @override
  String get errorOffline =>
      'Sin conexión. Revisa tu red e inténtalo de nuevo.';

  @override
  String get errorTimeout => 'El proveedor tardó demasiado en responder.';

  @override
  String get errorConnection => 'No se pudo contactar con el proveedor.';

  @override
  String get errorRateLimited =>
      'Demasiadas solicitudes. Espera un momento e inténtalo de nuevo.';

  @override
  String errorRateLimitedSeconds(int seconds) {
    return 'Demasiadas solicitudes. Inténtalo de nuevo en $seconds s.';
  }

  @override
  String get errorInvalidApiKey => 'El proveedor rechazó la clave de API.';

  @override
  String get errorAuthenticationRequired =>
      'Este contenido necesita una clave de API.';

  @override
  String get errorContentRestricted => 'Este contenido está restringido.';

  @override
  String get errorNotFound => 'No encontrado. Puede que se haya eliminado.';

  @override
  String get errorUnsupported => 'Este proveedor no admite esa opción.';

  @override
  String get errorInvalidResponse =>
      'El proveedor envió una respuesta inesperada.';

  @override
  String get errorInvalidQuery => 'Esta combinación de filtros no es válida.';

  @override
  String get errorInvalidInput => 'Revisa el valor e inténtalo de nuevo.';

  @override
  String get errorAlreadyExists => 'Ese nombre ya está en uso.';

  @override
  String get errorDatabase =>
      'No se pudieron leer o guardar los datos locales.';

  @override
  String get errorStorage => 'No se pudo guardar el archivo.';

  @override
  String get errorInsufficientSpace =>
      'No hay suficiente espacio libre en el dispositivo.';

  @override
  String get errorDownloadInterrupted => 'La descarga se interrumpió.';

  @override
  String get errorIntegrity =>
      'El archivo no superó la verificación y se descartó.';

  @override
  String get errorUnexpected => 'Algo salió mal.';

  @override
  String get detailShareLink => 'Compartir enlace';

  @override
  String get detailOpenSource => 'Abrir página de origen';

  @override
  String get detailOpenSourceFailed => 'No se pudo abrir la página.';

  @override
  String get detailDownload => 'Descargar';

  @override
  String get detailDownloadAgain => 'Descargar de nuevo';

  @override
  String get detailDownloadStarted => 'Descarga iniciada';

  @override
  String get detailDownloadQueued => 'Esperando para descargar';

  @override
  String detailDownloading(int percent) {
    return 'Descargando $percent%';
  }

  @override
  String get detailDownloadingUnknown => 'Descargando';

  @override
  String get detailDownloadSaving => 'Verificando y guardando';

  @override
  String get detailDownloadCancel => 'Cancelar descarga';

  @override
  String get detailDownloadedOpen => 'Descargado. Abrir fondo de pantalla';

  @override
  String get detailDownloadCompleted => 'Guardado en tu galería';

  @override
  String detailDownloadFailedReason(String reason) {
    return 'La descarga falló. $reason';
  }

  @override
  String get detailDownloadOpenFailed =>
      'No se pudo abrir el archivo. Puede que se haya eliminado.';

  @override
  String get detailImageLoading => 'Cargando vista previa';

  @override
  String get detailImageError => 'No se pudo cargar la vista previa.';

  @override
  String get detailFavouriteAdd => 'Añadir a favoritos';

  @override
  String get detailFavouriteRemove => 'Quitar de favoritos';

  @override
  String get detailFavouriteAdded => 'Añadido a favoritos';

  @override
  String get detailFavouriteRemoved => 'Quitado de favoritos';

  @override
  String get detailCollectionAdd => 'Añadir a una colección';

  @override
  String get detailCollectionTitle => 'Añadir a una colección';

  @override
  String get detailCollectionNew => 'Nueva colección';

  @override
  String get detailCollectionNameLabel => 'Nombre';

  @override
  String get detailCollectionNameEmpty => 'Escribe un nombre.';

  @override
  String get detailCollectionNameTaken =>
      'Ya existe una colección con este nombre.';

  @override
  String detailCollectionCount(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count fondos',
      one: '1 fondo',
      zero: 'Vacía',
    );
    return '$_temp0';
  }

  @override
  String detailCollectionAdded(String name) {
    return 'Añadido a $name';
  }

  @override
  String detailCollectionRemoved(String name) {
    return 'Quitado de $name';
  }

  @override
  String get detailCollectionLoadError =>
      'No se pudieron cargar tus colecciones.';

  @override
  String get detailInfo => 'Detalles';

  @override
  String detailTitleSize(int width, int height) {
    return '$width × $height';
  }

  @override
  String detailUploadedBy(String name) {
    return 'Subido por $name';
  }

  @override
  String get detailProvider => 'Proveedor';

  @override
  String get detailResolution => 'Resolución';

  @override
  String get detailAspectRatio => 'Relación de aspecto';

  @override
  String get detailFormat => 'Formato';

  @override
  String get detailFileSize => 'Tamaño del archivo';

  @override
  String get detailCategory => 'Categoría';

  @override
  String get detailRating => 'Clasificación';

  @override
  String get detailViews => 'Visitas';

  @override
  String get detailFavouritesCount => 'Favoritos';

  @override
  String get detailUploadedOn => 'Subido';

  @override
  String get detailSource => 'Origen';

  @override
  String get detailTags => 'Etiquetas';

  @override
  String get detailPalette => 'Colores';

  @override
  String detailPaletteSwatch(String hex) {
    return 'Color $hex';
  }

  @override
  String get detailCategoryGeneral => 'General';

  @override
  String get detailCategoryAnime => 'Anime';

  @override
  String get detailCategoryPeople => 'Personas';

  @override
  String get detailRatingSafe => 'Seguro';

  @override
  String get detailRatingSketchy => 'Dudoso';

  @override
  String get detailRatingRestricted => 'Restringido';

  @override
  String get detailMetadataError => 'No se pudieron cargar más detalles.';

  @override
  String get detailFitTitle => 'Ajuste en esta pantalla';

  @override
  String get detailFitPerfect => 'Ajuste perfecto';

  @override
  String get detailFitExcellent => 'Ajuste excelente';

  @override
  String get detailFitCompatible => 'Buen ajuste';

  @override
  String get detailFitFlexible => 'Ajuste holgado';

  @override
  String get detailFitAny => 'Ajuste pobre';

  @override
  String get detailFitNoCrop => 'Llena tu pantalla sin recortes.';

  @override
  String detailFitCrop(int percent) {
    return 'Se recorta aproximadamente el $percent% de la imagen para llenar tu pantalla.';
  }

  @override
  String get detailFitUpscale =>
      'Es más pequeña que tu pantalla: se amplía y puede verse borrosa.';

  @override
  String get detailSimilar => 'Fondos similares';

  @override
  String get detailSimilarEmpty => 'No se encontraron fondos similares.';

  @override
  String detailSimilarOpen(String resolution) {
    return 'Abrir fondo similar $resolution';
  }

  @override
  String detailTagSearch(String tag) {
    return 'Buscar la etiqueta $tag';
  }

  @override
  String get downloadsEmptyTitle => 'Aún no hay descargas';

  @override
  String get downloadsEmptyBody =>
      'Los fondos que descargues aparecen aquí, sea cual sea su proveedor.';

  @override
  String get downloadsEmptyAction => 'Explorar fondos';

  @override
  String get downloadsLoadErrorTitle => 'No se pudieron cargar tus descargas';

  @override
  String get downloadsStateQueued => 'En espera';

  @override
  String get downloadsStateRunning => 'Descargando';

  @override
  String get downloadsStateSaving => 'Guardando';

  @override
  String get downloadsStateCompleted => 'Guardado';

  @override
  String get downloadsStateFailed => 'Falló';

  @override
  String get downloadsStateCancelled => 'Cancelada';

  @override
  String get downloadsStateMissing => 'Archivo no encontrado';

  @override
  String downloadsProgress(String done, String total) {
    return '$done de $total';
  }

  @override
  String get downloadsCancel => 'Cancelar';

  @override
  String get downloadsCancelTooltip => 'Cancelar descarga';

  @override
  String get downloadsRemove => 'Quitar del historial';

  @override
  String get downloadsRemoved => 'Quitado del historial';

  @override
  String get downloadsDownloadAgain => 'Descargar de nuevo';

  @override
  String get downloadsOpenFailed =>
      'No se pudo abrir el archivo. Puede que se haya movido o eliminado.';

  @override
  String downloadsMissingHint(String product) {
    return 'El archivo se eliminó o movió fuera de $product.';
  }

  @override
  String downloadsItemLabel(
    String provider,
    int width,
    int height,
    String state,
  ) {
    return '$provider, $width por $height, $state';
  }

  @override
  String get downloadsProgressLabel => 'Progreso de la descarga';

  @override
  String wallpaperTileLabel(int width, int height, String provider) {
    return '$width por $height, $provider';
  }

  @override
  String get wallpaperFavoriteAdd => 'Añadir a favoritos';

  @override
  String get wallpaperFavoriteRemove => 'Quitar de favoritos';

  @override
  String get wallpaperImageRetry => 'La imagen no cargó. Toca para reintentar.';

  @override
  String get feedLoading => 'Cargando fondos';

  @override
  String get feedLoadingMore => 'Cargando más fondos';

  @override
  String get feedEnd => 'Has llegado al final';

  @override
  String get feedPartialMatch =>
      'Solo una parte de los resultados cargados cumple el filtro local';

  @override
  String get feedContinue => 'Continuar';

  @override
  String get exploreMenuTooltip => 'Abrir menú';

  @override
  String get exploreRefresh => 'Actualizar';

  @override
  String exploreSearchHint(String provider) {
    return 'Buscar en $provider';
  }

  @override
  String get exploreSearchFilters => 'Búsqueda y filtros';

  @override
  String get exploreClearSearch => 'Borrar búsqueda';

  @override
  String get exploreEmptyTitle => 'No se encontraron fondos';

  @override
  String get exploreEmptyBody =>
      'Prueba con menos filtros o con otra búsqueda.';

  @override
  String get exploreEmptyAction => 'Restablecer filtros';

  @override
  String get exploreErrorTitle => 'No se pudieron cargar los fondos';

  @override
  String get exploreOfflineTitle => 'Sin conexión';

  @override
  String get exploreRateLimitedTitle => 'Demasiadas solicitudes';

  @override
  String get exploreChipsLabel => 'Filtros rápidos';

  @override
  String get exploreSortTitle => 'Ordenar por';

  @override
  String get exploreTimeRangeTitle => 'Periodo';

  @override
  String get exploreOrientationTitle => 'Orientación';

  @override
  String get exploreOrientationChip => 'Orientación';

  @override
  String get exploreFitChip => 'Ajustar a mi pantalla';

  @override
  String exploreFilterColor(String hex) {
    return 'Color $hex';
  }

  @override
  String exploreFilterMinResolution(int width, int height) {
    return 'Al menos $width×$height';
  }

  @override
  String exploreFilterExactResolution(int width, int height) {
    return '$width×$height';
  }

  @override
  String get orientationAny => 'Cualquiera';

  @override
  String get orientationPortrait => 'Vertical';

  @override
  String get orientationLandscape => 'Horizontal';

  @override
  String get orientationSquare => 'Cuadrada';

  @override
  String get sortDateAdded => 'Más recientes';

  @override
  String get sortRelevance => 'Relevancia';

  @override
  String get sortRandom => 'Aleatorio';

  @override
  String get sortViews => 'Más vistos';

  @override
  String get sortFavorites => 'Más favoritos';

  @override
  String get sortToplist => 'Los mejores';

  @override
  String get timeRangeDay => 'Último día';

  @override
  String get timeRangeThreeDays => 'Últimos 3 días';

  @override
  String get timeRangeWeek => 'Última semana';

  @override
  String get timeRangeMonth => 'Último mes';

  @override
  String get timeRangeThreeMonths => 'Últimos 3 meses';

  @override
  String get timeRangeSixMonths => 'Últimos 6 meses';

  @override
  String get timeRangeYear => 'Último año';

  @override
  String get categoryGeneral => 'General';

  @override
  String get categoryAnime => 'Anime';

  @override
  String get categoryPeople => 'Personas';

  @override
  String get libraryTitle => 'Biblioteca';

  @override
  String get libraryTabsLabel => 'Secciones de la biblioteca';

  @override
  String get libraryTabFavorites => 'Favoritos';

  @override
  String get libraryTabCollections => 'Colecciones';

  @override
  String get libraryTabDownloads => 'Descargas';

  @override
  String get librarySettingsTooltip => 'Ajustes';

  @override
  String get librarySortNewest => 'Más recientes primero';

  @override
  String get librarySortOldest => 'Más antiguos primero';

  @override
  String get librarySortLabel => 'Ordenar favoritos';

  @override
  String get libraryFavoritesEmptyTitle => 'Aún no tienes favoritos';

  @override
  String get libraryFavoritesEmptyBody =>
      'Toca el corazón de un fondo para guardarlo aquí.';

  @override
  String get libraryFavoritesEmptyAction => 'Explorar fondos';

  @override
  String get libraryLoadErrorTitle => 'No se pudo cargar tu biblioteca';

  @override
  String get libraryFavoriteRemoved => 'Quitado de favoritos';

  @override
  String get libraryUndo => 'Deshacer';

  @override
  String get libraryRemoveFavoriteTooltip => 'Quitar de favoritos';

  @override
  String get libraryLoadingMore => 'Cargando más';

  @override
  String get providerScreenNotFound => 'Este proveedor no está disponible.';

  @override
  String get providerScreenLoadError => 'No se pudo cargar este proveedor.';

  @override
  String providerScreenWebsite(String provider) {
    return 'Abrir el sitio web de $provider';
  }

  @override
  String get providerScreenKeySection => 'Clave de API';

  @override
  String get providerScreenKeyAdded => 'Clave de API añadida';

  @override
  String get providerScreenKeyNone => 'Sin clave de API';

  @override
  String providerScreenKeyIntro(String provider) {
    return 'Una clave permite que $provider sirva contenido que requiere cuenta. Es opcional.';
  }

  @override
  String get providerScreenKeyField => 'Clave de API';

  @override
  String get providerScreenKeyFieldNew => 'Nueva clave de API';

  @override
  String get providerScreenPaste => 'Pegar';

  @override
  String get providerScreenSave => 'Guardar clave';

  @override
  String get providerScreenValidating => 'Comprobando la clave…';

  @override
  String get providerScreenValid => 'Clave aceptada y guardada.';

  @override
  String get providerScreenRejected =>
      'El proveedor rechazó esta clave. Revísala e inténtalo de nuevo.';

  @override
  String get providerScreenOffline =>
      'No se pudo comprobar la clave porque no tienes conexión. Conéctate e inténtalo de nuevo.';

  @override
  String get providerScreenRemove => 'Quitar clave';

  @override
  String get providerScreenRemoveTitle => '¿Quitar la clave de API?';

  @override
  String get providerScreenRemoveBody =>
      'El contenido restringido se desactivará. Puedes añadir una clave de nuevo cuando quieras.';

  @override
  String get providerScreenRemoved => 'Clave de API quitada';

  @override
  String get providerScreenRatingsSection => 'Contenido';

  @override
  String get providerScreenRatingSafe => 'Seguro';

  @override
  String get providerScreenRatingSketchy => 'Dudoso';

  @override
  String get providerScreenRatingRestricted => 'Restringido';

  @override
  String get providerScreenRestrictedNeedsKey =>
      'Añade una clave de API para permitir contenido restringido.';

  @override
  String get providerScreenKeepOne => 'Mantén al menos un tipo activado.';

  @override
  String providerScreenPrivacyNote(Object provider) {
    return 'Tu clave se guarda cifrada en este dispositivo y solo se envía a la API de $provider.';
  }

  @override
  String get searchFieldHint => 'Buscar fondos de pantalla';

  @override
  String get searchFieldLabel => 'Texto de búsqueda';

  @override
  String searchProviderTitle(String provider) {
    return 'Buscar en $provider';
  }

  @override
  String searchProviderNote(String provider) {
    return 'Los resultados y filtros son solo de $provider.';
  }

  @override
  String get searchApply => 'Buscar';

  @override
  String get searchSectionCategories => 'Categorías';

  @override
  String get searchSectionContent => 'Contenido';

  @override
  String get searchSectionSort => 'Ordenar por';

  @override
  String get searchSectionResolution => 'Resolución';

  @override
  String get searchSectionDisplay => 'Pantalla';

  @override
  String get searchSectionColor => 'Color';

  @override
  String get searchSectionAdvanced => 'Avanzado';

  @override
  String get searchSectionRecent => 'Búsquedas recientes';

  @override
  String get searchCategoryGeneral => 'General';

  @override
  String get searchCategoryAnime => 'Anime';

  @override
  String get searchCategoryPeople => 'Personas';

  @override
  String get searchRatingSafe => 'Seguro';

  @override
  String get searchRatingSketchy => 'Dudoso';

  @override
  String get searchRatingRestricted => 'Restringido';

  @override
  String searchRatingNeedsKey(String provider) {
    return 'El contenido restringido necesita una clave de API de $provider.';
  }

  @override
  String searchRatingDisabledInSettings(String provider) {
    return 'Algunos tipos de contenido están desactivados en los ajustes de $provider.';
  }

  @override
  String get searchOpenProviderSettings => 'Abrir ajustes del proveedor';

  @override
  String get searchSortDateAdded => 'Fecha de subida';

  @override
  String get searchSortRelevance => 'Relevancia';

  @override
  String get searchSortRandom => 'Aleatorio';

  @override
  String get searchSortViews => 'Vistas';

  @override
  String get searchSortFavorites => 'Favoritos';

  @override
  String get searchSortToplist => 'Más populares';

  @override
  String get searchTimeRangeLabel => 'Periodo de los más populares';

  @override
  String get searchRangeDay => 'Último día';

  @override
  String get searchRangeThreeDays => '3 días';

  @override
  String get searchRangeWeek => 'Semana';

  @override
  String get searchRangeMonth => 'Mes';

  @override
  String get searchRangeThreeMonths => '3 meses';

  @override
  String get searchRangeSixMonths => '6 meses';

  @override
  String get searchRangeYear => 'Año';

  @override
  String get searchOrderLabel => 'Orden';

  @override
  String get searchOrderDescending => 'Descendente';

  @override
  String get searchOrderAscending => 'Ascendente';

  @override
  String get searchResolutionModeAtLeast => 'Al menos';

  @override
  String get searchResolutionModeExact => 'Exacta';

  @override
  String get searchResolutionAny => 'Cualquiera';

  @override
  String get searchResolutionCustom => 'Personalizada';

  @override
  String searchResolutionMyScreen(String size) {
    return 'Mi pantalla ($size)';
  }

  @override
  String get searchResolutionWidth => 'Ancho';

  @override
  String get searchResolutionHeight => 'Alto';

  @override
  String get searchResolutionInvalid => 'Usa de 1 a 20000';

  @override
  String get searchResolutionSet => 'Aplicar';

  @override
  String get searchResolutionAdd => 'Añadir';

  @override
  String get searchFitTitle => 'Ajustar a mi pantalla';

  @override
  String get searchFitPerfect => 'Perfecto (hasta 3 % recortado)';

  @override
  String get searchFitExcellent => 'Excelente (hasta 10 % recortado)';

  @override
  String get searchFitCompatible => 'Compatible (hasta 25 % recortado)';

  @override
  String get searchFitFlexible => 'Flexible (hasta 40 % recortado)';

  @override
  String get searchFitAny => 'Cualquier ajuste';

  @override
  String searchFitHelp(String size) {
    return 'Conserva los fondos que casi no se recortan en esta pantalla ($size).';
  }

  @override
  String get searchFitUpscaling => 'Permitir ampliar';

  @override
  String get searchOrientationTitle => 'Orientación';

  @override
  String get searchOrientationAny => 'Cualquiera';

  @override
  String get searchOrientationPortrait => 'Vertical';

  @override
  String get searchOrientationLandscape => 'Horizontal';

  @override
  String get searchOrientationSquare => 'Cuadrada';

  @override
  String get searchRatioTitle => 'Relación de aspecto';

  @override
  String get searchLocalNote =>
      'Solo se aplica a los resultados ya cargados, no a todo el catálogo.';

  @override
  String get searchColorNone => 'Cualquier color';

  @override
  String get searchColorPick => 'Elegir';

  @override
  String get searchColorChange => 'Cambiar';

  @override
  String get searchColorRemove => 'Quitar color';

  @override
  String searchColorChangeCurrent(String color) {
    return '$color, cambiar color';
  }

  @override
  String get searchRequiredTags => 'Etiquetas que deben aparecer';

  @override
  String get searchExcludedTags => 'Etiquetas que se excluyen';

  @override
  String get searchTagAdd => 'Añadir etiqueta';

  @override
  String get searchUploader => 'Autor';

  @override
  String get searchFileType => 'Tipo de archivo';

  @override
  String get searchFileTypeAny => 'Cualquiera';

  @override
  String get searchFileTypePng => 'PNG';

  @override
  String get searchFileTypeJpeg => 'JPEG';

  @override
  String get searchRecentClear => 'Borrar todo';

  @override
  String searchRecentDelete(String text) {
    return 'Eliminar la búsqueda reciente $text';
  }

  @override
  String get settingsTitle => 'Ajustes';

  @override
  String get settingsSectionAppearance => 'Apariencia';

  @override
  String get settingsThemeLabel => 'Tema';

  @override
  String get settingsThemeSystem => 'Predeterminado del sistema';

  @override
  String get settingsThemeLight => 'Claro';

  @override
  String get settingsThemeDark => 'Oscuro';

  @override
  String get settingsDensityLabel => 'Densidad de la cuadrícula';

  @override
  String get settingsDensityCompact => 'Compacta';

  @override
  String get settingsDensityComfortable => 'Cómoda';

  @override
  String get settingsDensityLarge => 'Grande';

  @override
  String get settingsSectionLanguage => 'Idioma';

  @override
  String get settingsLanguageSystem => 'Predeterminado del sistema';

  @override
  String get settingsLanguageEnglish => 'English';

  @override
  String get settingsLanguageSpanish => 'Español';

  @override
  String get settingsSectionProviders => 'Proveedores';

  @override
  String get settingsProviderKeyAdded => 'Clave de API añadida';

  @override
  String get settingsProviderNoKey => 'Sin clave de API';

  @override
  String get settingsProvidersLoadError =>
      'No se pudieron cargar los proveedores.';

  @override
  String get settingsSectionSearch => 'Búsqueda';

  @override
  String get settingsSearchHistory => 'Guardar historial de búsqueda';

  @override
  String get settingsSearchHistoryHint =>
      'Las búsquedas recientes se quedan en este dispositivo.';

  @override
  String get settingsClearHistory => 'Borrar historial de búsqueda';

  @override
  String get settingsClearHistoryTitle => '¿Borrar el historial de búsqueda?';

  @override
  String get settingsClearHistoryBody =>
      'Se quitarán de este dispositivo todas las búsquedas recientes.';

  @override
  String get settingsHistoryCleared => 'Historial de búsqueda borrado';

  @override
  String get settingsSectionDownloads => 'Descargas';

  @override
  String get settingsDuplicateLabel => 'Si un fondo ya se descargó antes';

  @override
  String get settingsDuplicateSkip => 'Omitirlo';

  @override
  String get settingsDuplicateKeepBoth => 'Conservar ambas copias';

  @override
  String get settingsDestinationLabel => 'Se guarda en';

  @override
  String get settingsSectionStorage => 'Almacenamiento';

  @override
  String get settingsCacheLabel => 'Caché de imágenes';

  @override
  String settingsCacheValue(String used, String limit) {
    return '$used de $limit';
  }

  @override
  String get settingsCacheLoadError => 'No se pudo leer el tamaño de la caché.';

  @override
  String get settingsClearCache => 'Vaciar caché de imágenes';

  @override
  String get settingsClearCacheTitle => '¿Vaciar la caché de imágenes?';

  @override
  String get settingsClearCacheBody =>
      'Las miniaturas y vistas previas se descargarán de nuevo cuando hagan falta. Tu biblioteca y tus descargas no se ven afectadas.';

  @override
  String get settingsCacheCleared => 'Caché de imágenes vaciada';

  @override
  String get settingsSectionPrivacy => 'Privacidad';

  @override
  String settingsPrivacyNoAccount(String product) {
    return 'Sin cuenta: $product no tiene inicio de sesión ni servidor propio.';
  }

  @override
  String get settingsPrivacyNoTracking =>
      'Sin seguimiento: ni analíticas ni anuncios.';

  @override
  String get settingsPrivacyKeyStored =>
      'Las claves de API se guardan cifradas en este dispositivo y solo se envían al proveedor al que pertenecen.';

  @override
  String get settingsSectionAbout => 'Acerca de';

  @override
  String settingsAboutRow(String product) {
    return 'Acerca de $product';
  }

  @override
  String get settingsAboutRowHint => 'Versión, créditos y licencias';

  @override
  String get aboutTitle => 'Acerca de';

  @override
  String aboutVersion(String version) {
    return 'Versión $version';
  }

  @override
  String get aboutVersionUnavailable => 'Versión no disponible';

  @override
  String get aboutTagline =>
      'Descubre, busca, organiza y descarga fondos de pantalla de proveedores independientes.';

  @override
  String get aboutSectionProviders => 'Proveedores';

  @override
  String aboutProviderCredit(String provider) {
    return 'Fondos y metadatos de $provider. Cada fondo pertenece a su autor.';
  }

  @override
  String aboutProviderVisit(String provider) {
    return 'Visitar $provider';
  }

  @override
  String get aboutSectionLegal => 'Licencias';

  @override
  String get aboutLicences => 'Licencias de código abierto';

  @override
  String get aboutFontCredit =>
      'Tipografía: Plus Jakarta Sans, de Plus Jakarta Sans Project Authors, con la licencia SIL Open Font License 1.1.';

  @override
  String get aboutFontSource => 'Origen de la tipografía';

  @override
  String get aboutLinkFailed => 'No se pudo abrir el enlace.';

  @override
  String get drawerSectionProviders => 'Proveedores';

  @override
  String get drawerSectionLibrary => 'Biblioteca';

  @override
  String get drawerSectionApp => 'App';

  @override
  String get drawerFavourites => 'Favoritos';

  @override
  String get drawerCollections => 'Colecciones';

  @override
  String get drawerDownloads => 'Descargas';

  @override
  String get drawerSettings => 'Ajustes';

  @override
  String get drawerAbout => 'Acerca de y licencias';

  @override
  String get providerStatusReady => 'Listo · clave API opcional';

  @override
  String get providerStatusKeyAdded => 'Clave API añadida';

  @override
  String providerSettingsTooltip(String provider) {
    return 'Ajustes de $provider';
  }

  @override
  String get providerLoadFailed => 'No se pudieron cargar los proveedores.';
}
