package io.github.bruno0416.app.features.settings.presentation.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.AppIcons
import io.github.bruno0416.app.app.theme.Dimens

const val PrivacyPolicyTag = "privacy-policy"

/** A section of the bundled policy: a title, paragraphs and bullet points (string resources). */
private data class PolicySection(
    @param:StringRes val title: Int,
    val paragraphs: List<Int> = emptyList(),
    val bullets: List<Int> = emptyList(),
)

/**
 * The privacy policy, bundled as localized text so it reads offline. Every statement follows the
 * app's current behaviour; the reviewed copy is `docs/legal/privacy-policy.md`.
 */
private val PolicySections = listOf(
    PolicySection(R.string.privacy_overview_title, paragraphs = listOf(R.string.privacy_overview)),
    PolicySection(
        R.string.privacy_sent_title,
        bullets = listOf(
            R.string.privacy_sent_requests,
            R.string.privacy_sent_hidden_tags,
            R.string.privacy_sent_images,
            R.string.privacy_sent_key,
            R.string.privacy_sent_ip,
            R.string.privacy_sent_links,
        ),
    ),
    PolicySection(
        R.string.privacy_kept_title,
        bullets = listOf(R.string.privacy_kept_library, R.string.privacy_kept_history, R.string.privacy_kept_tags, R.string.privacy_kept_cache),
    ),
    PolicySection(R.string.privacy_keys_title, paragraphs = listOf(R.string.privacy_keys)),
    PolicySection(R.string.privacy_downloads_title, paragraphs = listOf(R.string.privacy_downloads)),
    PolicySection(R.string.privacy_backup_title, paragraphs = listOf(R.string.privacy_backup)),
    PolicySection(R.string.privacy_control_title, paragraphs = listOf(R.string.privacy_control)),
    PolicySection(R.string.privacy_contact_title, paragraphs = listOf(R.string.privacy_contact)),
)

/** Full-screen reading page of the privacy policy. Back returns to About. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyRoute(
    productName: String,
    versionName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.privacy_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back.regular, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .testTag(PrivacyPolicyTag),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                // Comfortable line length on wide screens and in landscape.
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.screenMargin)
                    .padding(bottom = padding.calculateBottomPadding() + Dimens.space32),
                verticalArrangement = Arrangement.spacedBy(Dimens.space8),
            ) {
                Text(
                    text = stringResource(R.string.privacy_heading, productName),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Body(stringResource(R.string.privacy_applies, productName, versionName))
                PolicySections.forEach { section ->
                    Text(
                        text = stringResource(section.title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = Dimens.space16).semantics { heading() },
                    )
                    section.paragraphs.forEach { Body(stringResource(it, productName)) }
                    section.bullets.forEach { Bullet(stringResource(it, productName)) }
                }
            }
        }
    }
}

@Composable
private fun Body(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        Text("•", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        Body(text)
    }
}
