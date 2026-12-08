package com.example.nhom03_nhatkyso

import android.app.Application
import com.example.nhom03_nhatkyso.core.ai.AppCheckInstaller
import com.example.nhom03_nhatkyso.core.reminder.DiaryNotifications
import com.example.nhom03_nhatkyso.core.reminder.DiaryReminderScheduler
import com.example.nhom03_nhatkyso.data.local.LocalUserSettingsRepository
import com.example.nhom03_nhatkyso.feature.user.ai.AiUiConfig

class NhatKySoApplication : Application() {

    val settingsRepository by lazy {
        LocalUserSettingsRepository(this)
    }

    val reminderScheduler by lazy {
        DiaryReminderScheduler(this, settingsRepository)
    }

    val container: AppContainer by lazy {
        AppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()

        AiUiConfig.firebaseAvailable = AppCheckInstaller.install(this)
        DiaryNotifications.createChannel(this)
    }
}
