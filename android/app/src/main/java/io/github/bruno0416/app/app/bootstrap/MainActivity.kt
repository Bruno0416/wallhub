package io.github.bruno0416.app.app.bootstrap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import io.github.bruno0416.app.core.platform.LocaleController
import io.github.bruno0416.app.core.preferences.toThemeMode
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import coil3.compose.setSingletonImageLoaderFactory
import io.github.bruno0416.app.app.navigation.AppRoot
import io.github.bruno0416.app.app.theme.AppTheme
import io.github.bruno0416.app.core.image.LocalEngineImageLoader

/** Single activity. Hosts the Compose tree; navigation lives in `app/navigation`. */
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(LocaleController.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as App).container
        // Keep the splash until the stored theme is known, so the first frame has the right colours.
        splash.setKeepOnScreenCondition { !container.settingsReady.value }
        splash.setOnExitAnimationListener(SplashExit::play)
        container.startSettingsSync()
        // Apply the stored language once it is known (not before: the default would clear it).
        lifecycleScope.launch {
            combine(container.preferencesRepository.loaded, container.preferencesRepository.preferences) { loaded, prefs ->
                loaded to prefs.locale
            }.filter { (loaded, _) -> loaded }
                .collect { (_, locale) -> container.localeController.apply(this@MainActivity, locale) }
        }
        setContent {
            setSingletonImageLoaderFactory { container.imageLoader }
            val preferences by container.preferencesRepository.preferences.collectAsState()
            AppTheme(
                themeMode = preferences.theme.toThemeMode(),
                useDeviceColors = preferences.dynamicColor,
                amoled = preferences.amoled,
            ) {
                CompositionLocalProvider(LocalEngineImageLoader provides container.imageLoader) {
                    AppRoot(container)
                }
            }
        }
    }
}
