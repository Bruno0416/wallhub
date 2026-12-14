package io.github.bruno0416.app.shared.colorpicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorMathTest {
    @Test fun primaries() {
        assertEquals(0xFF0000, ColorMath.hsvToRgb(0f, 1f, 1f))
        assertEquals(0x00FF00, ColorMath.hsvToRgb(120f, 1f, 1f))
        assertEquals(0x0000FF, ColorMath.hsvToRgb(240f, 1f, 1f))
        assertEquals(0xFFFF00, ColorMath.hsvToRgb(60f, 1f, 1f))
        assertEquals(0x00FFFF, ColorMath.hsvToRgb(180f, 1f, 1f))
        assertEquals(0xFF00FF, ColorMath.hsvToRgb(300f, 1f, 1f))
    }

    @Test fun whiteBlackGrey() {
        assertEquals(0xFFFFFF, ColorMath.hsvToRgb(123f, 0f, 1f))
        assertEquals(0x000000, ColorMath.hsvToRgb(123f, 1f, 0f))
        assertEquals(0x808080, ColorMath.hsvToRgb(0f, 0f, 0.5f))
        assertEquals(Hsv(0f, 0f, 1f), ColorMath.rgbToHsv(0xFFFFFF))
        assertEquals(Hsv(0f, 0f, 0f), ColorMath.rgbToHsv(0x000000))
        assertEquals(0f, ColorMath.rgbToHsv(0x808080).saturation, 0f)
    }

    @Test fun intermediate() {
        val hsv = ColorMath.rgbToHsv(0xEC679C)
        assertEquals(336.09f, hsv.hue, 0.05f)
        assertEquals(0.5636f, hsv.saturation, 0.001f)
        assertEquals(0.925f, hsv.value, 0.01f)
        assertEquals(0xEC679C, ColorMath.hsvToRgb(hsv))
    }

    @Test fun clampsAndWraps() {
        assertEquals(ColorMath.hsvToRgb(0f, 1f, 1f), ColorMath.hsvToRgb(360f, 2f, 5f))
        assertEquals(ColorMath.hsvToRgb(350f, 0.5f, 0.5f), ColorMath.hsvToRgb(-10f, 0.5f, 0.5f))
        assertEquals(0x000000, ColorMath.hsvToRgb(Float.NaN, Float.NaN, -1f))
        assertEquals(0f, ColorMath.normaliseHue(360f), 0f)
        assertEquals(359f, ColorMath.normaliseHue(-1f), 0f)
    }

    @Test fun roundTripEveryRepresentableColour() {
        // Exhaustive: every 24-bit colour survives rgb -> hsv -> rgb.
        for (r in 0..255) for (g in 0..255) for (b in 0..255) {
            val rgb = ColorMath.rgb(r, g, b)
            val back = ColorMath.hsvToRgb(ColorMath.rgbToHsv(rgb))
            if (back != rgb) throw AssertionError("round trip ${ColorMath.formatHex(rgb)} -> ${ColorMath.formatHex(back)}")
        }
    }

    @Test fun hexFormat() {
        assertEquals("#000000", ColorMath.formatHex(0))
        assertEquals("#FFFFFF", ColorMath.formatHex(0xFFFFFF))
        assertEquals("#0A0B0C", ColorMath.formatHex(0x0A0B0C))
        assertEquals("#EC679C", ColorMath.formatHex(0xFFEC679C.toInt()))
    }

    @Test fun hexParse() {
        assertEquals(0xEC679C, ColorMath.parseHex("#EC679C"))
        assertEquals(0xEC679C, ColorMath.parseHex("ec679c"))
        assertEquals(0xEC679C, ColorMath.parseHex("  #ec679C "))
        assertEquals(0xFFAA00, ColorMath.parseHex("#fa0"))
        assertEquals(0x000000, ColorMath.parseHex("000"))
    }

    @Test fun hexParseInvalid() {
        for (bad in listOf("", "#", "#12", "#12345", "#1234567", "#GGGGGG", "12 34 56", "##123456", "#12345G", "#١٢٣٤٥٦", "red")) {
            assertNull("'$bad'", ColorMath.parseHex(bad))
        }
    }

    @Test fun families() {
        assertEquals(ColourFamily.Black, ColorMath.family(Hsv(10f, 1f, 0.05f)))
        assertEquals(ColourFamily.White, ColorMath.family(Hsv(10f, 0f, 1f)))
        assertEquals(ColourFamily.Grey, ColorMath.family(Hsv(10f, 0f, 0.5f)))
        assertEquals(ColourFamily.Red, ColorMath.family(Hsv(0f, 1f, 1f)))
        assertEquals(ColourFamily.Red, ColorMath.family(Hsv(350f, 1f, 1f)))
        assertEquals(ColourFamily.Green, ColorMath.family(Hsv(120f, 1f, 1f)))
        assertEquals(ColourFamily.Blue, ColorMath.family(Hsv(240f, 1f, 1f)))
    }

    @Test fun geometryDragMapping() {
        val g = WheelGeometry(size = 200f, ringThickness = 20f, gap = 6f)
        // Angle -> hue: 3 o'clock red, 6 o'clock 90, 9 o'clock 180, 12 o'clock 270.
        assertEquals(0f, g.hueAt(190f, 100f), 0.01f)
        assertEquals(90f, g.hueAt(100f, 190f), 0.01f)
        assertEquals(180f, g.hueAt(10f, 100f), 0.01f)
        assertEquals(270f, g.hueAt(100f, 10f), 0.01f)
        // Far outside keeps following the angle.
        assertEquals(90f, g.hueAt(100f, 5000f), 0.01f)

        // Square clamping and axes.
        val left = g.centre - g.squareHalf
        val right = g.centre + g.squareHalf
        assertEquals(0f, g.saturationAt(-100f), 0f)
        assertEquals(1f, g.saturationAt(10_000f), 0f)
        assertEquals(1f, g.valueAt(-100f), 0f)
        assertEquals(0f, g.valueAt(10_000f), 0f)
        assertEquals(0f, g.saturationAt(left), 1e-5f)
        assertEquals(1f, g.saturationAt(right), 1e-5f)
        assertEquals(0.5f, g.valueAt(g.centre), 1e-5f)
    }

    @Test fun geometryRegionsAndPoints() {
        val g = WheelGeometry(size = 200f, ringThickness = 20f, gap = 6f)
        assertEquals(WheelRegion.Square, g.regionAt(100f, 100f))
        assertEquals(WheelRegion.Ring, g.regionAt(95f, 5f))
        assertEquals(WheelRegion.None, g.regionAt(0f, 0f))
        val p = g.huePoint(0f)
        assertEquals(g.centre + g.ringMidRadius, p.x, 1e-3f)
        assertEquals(g.hueAt(p.x, p.y), 0f, 0.01f)
        val sp = g.squarePoint(1f, 1f)
        assertEquals(1f, g.saturationAt(sp.x), 1e-5f)
        assertEquals(1f, g.valueAt(sp.y), 1e-5f)
        // Square fits inside the ring.
        assertEquals(true, kotlin.math.hypot(g.squareHalf, g.squareHalf) < g.innerRadius)
    }
}
