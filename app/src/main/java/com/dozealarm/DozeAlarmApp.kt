package com.dozealarm

import android.app.Application
import com.dozealarm.alarm.NotificationHelper

class DozeAlarmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
    }
}
