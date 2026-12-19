package com.example.finalproject

import android.app.Application
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.util.DailyDigestScheduler
import com.example.finalproject.util.PomodoroTimerManager

class FlowCatchApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        TaskRepository.init(this)
        PomodoroTimerManager.init(this)
        DailyDigestScheduler.rescheduleIfEnabled(this)
    }
}
