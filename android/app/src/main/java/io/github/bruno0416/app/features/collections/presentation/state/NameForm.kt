package io.github.bruno0416.app.features.collections.presentation.state

import io.github.bruno0416.app.core.model.ErrorKind

/** Why the engine refused a collection name. Shown inline in the name dialog. */
enum class NameError { Invalid, AlreadyExists, Failed }

fun ErrorKind.toNameError(): NameError = when (this) {
    ErrorKind.InvalidInput -> NameError.Invalid
    ErrorKind.AlreadyExists -> NameError.AlreadyExists
    else -> NameError.Failed
}

/**
 * State of the create / rename dialog. [targetId] is the collection being renamed, null when
 * creating. The name itself is validated by the engine; [error] carries its verdict.
 */
data class NameForm(
    val targetId: Long? = null,
    val text: String = "",
    val error: NameError? = null,
    val submitting: Boolean = false,
) {
    val isRename: Boolean get() = targetId != null

    val canSubmit: Boolean get() = text.isNotBlank() && !submitting

    fun edited(value: String): NameForm = copy(text = value, error = null)
}
