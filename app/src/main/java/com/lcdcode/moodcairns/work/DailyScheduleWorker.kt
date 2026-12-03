package com.lcdcode.moodcairns.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Refreshes scheduled assessment alarms while the app is in the background. */
@HiltWorker
class DailyScheduleWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val promptScheduler: PromptScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        promptScheduler.reconcileAssessments()
        return Result.success()
    }
}
