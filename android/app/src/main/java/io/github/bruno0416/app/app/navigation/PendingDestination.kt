package io.github.bruno0416.app.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens

/**
 * TEMPORARY development placeholder for a destination whose feature is not built yet. It is not
 * product UI: the orchestrator replaces each use in `AppEntries.kt` with the real `XxxRoute`.
 */
@Composable
fun PendingDestination(description: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(Modifier.systemBarsPadding().padding(Dimens.space24), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.nav_pending_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.nav_pending_body, description),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
