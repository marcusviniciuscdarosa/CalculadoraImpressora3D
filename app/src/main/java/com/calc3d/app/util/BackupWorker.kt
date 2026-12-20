package com.calc3d.app.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.calc3d.app.data.Repository
import java.util.concurrent.TimeUnit

/** Grava o backup JSON no arquivo escolhido no Google Drive. */
class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val repo = Repository(applicationContext)
        val s = repo.settings.current()
        if (!s.autoBackup || s.backupUri.isBlank()) return Result.success()
        return if (repo.autoBackupNow().isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        const val HOUR = 2   // 02:00

        /** Minutos até a próxima 02:00. */
        fun delayToNextRun(now: java.util.Calendar = java.util.Calendar.getInstance()): Long {
            val next = (now.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.HOUR_OF_DAY, HOUR); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                if (!after(now)) add(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            return (next.timeInMillis - now.timeInMillis) / 60000
        }

        /**
         * Backup diário às 02:00, quando houver internet. Reagendado a cada abertura do app para
         * manter o horário (o Android pode atrasar alguns minutos para economizar bateria).
         */
        fun schedulePeriodic(ctx: Context) {
            WorkManager.getInstance(ctx).cancelUniqueWork("calc3d-backup-soon")
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "calc3d-backup-daily", ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                    .setInitialDelay(delayToNextRun(), TimeUnit.MINUTES)
                    .setConstraints(constraints).build()
            )
        }
    }
}
