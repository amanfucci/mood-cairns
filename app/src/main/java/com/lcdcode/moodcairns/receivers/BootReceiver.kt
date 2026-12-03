package com.lcdcode.moodcairns.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lcdcode.moodcairns.work.PromptScheduler
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var scheduler: PromptScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            )
        ) return
        val work = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                scheduler.ensureDailyRolloverScheduled()
                scheduler.reconcileAssessments()
            } finally {
                work.finish()
            }
        }
    }
}
