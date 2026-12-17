package cn.ppps.forwarder.workers

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import cn.ppps.forwarder.database.entity.Rule
import cn.ppps.forwarder.entity.MsgInfo
import cn.ppps.forwarder.entity.setting.ServerchanSetting
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.sender.ServerchanUtils
import com.google.gson.Gson
import java.io.File

/**
 * Server酱 Max 推送失败重试：载荷存文件（避开 WorkManager 10KB input 上限），
 * 由 ServerchanUtils 在失败时按 1/5/15 分钟退避调度，最多重试 3 次。
 */
class MaxRetryWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val retryId = inputData.getString(KEY_RETRY_ID) ?: return Result.failure()
        val attempt = inputData.getInt(KEY_ATTEMPT, 1)
        val file = payloadFile(applicationContext, retryId)
        if (!file.exists()) {
            Log.e(TAG, "retry payload missing: $retryId")
            return Result.failure()
        }
        return try {
            val payload = Gson().fromJson(file.readText(), Payload::class.java)
            val setting = Gson().fromJson(payload.settingJson, ServerchanSetting::class.java)
            val msgInfo = Gson().fromJson(payload.msgInfoJson, MsgInfo::class.java)
            val rule = payload.ruleJson?.let { Gson().fromJson(it, Rule::class.java) }
            ServerchanUtils.sendMsg(setting, msgInfo, rule, payload.senderIndex, payload.logId, payload.msgId, attempt, retryId)
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "retry failed: ${e.message}")
            Result.failure()
        }
    }

    data class Payload(
        val settingJson: String,
        val msgInfoJson: String,
        val ruleJson: String?,
        val senderIndex: Int,
        val logId: Long,
        val msgId: Long,
    )

    companion object {
        private const val TAG = "MaxRetryWorker"
        const val KEY_RETRY_ID = "retry_id"
        const val KEY_ATTEMPT = "attempt"

        fun payloadFile(context: Context, retryId: String): File {
            val dir = File(context.filesDir, "max_retry")
            if (!dir.exists()) dir.mkdirs()
            return File(dir, "$retryId.json")
        }
    }
}
