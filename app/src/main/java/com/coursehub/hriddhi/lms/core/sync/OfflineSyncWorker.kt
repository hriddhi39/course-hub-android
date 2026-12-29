package com.coursehub.hriddhi.lms.core.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.coursehub.hriddhi.lms.core.database.CachedMessageEntity
import com.coursehub.hriddhi.lms.core.database.ChatDao
import com.coursehub.hriddhi.lms.core.database.PendingActionDao
import com.coursehub.hriddhi.lms.core.network.CourseHubApi
import com.coursehub.hriddhi.lms.data.model.ProgressRequest
import com.coursehub.hriddhi.lms.data.model.SaveNoteRequest
import com.coursehub.hriddhi.lms.data.model.SendMessageRequest
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

@HiltWorker
class OfflineSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val pendingActionDao: PendingActionDao,
    private val chatDao: ChatDao,
    private val api: CourseHubApi,
    private val json: Json
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val actions = pendingActionDao.getAllPending()
        if (actions.isEmpty()) return Result.success()

        var anyRetryableFailure = false
        for (action in actions) {
            if (action.retryCount >= MAX_RETRIES) {
                Log.e(
                    TAG,
                    "Dropping pending action after max retries (type=${action.actionType}, id=${action.id}, retries=${action.retryCount})"
                )
                pendingActionDao.delete(action.id)
                continue
            }
            val outcome = runCatching {
                when (action.actionType) {
                    ACTION_SYNC_PROGRESS -> {
                        val req = json.decodeFromString<ProgressRequest>(action.payloadJson)
                        api.syncLessonProgress(req)
                    }
                    ACTION_SAVE_NOTE -> {
                        val req = json.decodeFromString<SaveNoteRequest>(action.payloadJson)
                        api.saveStudentNote(req)
                    }
                    ACTION_SEND_MESSAGE -> {
                        val req = json.decodeFromString<SendMessageRequest>(action.payloadJson)
                        val res = api.sendChatMessage(req)
                        chatDao.deleteMessageById(action.id)
                        val m = res.message
                        chatDao.upsertMessage(
                            CachedMessageEntity(
                                id = m.id,
                                conversationId = m.conversationId,
                                senderId = m.senderId,
                                senderRole = m.senderRole,
                                body = m.body,
                                attachmentPath = m.attachmentPath,
                                signedAttachmentUrl = m.signedAttachmentUrl,
                                deliveryState = "SENT",
                                createdAt = m.createdAt
                            )
                        )
                    }
                }
            }

            if (outcome.isSuccess) {
                pendingActionDao.delete(action.id)
            } else {
                val err = outcome.exceptionOrNull()
                val httpCode = (err as? HttpException)?.code()
                val retryable = isRetryableError(err)
                if (!retryable) {
                    Log.e(
                        TAG,
                        "Dropping non-retryable action (type=${action.actionType}, id=${action.id}, http=$httpCode, err=${err?.javaClass?.simpleName})"
                    )
                    pendingActionDao.delete(action.id)
                } else {
                    val nextRetry = action.retryCount + 1
                    Log.w(
                        TAG,
                        "Retryable offline sync failure (type=${action.actionType}, id=${action.id}, attempt=$nextRetry/$MAX_RETRIES, http=$httpCode, err=${err?.javaClass?.simpleName})"
                    )
                    if (nextRetry >= MAX_RETRIES) {
                        Log.e(
                            TAG,
                            "Exhausted retries for action (type=${action.actionType}, id=${action.id}, http=$httpCode); removing from queue"
                        )
                        pendingActionDao.delete(action.id)
                    } else {
                        pendingActionDao.incrementRetry(action.id)
                        anyRetryableFailure = true
                    }
                }
            }
        }
        return if (anyRetryableFailure) Result.retry() else Result.success()
    }

    private fun isRetryableError(err: Throwable?): Boolean = when (err) {
        is IOException -> true
        is HttpException -> {
            val code = err.code()
            code == 401 || code == 408 || code == 429 || code in 500..599
        }
        is SerializationException -> false
        else -> true
    }

    companion object {
        private const val TAG = "OfflineSyncWorker"
        private const val MAX_RETRIES = 5
        const val ACTION_SYNC_PROGRESS = "SYNC_PROGRESS"
        const val ACTION_SAVE_NOTE = "SAVE_NOTE"
        const val ACTION_SEND_MESSAGE = "SEND_MESSAGE"
        private const val UNIQUE_NAME = "coursehub_offline_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<OfflineSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
