package com.mahamir.mahakey

import android.app.Application
import com.mahamir.mahakey.settings.Prefs
import com.mahamir.mahakey.speech.ModelManager

class MahakeyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        models = ModelManager(this, prefs)
    }

    companion object {
        lateinit var instance: MahakeyApp
            private set
        lateinit var prefs: Prefs
            private set
        lateinit var models: ModelManager
            private set
    }
}
