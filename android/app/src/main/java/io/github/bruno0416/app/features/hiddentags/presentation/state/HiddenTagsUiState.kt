package io.github.bruno0416.app.features.hiddentags.presentation.state

import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.HiddenTag
import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.hiddentags.HIDDEN_TAGS_MAX
import io.github.bruno0416.app.core.hiddentags.HiddenTagError

/**
 * A provider a hidden tag can be scoped to: one that declares tag exclusion. [native] says the
 * provider excludes the tags itself (they travel with the search); otherwise the device filters.
 */
data class HiddenTagScope(val providerId: ProviderId, val name: String, val native: Boolean)

/** Whether the hidden tags have been read. */
sealed interface HiddenTagsLoad {
    data object Loading : HiddenTagsLoad
    data class Failed(val kind: ErrorKind) : HiddenTagsLoad
    data object Ready : HiddenTagsLoad
}

/**
 * The add/edit form: [id] null adds. [error] is validated live while typing and after an engine
 * rejection; [touched] keeps the "Enter a tag" error away until the user has typed something.
 * [tagId] is the provider tag id of an entry hidden from a wallpaper; it is kept only while the
 * name and scope stay the same.
 */
data class HiddenTagEditor(
    val id: Long? = null,
    val name: String = "",
    val providerId: ProviderId? = null,
    val enabled: Boolean = true,
    val tagId: String? = null,
    val error: HiddenTagError? = null,
    val touched: Boolean = false,
    val saving: Boolean = false,
) {
    val isNew: Boolean get() = id == null

    /** Error to show under the field: everything except an untouched empty field. */
    val visibleError: HiddenTagError? get() = error?.takeUnless { it == HiddenTagError.Empty && !touched }

    val canSave: Boolean get() = error == null && !saving
}

/** Everything the hidden-tags screen shows. */
data class HiddenTagsUiState(
    val load: HiddenTagsLoad = HiddenTagsLoad.Loading,
    val tags: List<HiddenTag> = emptyList(),
    /** Master switch: off keeps the list but hides nothing. */
    val enabled: Boolean = true,
    /** Providers a tag can be scoped to, in registry order. */
    val scopes: List<HiddenTagScope> = emptyList(),
    /** Open add/edit form; null while closed. */
    val editor: HiddenTagEditor? = null,
    /** The "Clear all" confirmation is open. */
    val confirmClear: Boolean = false,
) {
    val isFull: Boolean get() = tags.size >= HIDDEN_TAGS_MAX

    /** Display name of [providerId], or the id itself for a provider that is not registered. */
    fun scopeName(providerId: ProviderId): String = scopes.firstOrNull { it.providerId == providerId }?.name ?: providerId
}

/** One-off results shown in a snackbar. */
sealed interface HiddenTagsEvent {
    /** [tag] was deleted; the snackbar offers Undo. */
    data class Deleted(val tag: HiddenTag) : HiddenTagsEvent

    /** "Clear all" removed [count] tags. */
    data class Cleared(val count: Int) : HiddenTagsEvent

    /** A change failed or was refused; nothing else changed. */
    data class Failed(val error: HiddenTagError) : HiddenTagsEvent
}
