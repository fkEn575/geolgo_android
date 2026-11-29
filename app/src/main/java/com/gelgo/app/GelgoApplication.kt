package com.gelgo.app

import android.app.Application
import com.gelgo.app.device.Notifications
import com.gelgo.app.infra.AppContainer

class GelgoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContainer.init(this)
        Notifications.createChannels(this)
    }
}
