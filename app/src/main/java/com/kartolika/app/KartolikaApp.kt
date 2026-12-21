package com.kartolika.app

import android.app.Application
import android.util.Log
import com.kartolika.app.di.ServiceLocator
import com.yandex.mapkit.MapKitFactory

class KartolikaApp : Application() {
    override fun onCreate() {
        super.onCreate()

        // MapKit
        val key = BuildConfig.MAPKIT_API_KEY
        if (key.isEmpty()) {
            Log.e("KartolikaApp", "MAPKIT_API_KEY empty, check keys.properties")
        } else {
            MapKitFactory.setApiKey(key)
        }

        ServiceLocator.init(this)
    }
}