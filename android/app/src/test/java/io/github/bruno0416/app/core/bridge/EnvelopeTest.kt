package io.github.bruno0416.app.core.bridge

import io.github.bruno0416.app.core.model.CoreInfo
import io.github.bruno0416.app.core.model.ErrorKind
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class EnvelopeTest {
    @Test
    fun decodesOkValue() {
        val info = Envelope.decode(
            """{"ok":{"schema_version":3,"interrupted_downloads":1}}""",
            CoreInfo.serializer(),
        )
        assertEquals(CoreInfo(3, 1), info)
    }

    @Test
    fun okNullDecodesToNullableAndUnit() {
        assertNull(Envelope.decode("""{"ok":null}""", Int.serializer().nullable))
        Envelope.decode("""{"ok":null}""", JsonElement.serializer())
        assertEquals(listOf(1, 2), Envelope.decode("""{"ok":[1,2]}""", ListSerializer(Int.serializer())))
    }

    @Test
    fun mapsErrorKindAndRetryHint() {
        val e = assertThrows(BridgeException::class.java) {
            Envelope.decode("""{"err":{"kind":"RateLimited","retry_after_ms":5000}}""", Int.serializer())
        }
        assertEquals(ErrorKind.RateLimited, e.kind)
        assertEquals(5000L, e.retryAfterMs)
    }

    @Test
    fun everyErrorKindRoundTrips() {
        for (kind in ErrorKind.entries) {
            val e = assertThrows(BridgeException::class.java) {
                Envelope.decode("""{"err":{"kind":"${kind.name}","retry_after_ms":null}}""", Int.serializer())
            }
            assertEquals(kind, e.kind)
            assertNull(e.retryAfterMs)
        }
    }

    @Test
    fun unknownKindAndGarbageBecomeUnexpected() {
        for (raw in listOf("""{"err":{"kind":"Brand New","retry_after_ms":null}}""", "not json", "[]", "{}")) {
            val e = assertThrows(BridgeException::class.java) { Envelope.decode(raw, Int.serializer()) }
            assertEquals(raw, ErrorKind.Unexpected, e.kind)
        }
    }

    @Test
    fun wrongShapeOfOkIsInvalidResponse() {
        val e = assertThrows(BridgeException::class.java) {
            Envelope.decode("""{"ok":"text"}""", Int.serializer())
        }
        assertEquals(ErrorKind.InvalidResponse, e.kind)
    }
}
