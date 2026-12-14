package io.github.bruno0416.app.app.bootstrap

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.animation.PathInterpolator
import androidx.core.splashscreen.SplashScreenViewProvider

/**
 * Hand-over from the launch fan to the first Compose frame: the window fades out over [DURATION_MS] while the
 * mark fades a little faster and grows by [ICON_GROWTH], revealing the content that is already drawn below.
 *
 * A [ValueAnimator] follows the system animator scale, so "remove animations" ends it at once. The splash is
 * removed on end and on cancel, so the app is never left behind a stale splash.
 */
internal object SplashExit {
    const val DURATION_MS = 200L
    private const val ICON_GROWTH = 0.04f
    private const val ICON_FADE_SHARE = 0.75f
    private val easing = PathInterpolator(0.3f, 0f, 1f, 1f)

    // Start on the next frame: the content below has then drawn at least once, so even an instant exit
    // (animations removed) never shows the bare window between the mark and the first screen.
    fun play(provider: SplashScreenViewProvider) {
        provider.view.postOnAnimation { fade(provider) }
    }

    private fun fade(provider: SplashScreenViewProvider) {
        val window = provider.view
        val icon = provider.iconView
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DURATION_MS
            interpolator = easing
            addUpdateListener {
                val t = it.animatedValue as Float
                window.alpha = 1f - t
                icon.alpha = (1f - t / ICON_FADE_SHARE).coerceAtLeast(0f)
                val scale = 1f + ICON_GROWTH * t
                icon.scaleX = scale
                icon.scaleY = scale
            }
            addListener(object : AnimatorListenerAdapter() {
                private var removed = false
                private fun remove() { if (!removed) { removed = true; provider.remove() } }
                override fun onAnimationEnd(animation: Animator) = remove()
                override fun onAnimationCancel(animation: Animator) = remove()
            })
            start()
        }
    }
}
