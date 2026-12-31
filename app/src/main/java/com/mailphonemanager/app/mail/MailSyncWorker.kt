package com.mailphonemanager.app.mail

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
import com.mailphonemanager.app.MpmApplication
import java.util.concurrent.TimeUnit

/**
 * Sincronização periódica (WorkManager). Usa os tokens ainda válidos guardados no Keystore;
 * tokens expirados são renovados silenciosamente na próxima abertura do app em primeiro plano.
 */
class MailSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as MpmApplication).container
        return try {
            container.mailRepository.syncAll(notify = true)
            if (container.twilioRepository.isConfigured()) {
                runCatching { container.twilioRepository.syncMessages(notify = true) }
            }
            Result.success()
        } catch (e: Exception) {
            Result.success()
        }
    }
}

class SyncScheduler(private val context: Context) {
    fun ensurePeriodic() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<MailSyncWorker>(30, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }

    fun syncNow() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<MailSyncWorker>()
            .setConstraints(constraints)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(ONE_TIME_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }

    companion object {
        private const val PERIODIC_NAME = "mpm_mail_periodic"
        private const val ONE_TIME_NAME = "mpm_mail_now"
    }
}
