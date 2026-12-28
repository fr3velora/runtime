package id.fr3velora

import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import id.fr3velora.service.PaymentNotificationListener
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val NOTIF_ID_RUNTIME = 4101
private const val NOTIF_ID_BUILD = 4102

private fun createWorkerForegroundInfo(
    ctx: Context,
    notificationId: Int,
    title: String,
    text: String,
): ForegroundInfo {
    NotificationChannels.ensure(ctx, NotificationChannels.BACKGROUND_WORK)
    val notification: Notification = NotificationCompat.Builder(ctx, NotificationChannels.BACKGROUND_WORK)
        .setSmallIcon(R.drawable.ic_notif)
        .setContentTitle(title)
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
        ForegroundInfo(notificationId, notification)
    }
}

class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            if (CloudSync.state.value.initializing) {
                CloudSync.initialize(applicationContext)
            }
            if (CloudSync.state.value.loggedIn) {
                CloudSync.syncNow(applicationContext)
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        } catch (e: Throwable) {
            DiagnosticsLog.error("CloudSyncWorker", "Sinkronisasi latar belakang gagal", e)
            Result.failure()
        }
    }
}

class RuntimeSetupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        runCatching {
            setForeground(
                createWorkerForegroundInfo(
                    applicationContext,
                    NOTIF_ID_RUNTIME,
                    "Menyiapkan runtime Fr3velora",
                    "Mengunduh & memasang komponen Linux…",
                ),
            )
        }
        return try {
            RuntimePayloads.installAllBlocking(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            DiagnosticsLog.error("RuntimeSetupWorker", "Setup runtime gagal (IO)", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        } catch (e: Throwable) {
            DiagnosticsLog.error("RuntimeSetupWorker", "Setup runtime gagal", e)
            Result.failure()
        }
    }
}

class ApkBuildWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val treeRaw = inputData.getString(KEY_TREE_URI)
        val treeUri = treeRaw?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: BuildStateStore.savedTreeUri(applicationContext)

        runCatching {
            setForeground(
                createWorkerForegroundInfo(
                    applicationContext,
                    NOTIF_ID_BUILD,
                    "Build APK",
                    "Menyiapkan pipeline build…",
                ),
            )
        }

        var lastStep = ""
        return try {
            val apk = ApkBuildPipeline.run(applicationContext, treeUri) { state ->
                if (state.step != lastStep) {
                    lastStep = state.step
                    setProgressAsync(
                        workDataOf(
                            KEY_STEP to state.step,
                            KEY_FRACTION to (state.fraction ?: -1f),
                        ),
                    )
                }
            }
            Result.success(workDataOf(KEY_APK_PATH to apk.absolutePath))
        } catch (e: CancellationException) {
            BuildStateStore.markInterrupted(applicationContext, "Build dibatalkan")
            throw e
        } catch (e: IOException) {
            DiagnosticsLog.error("ApkBuildWorker", "Build APK terganggu (IO)", e)
            if (runAttemptCount < 2) {
                BuildStateStore.markInterrupted(
                    applicationContext,
                    "Koneksi terganggu — mencoba ulang otomatis…",
                )
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_ERROR to (e.message ?: e.javaClass.simpleName)))
            }
        } catch (e: Throwable) {
            DiagnosticsLog.error("ApkBuildWorker", "Build APK gagal", e)
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: e.javaClass.simpleName)))
        }
    }

    companion object {
        const val KEY_TREE_URI = "tree_uri"
        const val KEY_STEP = "step"
        const val KEY_FRACTION = "fraction"
        const val KEY_APK_PATH = "apk_path"
        const val KEY_ERROR = "error"
    }
}

class PaymentFlushWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val allFlushed = PaymentNotificationListener.flushPending(applicationContext)
            if (allFlushed) Result.success() else Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        } catch (e: Throwable) {
            DiagnosticsLog.error("PaymentFlushWorker", "Gagal mengirim antrean pembayaran", e)
            Result.failure()
        }
    }
}

object BackgroundWorkScheduler {
    const val CLOUD_SYNC_PERIODIC = "fr3velora_cloud_sync_periodic"
    const val CLOUD_SYNC_NOW = "fr3velora_cloud_sync_now"
    const val RUNTIME_SETUP = "fr3velora_runtime_setup"
    const val APK_BUILD = "fr3velora_apk_build"
    const val PAYMENT_FLUSH = "fr3velora_payment_flush"

    private val networkConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedulePeriodicCloudSync(ctx: Context) {
        val request = PeriodicWorkRequestBuilder<CloudSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(
            CLOUD_SYNC_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun enqueueImmediateCloudSync(ctx: Context) {
        val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
            CLOUD_SYNC_NOW,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun enqueueRuntimeSetup(ctx: Context) {
        val request = OneTimeWorkRequestBuilder<RuntimeSetupWorker>()
            .setConstraints(networkConstraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
            RUNTIME_SETUP,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun enqueueApkBuild(ctx: Context, treeUri: Uri?) {
        val initial = BuildLockState(
            active = true,
            title = "Build APK",
            step = "Menjadwalkan build di latar belakang…",
            fraction = 0.01f,
        )
        BuildStateStore.save(ctx.applicationContext, initial, treeUri)
        val request = OneTimeWorkRequestBuilder<ApkBuildWorker>()
            .setInputData(workDataOf(ApkBuildWorker.KEY_TREE_URI to treeUri?.toString()))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
            APK_BUILD,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun enqueuePaymentFlush(ctx: Context) {
        val request = OneTimeWorkRequestBuilder<PaymentFlushWorker>()
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
            PAYMENT_FLUSH,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun isApkBuildActive(ctx: Context): Boolean {
        val infos = runCatching {
            WorkManager.getInstance(ctx.applicationContext)
                .getWorkInfosForUniqueWork(APK_BUILD)
                .get()
        }.getOrDefault(emptyList())
        return infos.any {
            it.state == WorkInfo.State.ENQUEUED ||
                it.state == WorkInfo.State.RUNNING ||
                it.state == WorkInfo.State.BLOCKED
        }
    }

    fun observeApkBuild(ctx: Context): Flow<WorkInfo?> =
        WorkManager.getInstance(ctx.applicationContext)
            .getWorkInfosForUniqueWorkFlow(APK_BUILD)
            .map { it.firstOrNull() }
}
