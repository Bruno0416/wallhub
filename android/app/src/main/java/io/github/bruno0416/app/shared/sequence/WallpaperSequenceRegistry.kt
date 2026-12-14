package io.github.bruno0416.app.shared.sequence

/**
 * Live sequences by id, owned by the composition root. Sequences do not survive process death, but
 * the back stack (and the ids in it) does: ids carry a per-process nonce, so a restored id never
 * matches a sequence registered by the new process and the restored detail falls back to
 * [singleWallpaperSequence].
 *
 * Main thread only (navigation and composition); it is not synchronised.
 */
class WallpaperSequenceRegistry {
    private val sequences = mutableMapOf<String, WallpaperSequence>()
    private var counter = 0L
    private val process = java.util.UUID.randomUUID().toString().take(8)

    /** Stores [sequence] and returns its new unique id. */
    fun register(sequence: WallpaperSequence): String {
        val id = "sequence-$process-${++counter}"
        sequences[id] = sequence
        return id
    }

    fun get(id: String): WallpaperSequence? = sequences[id]

    fun unregister(id: String) {
        sequences.remove(id)
    }
}
