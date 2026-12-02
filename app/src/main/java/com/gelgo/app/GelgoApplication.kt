package com.gelgo.app

import android.app.Application
import com.gelgo.app.device.BlockController
import com.gelgo.app.device.Notifications
import com.gelgo.app.infra.AndroidUsageStatsAdapter
import com.gelgo.app.infra.AppContainer

class GelgoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContainer.init(this)
        // AndroidUsageStatsAdapter.sendBlockCommand → 접근성 홈 복귀 + 오버레이 차단 화면 (기준서 §2-6)
        (AppContainer.usage as? AndroidUsageStatsAdapter)?.blockHandler = { pkg -> BlockController.block(this, pkg) }
        Notifications.createChannels(this)
    }
}
