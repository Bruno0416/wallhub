package io.github.bruno0416.app.core.platform

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import io.github.bruno0416.app.core.model.ScreenSpec

/** Physical screen size for the engine's fit-my-screen evaluation. */
interface ScreenSpecProvider {
    /** Portrait-normalised screen in pixels (width <= height), independent of current rotation. */
    fun screenSpec(): ScreenSpec

    /** Display density factor (dp to px), for UI sizing helpers. */
    fun density(): Float
}

class AndroidScreenSpecProvider(context: Context) : ScreenSpecProvider {
    private val app = context.applicationContext
    private val windowManager = app.getSystemService(WindowManager::class.java)

    override fun screenSpec(): ScreenSpec {
        val (w, h) = realSizePx()
        return portrait(w, h)
    }

    override fun density(): Float = app.resources.displayMetrics.density

    @Suppress("DEPRECATION")
    private fun realSizePx(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val metrics = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics.widthPixels to metrics.heightPixels
    }

    companion object {
        /** Pure orientation normalisation (the wallpaper is judged in portrait). */
        fun portrait(widthPx: Int, heightPx: Int): ScreenSpec =
            ScreenSpec(widthPx = minOf(widthPx, heightPx), heightPx = maxOf(widthPx, heightPx))
    }
}
