package com.example

import android.app.Application
import com.example.core.camera.WifiCameraManager
import com.example.core.network.DeviceTelemetryManager
import com.example.core.p2p.WifiDirectManager
import com.example.core.transfer.OnlineTransferEngine
import com.example.core.transfer.TransferEngine
import com.example.data.local.TransferDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.CloudTransferRepository
import com.example.data.repository.TransferHistoryRepository
import com.example.service.TransferNotificationHelper

class KilatDropApplication : Application() {

    lateinit var database: TransferDatabase
        private set

    lateinit var historyRepository: TransferHistoryRepository
        private set

    lateinit var cloudRepository: CloudTransferRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var deviceTelemetryManager: DeviceTelemetryManager
        private set

    lateinit var wifiDirectManager: WifiDirectManager
        private set

    lateinit var transferEngine: TransferEngine
        private set

    lateinit var onlineTransferEngine: OnlineTransferEngine
        private set

    lateinit var sharedVaultManager: com.example.core.vault.SharedVaultManager
        private set

    lateinit var wifiCameraManager: WifiCameraManager
        private set

    override fun onCreate() {
        super.onCreate()
        TransferNotificationHelper.ensureChannels(this)
        database = TransferDatabase.getInstance(this)
        historyRepository = TransferHistoryRepository(database.transferDao())
        cloudRepository = CloudTransferRepository(database.cloudDao())
        settingsRepository = SettingsRepository(this)
        deviceTelemetryManager = DeviceTelemetryManager(this)
        wifiDirectManager = WifiDirectManager(this)
        transferEngine = TransferEngine(this, historyRepository)
        onlineTransferEngine = OnlineTransferEngine(this, historyRepository, cloudRepository)
        sharedVaultManager = com.example.core.vault.SharedVaultManager(
            context = this,
            historyRepository = historyRepository,
            deviceTelemetryManager = deviceTelemetryManager
        )
        wifiCameraManager = WifiCameraManager(this, historyRepository)
    }
}
