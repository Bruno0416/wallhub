package io.github.bruno0416.app.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A palette kept by the user, reusable in compatible colour searches. */
@Serializable
data class SavedPalette(
    val id: Long,
    val name: String,
    /** 1 to [MAX_PALETTE_COLORS] colours, `0xRRGGBB`. */
    val colors: List<Int>,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long,
)
