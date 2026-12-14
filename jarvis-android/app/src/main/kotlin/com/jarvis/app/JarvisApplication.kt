package com.jarvis.app

import android.app.Application
import com.google.android.filament.Filament

class JarvisApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Filament.init()
    }
}
