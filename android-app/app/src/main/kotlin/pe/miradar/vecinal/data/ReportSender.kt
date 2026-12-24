package pe.miradar.vecinal.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import pe.miradar.vecinal.RadarApp
import pe.miradar.vecinal.push.Notifications

sealed interface SendResult {
    data class Sent(val report: Report) : SendResult
    /** Quedó guardado y saldrá solo cuando haya señal. */
    data object Queued : SendResult
}

/** Envía reportes; si no hay señal, los guarda y los manda después. */
class ReportSender(private val context: Context, private val api: RadarApi) {

    suspend fun send(draft: ReportDraft): SendResult = try {
        SendResult.Sent(deliver(draft))
    } catch (_: IOException) {
        enqueue(draft)
        SendResult.Queued
    } catch (error: ApiException) {
        if (!error.isTemporary) throw error
        enqueue(draft)
        SendResult.Queued
    }

    suspend fun deliver(draft: ReportDraft): Report {
        val photo = draft.photoPath?.let(::File)?.takeIf { it.exists() }
        val report = api.createReport(draft, photo?.let { api.uploadPhoto(it) })
        photo?.delete()
        return report
    }

    private fun enqueue(draft: ReportDraft) {
        val request = OneTimeWorkRequestBuilder<PendingReportWorker>()
            .setInputData(workDataOf(PendingReportWorker.DRAFT to AppJson.encodeToString(draft)))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }
}

class PendingReportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val draft = AppJson.decodeFromString<ReportDraft>(inputData.getString(DRAFT) ?: return Result.failure())
        return try {
            (applicationContext as RadarApp).reportSender.deliver(draft)
            Notifications.reportDelivered(applicationContext, draft.template)
            Result.success()
        } catch (_: IOException) {
            Result.retry()
        } catch (error: ApiException) {
            if (error.isTemporary) return Result.retry()
            Notifications.reportRejected(applicationContext, draft.template, error.message.orEmpty())
            Result.failure()
        }
    }

    companion object {
        const val DRAFT = "draft"
    }
}
