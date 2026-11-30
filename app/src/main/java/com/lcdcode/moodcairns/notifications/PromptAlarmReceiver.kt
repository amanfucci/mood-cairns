package com.lcdcode.moodcairns.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lcdcode.moodcairns.MainActivity
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.settings.withAppLocale
import com.lcdcode.moodcairns.work.AssessmentAlarmCache
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class PromptAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var assessmentAlarms: AssessmentAlarmCache

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_ASSESSMENT) {
            val id = intent.getStringExtra(EXTRA_OCCURRENCE) ?: return
            val planned = intent.getLongExtra(EXTRA_PLANNED, Long.MIN_VALUE)
            val work = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    if (assessmentAlarms.claim(id, planned, System.currentTimeMillis())) {
                        showAssessment(context, id)
                    }
                } finally {
                    work.finish()
                }
            }
            return
        }
        val slot = intent.getStringExtra(EXTRA_SLOT) ?: return
        val windowId = intent.getLongExtra(EXTRA_WINDOW_ID, -1L)
        val localized = context.withAppLocale()
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_SLOT, slot)
            putExtra(EXTRA_WINDOW_ID, windowId)
            putExtra(EXTRA_FROM_NOTIFICATION, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            windowId.toInt(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, NotificationChannels.PROMPTS)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle(localized.getString(R.string.notif_prompt_default_title))
            .setContentText(localized.getString(R.string.notif_prompt_text))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val id = (windowId.takeIf { it >= 0 } ?: System.currentTimeMillis()).toInt()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS revoked; nothing to do.
        }
    }

    private fun showAssessment(context: Context, id: String) {
        val localized = context.withAppLocale()
        val open = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_ASSESSMENT
            data = Uri.fromParts("assessment", id, null)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val link = PendingIntent.getActivity(
            context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, NotificationChannels.PROMPTS)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle(localized.getString(R.string.assessment_notification_title))
            .setContentText(localized.getString(R.string.assessment_notification_body))
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .setContentIntent(link)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, 1, notification)
        } catch (_: SecurityException) {
            // Android notification permission may be disabled or revoked at any time.
        }
    }

    companion object {
        const val ACTION_ASSESSMENT = "com.lcdcode.moodcairns.action.ASSESSMENT_ALARM"
        const val ACTION_OPEN_ASSESSMENT = "com.lcdcode.moodcairns.action.OPEN_ASSESSMENT"
        const val EXTRA_OCCURRENCE = "occurrence"
        const val EXTRA_PLANNED = "planned"
        const val ACTION_FIRE = "com.lcdcode.moodcairns.action.FIRE_PROMPT"

        const val EXTRA_SLOT = "com.lcdcode.moodcairns.extra.SLOT"
        const val EXTRA_WINDOW_ID = "com.lcdcode.moodcairns.extra.WINDOW_ID"
        const val EXTRA_LABEL = "com.lcdcode.moodcairns.extra.LABEL"
        const val EXTRA_FROM_NOTIFICATION = "com.lcdcode.moodcairns.extra.FROM_NOTIFICATION"
    }
}
