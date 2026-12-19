package com.dozealarm

import android.app.Application
import android.text.format.DateFormat
import com.dozealarm.alarm.NotificationHelper
import com.dozealarm.domain.SleepWindowCalculator

class DozeAlarmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SleepWindowCalculator.hourFormatProvider = { DateFormat.is24HourFormat(this) }
        NotificationHelper.createChannels(this)
    }
}
