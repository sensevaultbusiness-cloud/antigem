package ai.antigem.data.engineering.runner

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/**
 * The bounded P13 recovery: ONE non-periodic WorkManager job at app start that restores the run notification when a
 * live run survived process death. There is no periodic schedule, no self-rescheduling and no expedited quota
 * pressure — if the system defers it, the notification simply returns with the next user-initiated run action
 * (quota honesty, spec §55/§93). The unique name + KEEP means at most one pending instance ever exists.
 */
class RunReconcileWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        RunForegroundService.ensure(applicationContext)
        return Result.success()
    }

    companion object {
        private const val TAG = "RunReconcileWorker"
        private const val UNIQUE_NAME = "engineering_run_reconcile"

        /** One-shot at app start; a duplicate request (process restart) keeps the existing one — never a loop. */
        fun scheduleOnce(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_NAME,
                    ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequestBuilder<RunReconcileWorker>().build()
                )
            }.onFailure { Log.w(TAG, "reconcile scheduling failed (quota/policy): ${it.message}") }
        }
    }
}
