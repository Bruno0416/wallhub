package io.github.bruno0416.app.features.settings.presentation.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bruno0416.app.R
import io.github.bruno0416.app.app.theme.Dimens
import io.github.bruno0416.app.app.theme.Radii
import io.github.bruno0416.app.core.model.ErrorKind
import io.github.bruno0416.app.core.model.QuotaPolicy
import io.github.bruno0416.app.core.model.QuotaStatus

/**
 * Request budget of a provider: what the provider declares plus the last observed remainder. The
 * "Check usage" action costs one request, which the panel says. Generic: driven by capabilities.
 */
@Composable
fun QuotaPanel(
    policy: QuotaPolicy?,
    quota: QuotaStatus?,
    checking: Boolean,
    error: ErrorKind?,
    canCheck: Boolean,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(Radii.xl),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Dimens.space16), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            Text(
                stringResource(R.string.provider_quota_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            val lines = quotaLines(policy, quota)
            if (lines.isEmpty()) {
                Text(stringResource(R.string.provider_quota_unknown), style = MaterialTheme.typography.bodySmall)
            }
            lines.forEach { line ->
                Text(quotaLineText(line), style = MaterialTheme.typography.bodySmall)
            }
            if (error != null) {
                Text(
                    stringResource(if (error == ErrorKind.InvalidApiKey) R.string.provider_quota_rejected else R.string.provider_quota_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (canCheck) {
                Text(
                    stringResource(R.string.provider_quota_cost),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = Dimens.space8)) {
                    FilledTonalButton(
                        onClick = onCheck,
                        enabled = !checking,
                        modifier = Modifier.heightIn(min = Dimens.touchTarget),
                    ) {
                        if (checking) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(stringResource(R.string.provider_quota_checking), modifier = Modifier.padding(start = Dimens.space8))
                        } else {
                            Text(stringResource(R.string.provider_quota_check))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun quotaLineText(line: QuotaLine): String = when (line) {
    is QuotaLine.Day -> if (line.limit != null) stringResource(R.string.provider_quota_day, line.remaining, line.limit) else stringResource(R.string.provider_quota_day_left, line.remaining)
    is QuotaLine.Minute -> if (line.limit != null) stringResource(R.string.provider_quota_minute, line.remaining, line.limit) else stringResource(R.string.provider_quota_minute_left, line.remaining)
    is QuotaLine.Limits -> if (line.perDay != null) stringResource(R.string.provider_quota_limits_day, line.perMinute, line.perDay) else stringResource(R.string.provider_quota_limits, line.perMinute)
    is QuotaLine.Pages -> stringResource(R.string.provider_quota_pages, line.max)
    is QuotaLine.Tier -> stringResource(R.string.provider_quota_tier, line.name)
}

/** One displayable fact about a provider's budget. */
sealed interface QuotaLine {
    data class Day(val remaining: Int, val limit: Int?) : QuotaLine
    data class Minute(val remaining: Int, val limit: Int?) : QuotaLine
    data class Limits(val perMinute: Int, val perDay: Int?) : QuotaLine
    data class Pages(val max: Int) : QuotaLine
    data class Tier(val name: String) : QuotaLine
}

/**
 * Facts to show, in order. Observed remainders win; the declared policy is listed only while
 * nothing has been observed. Empty means "not checked yet".
 */
fun quotaLines(policy: QuotaPolicy?, quota: QuotaStatus?): List<QuotaLine> = buildList {
    quota?.dayRemaining?.let { add(QuotaLine.Day(it, quota.dayLimit)) }
    quota?.minuteRemaining?.let { add(QuotaLine.Minute(it, quota.minuteLimit)) }
    if (quota?.dayRemaining == null && quota?.minuteRemaining == null && policy != null) {
        add(QuotaLine.Limits(policy.perMinute, policy.perDay))
    }
    quota?.maxPage?.let { add(QuotaLine.Pages(it)) }
    quota?.tier?.takeIf { it.isNotBlank() }?.let { add(QuotaLine.Tier(it)) }
}
