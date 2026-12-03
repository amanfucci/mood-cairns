package com.lcdcode.moodcairns.work

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.getSystemService
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.lcdcode.moodcairns.data.assessment.AssessmentRepository
import com.lcdcode.moodcairns.notifications.PromptAlarmReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PromptScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val assessments: AssessmentRepository,
    private val assessmentAlarms: AssessmentAlarmCache,
) {
    private val wm by lazy { WorkManager.getInstance(context) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val assessmentMutex = Mutex()

    /** Refresh upcoming assessment alarms after opening the app or changing schedules. */
    fun scheduleNow() {
        scope.launch { reconcileAssessments() }
    }

    suspend fun reconcileAssessments() = assessmentMutex.withLock {
        val alarmManager = context.getSystemService<AlarmManager>() ?: return@withLock
        val now = assessments.now().toEpochMilli()
        val cached = assessmentAlarms.current()
        val fired = cached.filter { it.fired }.associate { it.id to it.planned }
        val planned = try {
            assessments.reconcile(fired)
        } catch (_: IllegalStateException) {
            // Unlock state can change between the database availability check and the query.
            null
        }
        val handles = if (planned == null) {
            cached
        } else {
            val (old, next) = assessmentAlarms.replace(planned, now)
            val active = next.mapTo(HashSet()) { it.id }
            old.filter { it.id !in active }.forEach { handle ->
                alarmManager.cancel(assessmentIntent(handle))
            }
            next
        }
        handles.filter { !it.fired && it.deadline > now }.forEach { handle ->
            try {
                setWakeAlarm(alarmManager, maxOf(now, handle.planned), assessmentIntent(handle))
            } catch (_: SecurityException) {
                // Permission can change between checking it and the exact alarm call.
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, maxOf(now, handle.planned), assessmentIntent(handle))
            }
        }
    }

    private fun assessmentIntent(handle: AlarmHandle): PendingIntent {
        val intent = Intent(context, PromptAlarmReceiver::class.java).apply {
            action = PromptAlarmReceiver.ACTION_ASSESSMENT
            data = Uri.fromParts("assessment-alarm", handle.id, null)
            putExtra(PromptAlarmReceiver.EXTRA_OCCURRENCE, handle.id)
            putExtra(PromptAlarmReceiver.EXTRA_PLANNED, handle.planned)
        }
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Daily rollover so prompts keep scheduling without needing the app open. */
    fun ensureDailyRolloverScheduled() {
        val request = PeriodicWorkRequestBuilder<DailyScheduleWorker>(1, TimeUnit.DAYS).build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_DAILY,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /**
     * Exact when Android allows it (see [canExact]), otherwise inexact. MissingPermission
     * is suppressed because the exact call only runs when canExact() reports exact alarms
     * are allowed, which then needs no permission; lint cannot see through that check.
     */
    @SuppressLint("MissingPermission")
    private fun setWakeAlarm(alarmMgr: AlarmManager, triggerAtMs: Long, pi: PendingIntent) {
        if (canExact(alarmMgr)) {
            alarmMgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } else {
            alarmMgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    /**
     * The app deliberately declares neither SCHEDULE_EXACT_ALARM nor USE_EXACT_ALARM,
     * so on API 31+ this is false and prompts use inexact setAndAllowWhileIdle alarms,
     * which Android may delay while the device dozes. API 29–30 do not require
     * permission and can use exact alarms.
     */
    private fun canExact(alarmMgr: AlarmManager): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmMgr.canScheduleExactAlarms()
        } else true
    }

    companion object {
        // Keep the existing unique work identity on upgrade.
        private const val UNIQUE_DAILY = "prompt-schedule-daily"
    }
}
