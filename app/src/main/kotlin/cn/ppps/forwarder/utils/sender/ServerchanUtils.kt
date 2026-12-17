package cn.ppps.forwarder.utils.sender

import android.text.TextUtils
import cn.ppps.forwarder.database.entity.Rule
import cn.ppps.forwarder.entity.MsgInfo
import cn.ppps.forwarder.entity.result.ServerchanResult
import cn.ppps.forwarder.entity.setting.ServerchanSetting
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.SendUtils
import cn.ppps.forwarder.utils.SettingUtils
import cn.ppps.forwarder.utils.interceptor.LoggingInterceptor
import cn.ppps.forwarder.workers.MaxRetryWorker
import com.xuexiang.xutil.XUtil
import java.util.UUID
import java.util.concurrent.TimeUnit
import com.google.gson.Gson
import com.xuexiang.xhttp2.XHttp
import com.xuexiang.xhttp2.callback.SimpleCallBack
import com.xuexiang.xhttp2.exception.ApiException

class ServerchanUtils {
    companion object {

        private val TAG: String = ServerchanUtils::class.java.simpleName

        fun sendMsg(
            setting: ServerchanSetting,
            msgInfo: MsgInfo,
            rule: Rule? = null,
            senderIndex: Int = 0,
            logId: Long = 0L,
            msgId: Long = 0L,
            retryAttempt: Int = 0,
            retryId: String? = null
        ) {
            val title: String = if (rule != null) {
                msgInfo.getTitleForSend(setting.titleTemplate, rule.regexReplace, rule.title)
            } else {
                msgInfo.getTitleForSend(setting.titleTemplate)
            }
            val content: String = if (rule != null) {
                msgInfo.getContentForSend(rule.smsTemplate, rule.regexReplace, rule.title)
            } else {
                msgInfo.getContentForSend(SettingUtils.smsTemplate)
            }

            // 精简版仅支持 Server酱 Max：SendKey 形如 scx-<uid>-<密钥>，走专属域名 /v1/send
            val maxMatch = Regex("^scx-(\\d+)-").find(setting.sendKey)
            if (maxMatch == null) {
                val err = "仅支持 Server酱 Max SendKey（scx- 开头）"
                Log.e(TAG, err)
                SendUtils.updateLogs(logId, 0, err)
                SendUtils.senderLogic(0, msgInfo, rule, senderIndex, msgId)
                return
            }
            val requestUrl = "https://${maxMatch.groups[1]?.value}.max.ft07.com/v1/send"
            Log.i(TAG, "requestUrl:$requestUrl")

            val body = mutableMapOf<String, Any>("title" to title, "desp" to content)
            if (!TextUtils.isEmpty(setting.tags)) {
                body["tags"] = setting.tags.split("|").map { it.trim() }.filter { it.isNotEmpty() }
            }
            val request = XHttp.post(requestUrl)
                .headers("Authorization", "Bearer ${setting.sendKey}")
                .upJson(Gson().toJson(body))

            request.keepJson(true)
                .retryCount(SettingUtils.requestRetryTimes) //超时重试的次数
                .retryDelay(SettingUtils.requestDelayTime * 1000) //超时重试的延迟时间
                .retryIncreaseDelay(SettingUtils.requestDelayTime * 1000) //超时重试叠加延时
                .timeStamp(false) //Max 接口不追加时间戳，避免专属域名校验异常
                .addInterceptor(LoggingInterceptor(logId)) //增加一个log拦截器, 记录请求日志
                .execute(object : SimpleCallBack<String>() {

                    override fun onError(e: ApiException) {
                        Log.e(TAG, e.detailMessage)
                        handleFailure(setting, msgInfo, rule, senderIndex, logId, msgId, retryAttempt, retryId, e.displayMessage)
                    }

                    override fun onSuccess(response: String) {
                        Log.i(TAG, response)
                        val resp = Gson().fromJson(response, ServerchanResult::class.java)
                        if (!resp?.pushid.isNullOrEmpty()) {
                            clearRetryPayload(retryId)
                            SendUtils.updateLogs(logId, 2, response)
                            SendUtils.senderLogic(2, msgInfo, rule, senderIndex, msgId)
                        } else {
                            handleFailure(setting, msgInfo, rule, senderIndex, logId, msgId, retryAttempt, retryId, response)
                        }
                    }

                })

        }

        //推送失败：1/5/15 分钟退避重试共 3 次，期间日志保持处理中；最终失败才记失败并走通道逻辑
        private fun handleFailure(
            setting: ServerchanSetting,
            msgInfo: MsgInfo,
            rule: Rule?,
            senderIndex: Int,
            logId: Long,
            msgId: Long,
            retryAttempt: Int,
            retryId: String?,
            error: String
        ) {
            if (retryAttempt < RETRY_DELAYS_MIN.size) {
                val id = retryId ?: UUID.randomUUID().toString()
                try {
                    val payload = MaxRetryWorker.Payload(
                        Gson().toJson(setting), Gson().toJson(msgInfo),
                        rule?.let { Gson().toJson(it) }, senderIndex, logId, msgId
                    )
                    MaxRetryWorker.payloadFile(XUtil.getContext(), id).writeText(Gson().toJson(payload))
                    val delayMin = RETRY_DELAYS_MIN[retryAttempt]
                    val request = OneTimeWorkRequestBuilder<MaxRetryWorker>()
                        .setInitialDelay(delayMin, TimeUnit.MINUTES)
                        .setInputData(workDataOf(MaxRetryWorker.KEY_RETRY_ID to id, MaxRetryWorker.KEY_ATTEMPT to retryAttempt + 1))
                        .build()
                    WorkManager.getInstance(XUtil.getContext()).enqueue(request)
                    Log.e(TAG, "push failed, retry ${retryAttempt + 1}/${RETRY_DELAYS_MIN.size} in ${delayMin}min: $error")
                    if (logId > 0) SendUtils.updateLogs(logId, 1, "推送失败，${delayMin}分钟后重试(${retryAttempt + 1}/${RETRY_DELAYS_MIN.size})：$error")
                    return
                } catch (e: Exception) {
                    Log.e(TAG, "schedule retry failed: ${e.message}")
                }
            }
            clearRetryPayload(retryId)
            SendUtils.updateLogs(logId, 0, error)
            SendUtils.senderLogic(0, msgInfo, rule, senderIndex, msgId)
        }

        private fun clearRetryPayload(retryId: String?) {
            if (retryId.isNullOrEmpty()) return
            try {
                MaxRetryWorker.payloadFile(XUtil.getContext(), retryId).delete()
            } catch (e: Exception) {
                Log.e(TAG, "clear retry payload failed: ${e.message}")
            }
        }

        private val RETRY_DELAYS_MIN = longArrayOf(1, 5, 15)

    }
}