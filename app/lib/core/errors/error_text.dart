import 'package:app/l10n/app_localizations.dart';
import 'package:app/core/bridge/generated/api/error.dart';
import 'package:app/core/bridge/generated/api/mirror.dart';

/// Localised, user-facing text for any error coming from the core. Never shows internals.
String errorText(AppLocalizations l10n, Object error) {
  if (error is! BridgeError) return l10n.errorUnexpected;
  return errorKindText(
    l10n,
    error.kind,
    retryAfterMs: error.retryAfterMs?.toInt(),
  );
}

String errorKindText(
  AppLocalizations l10n,
  ErrorKind kind, {
  int? retryAfterMs,
}) => switch (kind) {
  ErrorKind.offline => l10n.errorOffline,
  ErrorKind.timeout => l10n.errorTimeout,
  ErrorKind.connectionFailure => l10n.errorConnection,
  ErrorKind.rateLimited =>
    retryAfterMs != null && retryAfterMs > 0
        ? l10n.errorRateLimitedSeconds((retryAfterMs / 1000).ceil())
        : l10n.errorRateLimited,
  ErrorKind.invalidApiKey => l10n.errorInvalidApiKey,
  ErrorKind.authenticationRequired => l10n.errorAuthenticationRequired,
  ErrorKind.contentRestricted => l10n.errorContentRestricted,
  ErrorKind.notFound => l10n.errorNotFound,
  ErrorKind.unsupportedCapability => l10n.errorUnsupported,
  ErrorKind.invalidResponse => l10n.errorInvalidResponse,
  ErrorKind.invalidQuery => l10n.errorInvalidQuery,
  ErrorKind.invalidInput => l10n.errorInvalidInput,
  ErrorKind.alreadyExists => l10n.errorAlreadyExists,
  ErrorKind.databaseFailure => l10n.errorDatabase,
  ErrorKind.storageFailure => l10n.errorStorage,
  ErrorKind.insufficientSpace => l10n.errorInsufficientSpace,
  ErrorKind.downloadInterrupted => l10n.errorDownloadInterrupted,
  ErrorKind.integrityFailure => l10n.errorIntegrity,
  ErrorKind.cancelled || ErrorKind.unexpected => l10n.errorUnexpected,
};

/// Kind of an error, `unexpected` for anything not from the core.
ErrorKind errorKindOf(Object error) =>
    error is BridgeError ? error.kind : ErrorKind.unexpected;

bool isCancelled(Object error) =>
    error is BridgeError && error.kind == ErrorKind.cancelled;
