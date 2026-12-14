package io.github.bruno0416.app.app.bootstrap

import android.app.Application

/** Process entry point. Owns the composition root ([AppContainer]) for the whole process. */
class App : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(container.foregroundActivity)
    }
}
