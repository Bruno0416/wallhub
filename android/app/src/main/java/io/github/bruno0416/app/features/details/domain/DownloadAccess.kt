package io.github.bruno0416.app.features.details.domain

import io.github.bruno0416.app.core.model.DownloadAuthorization
import io.github.bruno0416.app.core.model.DownloadAvailability
import io.github.bruno0416.app.core.model.ProviderInfo

/** Whether the wallpaper's original may be saved on the device, from its provider's terms. */
enum class DownloadAccess {
    /** The provider is still being read: no download can start yet. */
    Resolving,

    /** The provider's terms authorise saving the original. */
    Allowed,

    /** The provider has not granted permission yet: its page is offered instead. */
    PendingPermission,

    /** The provider allows viewing only: its page is offered instead. */
    DisplayOnly,

    /** The provider is no longer available (retired): nothing new can be saved from it. */
    Unavailable,

    /**
     * The provider decides per item and this one is not offered (artist choice, premium,
     * external or unsupported file, restricted): its page is offered instead.
     */
    ItemNotOffered,
    ;

    /** Saving is refused: the source page is the alternative. */
    val blocked: Boolean get() = this != Resolving && this != Allowed

    companion object {
        /**
         * [provider] is the active descriptor of the wallpaper's provider, null when it is not in
         * the provider list (retired); [resolved] is false while the list is being read.
         * [availability] is the item's own state for a [DownloadAuthorization.PerItem] provider;
         * null (unknown, e.g. a stored snapshot) leaves the decision to the provider, which the
         * engine asks before any transfer.
         */
        fun of(
            resolved: Boolean,
            provider: ProviderInfo?,
            availability: DownloadAvailability? = null,
        ): DownloadAccess = when {
            !resolved -> Resolving
            provider == null -> Unavailable
            else -> when (provider.descriptor.capabilities.download) {
                DownloadAuthorization.Authorized -> Allowed
                DownloadAuthorization.PendingPermission -> PendingPermission
                DownloadAuthorization.DisplayOnly -> DisplayOnly
                DownloadAuthorization.PerItem -> when (availability) {
                    null, DownloadAvailability.Available -> Allowed
                    else -> ItemNotOffered
                }
            }
        }
    }
}
