package com.kartolika.app

import android.app.Application
import android.util.Log
import com.yandex.mapkit.MapKitFactory

class KartolikaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val key = BuildConfig.MAPKIT_API_KEY
        if (key.isEmpty()) {
            Log.e("KartolikaApp", "MAPKIT_API_KEY empty, check keys.properties")
        } else {
            MapKitFactory.setApiKey(key)
        }
    }
}