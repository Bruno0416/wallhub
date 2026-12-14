package io.github.bruno0416.app.core.providers

import io.github.bruno0416.app.core.model.ProviderId
import io.github.bruno0416.app.core.model.ProviderInfo
import kotlinx.coroutines.flow.StateFlow

/**
 * The provider the user explores (one at a time, ADR-0003). The choice is persisted by the engine
 * and survives restarts. Screens observe [activeId] and react to switches; they never mix the
 * results of two providers.
 */
interface ActiveProviderStore {
    /** Null until the first read finishes. */
    val activeId: StateFlow<ProviderId?>

    /** Every registered provider in registry order, with runtime state (credential present). */
    suspend fun providers(): List<ProviderInfo>

    /** The active provider (the stored choice, else the first registered one). */
    suspend fun active(): ProviderInfo

    /** Makes [id] the active provider and persists it. Unknown ids are ignored. */
    suspend fun select(id: ProviderId)
}
