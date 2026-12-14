@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.bruno0416.app.shared.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.graphics.shapes.RoundedPolygon
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.ThemeMode
import io.github.bruno0416.fluent.icons.IconPair

/** User-facing category of a failed load; decides the icon and the default copy. */
enum class ErrorUiKind(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
) {
    Offline(R.string.common_error_offline_title, R.string.common_error_offline_body),
    RateLimited(R.string.common_error_rate_limited_title, R.string.common_error_rate_limited_body),
    AuthRequired(R.string.common_error_auth_required_title, R.string.common_error_auth_required_body),
    Generic(R.string.common_error_generic_title, R.string.common_error_generic_body),
    NotFound(R.string.common_error_not_found_title, R.string.common_error_not_found_body),
}

internal fun ErrorUiKind.icon(): IconPair = when (this) {
    ErrorUiKind.Offline -> AppIcons.Offline
    ErrorUiKind.RateLimited -> AppIcons.Clock
    ErrorUiKind.AuthRequired -> AppIcons.Lock
    ErrorUiKind.Generic -> AppIcons.Error
    ErrorUiKind.NotFound -> AppIcons.Search
}

/** Theme container role behind a [StateArt]; the glyph uses the matching "on" colour. */
enum class StateArtTone { Primary, Secondary, Tertiary }

/**
 * Decorative Material 3 Expressive shape behind the glyph of an empty or error state. One family
 * of soft, scalloped shapes; each library section has its own so the three tabs stay distinct.
 */
enum class StateArt(internal val polygon: () -> RoundedPolygon, val tone: StateArtTone) {
    Favourites({ MaterialShapes.Cookie9Sided }, StateArtTone.Primary),
    Collections({ MaterialShapes.Clover4Leaf }, StateArtTone.Tertiary),
    Downloads({ MaterialShapes.Cookie7Sided }, StateArtTone.Secondary),
    NoResults({ MaterialShapes.SoftBurst }, StateArtTone.Secondary),
    Neutral({ MaterialShapes.Cookie6Sided }, StateArtTone.Secondary),
    Error({ MaterialShapes.Cookie12Sided }, StateArtTone.Secondary),
}

@Composable
private fun StateArtTone.colors(): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return when (this) {
        StateArtTone.Primary -> scheme.primaryContainer to scheme.onPrimaryContainer
        StateArtTone.Secondary -> scheme.secondaryContainer to scheme.onSecondaryContainer
        StateArtTone.Tertiary -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    }
}

/**
 * The glyph of a state on its expressive shape, drawn as vector geometry. Filled-first: the glyph
 * sits in a tonal container, so it uses the filled side of [icon]. Purely decorative: it adds no
 * semantics, the state's title and body carry the meaning.
 */
@Composable
fun StateArtwork(icon: IconPair, art: StateArt, modifier: Modifier = Modifier) {
    val (container, content) = art.tone.colors()
    Box(
        modifier = modifier
            .size(Dimens.stateArt)
            .background(color = container, shape = art.polygon().toShape()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon.filled,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(Dimens.iconState),
        )
    }
}

/**
 * Centered empty state: [StateArtwork], title, body and an optional action. [scrollable] lets the
 * content scroll when it does not fit (small screens, large text); pass false inside a vertically
 * scrolling parent (a lazy list item) or where vertical drags belong to the parent (the viewer).
 */
@Composable
fun EmptyState(
    icon: IconPair,
    title: String,
    modifier: Modifier = Modifier,
    art: StateArt = StateArt.Neutral,
    body: String? = null,
    scrollable: Boolean = true,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = Dimens.space32, vertical = Dimens.space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        StateArtwork(icon = icon, art = art)
        Spacer(Modifier.height(Dimens.space24))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (body != null) {
            Spacer(Modifier.height(Dimens.space8))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(Dimens.space24))
            action()
        }
    }
}

/**
 * Error with the default copy for its [kind]. [onRetry] shows the Retry button (pass null when
 * retrying cannot help, for example [ErrorUiKind.AuthRequired]); [action] adds a different
 * action below, such as "Open provider settings". [title] and [message] override the defaults;
 * [scrollable] as in [EmptyState].
 */
@Composable
fun ErrorState(
    kind: ErrorUiKind,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    title: String? = null,
    message: String? = null,
    scrollable: Boolean = true,
    action: (@Composable () -> Unit)? = null,
) {
    EmptyState(
        icon = kind.icon(),
        art = StateArt.Error,
        title = title ?: stringResource(kind.titleRes),
        body = message ?: stringResource(kind.bodyRes),
        modifier = modifier,
        scrollable = scrollable,
        action = if (onRetry == null && action == null) {
            null
        } else {
            {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                    if (onRetry != null) {
                        Button(onClick = onRetry) { Text(stringResource(R.string.common_retry)) }
                    }
                    action?.invoke()
                }
            }
        },
    )
}

@Preview(name = "States light", showBackground = true)
@Composable
private fun StatesPreviewLight() = StatesPreview(ThemeMode.Light)

@Preview(name = "States dark", showBackground = true)
@Composable
private fun StatesPreviewDark() = StatesPreview(ThemeMode.Dark)

@Composable
private fun StatesPreview(mode: ThemeMode) {
    AppTheme(themeMode = mode) {
        Surface {
            Column {
                EmptyState(
                    icon = AppIcons.Favourite,
                    art = StateArt.Favourites,
                    title = "No favourites yet",
                    body = "Tap the heart on a wallpaper to keep it here.",
                    scrollable = false,
                )
                ErrorState(kind = ErrorUiKind.Offline, onRetry = {})
            }
        }
    }
}
