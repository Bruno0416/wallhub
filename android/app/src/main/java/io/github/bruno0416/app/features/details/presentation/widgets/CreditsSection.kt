package io.github.bruno0416.app.features.details.presentation.widgets

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.core.model.Attribution
import io.github.bruno0416.app.core.model.LicenseKind
import io.github.bruno0416.app.core.model.ToneClass
import io.github.bruno0416.app.shared.components.SectionHeader

/** Test tags of the credits block. */
object CreditsTags {
    const val Credits = "detail-credits"
    const val LicenceUnknown = "detail-licence-unknown"
    const val LicenceLink = "detail-licence-link"
    const val CreditLink = "detail-credit-link"
    const val Tones = "detail-tones"
}

/**
 * Per-item provenance published by the source: title, description, author, the full credit line
 * (never shortened: it may name several people and institutions), the licence with its link, a
 * visible "Licence unknown" flag when the source declares none, and the publisher's changes.
 *
 * @param onOpenLink opens the licence page in the browser.
 */
@Composable
fun CreditsSection(attribution: Attribution, onOpenLink: (String) -> Unit, modifier: Modifier = Modifier) {
    val body = MaterialTheme.typography.bodyMedium
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier = modifier.fillMaxWidth().testTag(CreditsTags.Credits)) {
        SectionHeader(text = stringResource(R.string.catalog_credits_title))
        Column(
            modifier = Modifier.padding(horizontal = Dimens.screenMargin),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            attribution.title?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            attribution.description?.takeIf { it.isNotBlank() && it != attribution.title }?.let {
                Text(it, style = body, color = muted)
            }
            val creditUrl = attribution.creditUrl?.takeIf { it.isNotBlank() }
            val credit = attribution.credit?.takeIf { it.isNotBlank() && it != attribution.author }
            attribution.author?.takeIf { it.isNotBlank() }?.let {
                val text = stringResource(R.string.catalog_credit_author, it)
                // The required credit link goes on the credit line, or on the author when there is none.
                if (creditUrl != null && credit == null) {
                    CreditLink(text, creditUrl, onOpenLink)
                } else {
                    Text(text, style = body, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            credit?.let {
                // Full credit line: no maxLines, no ellipsis.
                val text = stringResource(R.string.catalog_credit_line, it)
                if (creditUrl != null) CreditLink(text, creditUrl, onOpenLink) else Text(text, style = body, color = muted)
            }
            if (attribution.author.isNullOrBlank() && attribution.credit.isNullOrBlank()) {
                // The source names no author: say so rather than leave the attribution silently short.
                Text(stringResource(R.string.catalog_credit_author_unstated), style = body, color = muted)
                creditUrl?.let { CreditLink(stringResource(R.string.catalog_credit_link), it, onOpenLink) }
            }
            LicenceLine(attribution, onOpenLink)
            attribution.modifications?.takeIf { it.isNotBlank() }?.let {
                Text(stringResource(R.string.catalog_credit_modifications, it), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
    }
}

@Composable
private fun LicenceLine(attribution: Attribution, onOpenLink: (String) -> Unit) {
    val licence = attribution.license
    if (licence.kind == LicenseKind.Unknown) {
        UnknownLicenceFlag(declared = licence.name.takeIf { it.isNotBlank() })
    } else {
        val declared = licence.name.takeIf { it.isNotBlank() }
        val text = when {
            // The provider's own terms: name them as such, never as a free or open licence.
            licence.kind == LicenseKind.ProviderTerms && declared != null ->
                stringResource(R.string.catalog_licence_provider_terms, declared)
            licence.kind == LicenseKind.ProviderTerms -> stringResource(R.string.catalog_licence_provider_terms_unnamed)
            else -> stringResource(R.string.catalog_credit_licence, declared ?: stringResource(licence.kind.labelRes()))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    licence.url?.takeIf { it.isNotBlank() }?.let { url ->
        val description = stringResource(R.string.catalog_credit_licence_link_cd, licence.name.ifBlank { url })
        TextButton(
            onClick = { onOpenLink(url) },
            modifier = Modifier
                .heightIn(min = Dimens.touchTarget)
                .testTag(CreditsTags.LicenceLink)
                .semantics { contentDescription = description },
        ) {
            Icon(AppIcons.OpenSource.regular, contentDescription = null, modifier = Modifier.size(Dimens.iconSmall))
            Text(stringResource(R.string.catalog_credit_licence_link), modifier = Modifier.padding(start = Dimens.space8))
        }
    }
}

/** A credit line that opens the link the source requires next to it ([Attribution.creditUrl]). */
@Composable
private fun CreditLink(text: String, url: String, onOpenLink: (String) -> Unit) {
    val description = stringResource(R.string.catalog_credit_link_cd, text)
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.touchTarget)
            .clickable(role = Role.Button) { onOpenLink(url) }
            .wrapContentHeight(Alignment.CenterVertically)
            .testTag(CreditsTags.CreditLink)
            .semantics { contentDescription = description },
    )
}

/** Never assumed free: an undeclared licence is flagged in the error colours, with what to do. */
@Composable
private fun UnknownLicenceFlag(declared: String?) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.space4).testTag(CreditsTags.LicenceUnknown),
    ) {
        Row(modifier = Modifier.padding(Dimens.space12), verticalAlignment = Alignment.Top) {
            Icon(
                AppIcons.Warning.regular,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(Dimens.iconSmall),
            )
            Column(Modifier.padding(start = Dimens.space8)) {
                Text(
                    text = stringResource(R.string.catalog_credit_licence_unknown),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                declared?.let {
                    Text(
                        text = stringResource(R.string.catalog_credit_licence, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                Text(
                    text = stringResource(R.string.catalog_credit_licence_unknown_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** Localised tone classes of the image (heuristic visual classes, read-only labels). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TonesSection(tones: List<ToneClass>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().testTag(CreditsTags.Tones)) {
        SectionHeader(text = stringResource(R.string.catalog_tones_title))
        FlowRow(
            modifier = Modifier.padding(horizontal = Dimens.screenMargin),
            horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            tones.forEach { tone ->
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(
                        text = stringResource(tone.labelRes()),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = Dimens.space12, vertical = Dimens.space8),
                    )
                }
            }
        }
    }
}

@StringRes
internal fun LicenseKind.labelRes(): Int = when (this) {
    LicenseKind.PublicDomain -> R.string.catalog_licence_public_domain
    LicenseKind.CcBy -> R.string.catalog_licence_cc_by
    LicenseKind.CcBySa -> R.string.catalog_licence_cc_by_sa
    LicenseKind.Gfdl -> R.string.catalog_licence_gfdl
    LicenseKind.FreeArt -> R.string.catalog_licence_free_art
    LicenseKind.Unknown -> R.string.catalog_credit_licence_unknown
    LicenseKind.ProviderTerms -> R.string.catalog_licence_provider_terms_unnamed
}

@StringRes
internal fun ToneClass.labelRes(): Int = when (this) {
    ToneClass.Amoled -> R.string.catalog_tone_amoled
    ToneClass.Dark -> R.string.catalog_tone_dark
    ToneClass.Light -> R.string.catalog_tone_light
    ToneClass.Vibrant -> R.string.catalog_tone_vibrant
    ToneClass.Pastel -> R.string.catalog_tone_pastel
    ToneClass.Monochrome -> R.string.catalog_tone_monochrome
    ToneClass.Warm -> R.string.catalog_tone_warm
    ToneClass.Cool -> R.string.catalog_tone_cool
    ToneClass.HighContrast -> R.string.catalog_tone_high_contrast
}
