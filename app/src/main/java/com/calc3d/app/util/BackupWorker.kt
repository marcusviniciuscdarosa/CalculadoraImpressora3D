package com.calc3d.app.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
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

        fun schedulePeriodic(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "calc3d-backup-daily", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).setConstraints(constraints).build()
            )
        }

        /** Backup logo após uma alteração (agrupado: espera 2 min sem novas mudanças). */
        fun scheduleSoon(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                "calc3d-backup-soon", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<BackupWorker>().setInitialDelay(2, TimeUnit.MINUTES)
                    .setConstraints(constraints).build()
            )
        }
    }
}
