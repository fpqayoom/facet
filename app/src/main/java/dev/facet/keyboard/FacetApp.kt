package dev.facet.keyboard

import android.app.Application
import dev.facet.keyboard.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class FacetApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin { androidContext(this@FacetApp); modules(appModule) }
    }
}
