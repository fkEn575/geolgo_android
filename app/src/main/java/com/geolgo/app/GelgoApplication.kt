package com.geolgo.app

import android.app.Application
import com.geolgo.app.device.BlockController
import com.geolgo.app.device.Notifications
import com.geolgo.app.infra.AndroidUsageStatsAdapter
import com.geolgo.app.infra.AppContainer

class GelgoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContainer.init(this)
        // AndroidUsageStatsAdapter.sendBlockCommand → 접근성 홈 복귀 + 오버레이 차단 화면 (기준서 §2-6)
        (AppContainer.usage as? AndroidUsageStatsAdapter)?.blockHandler = { pkg -> BlockController.block(this, pkg) }
        Notifications.createChannels(this)
    }
}
