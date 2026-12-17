package cn.ppps.forwarder.utils.sender

import android.text.TextUtils
import cn.ppps.forwarder.database.entity.Rule
import cn.ppps.forwarder.entity.MsgInfo
import cn.ppps.forwarder.entity.result.ServerchanResult
import cn.ppps.forwarder.entity.setting.ServerchanSetting
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.SendUtils
import cn.ppps.forwarder.utils.SettingUtils
import cn.ppps.forwarder.utils.interceptor.LoggingInterceptor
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
            msgId: Long = 0L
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

            // Server酱 Max：SendKey 形如 scx-<uid>-<密钥>，走专属域名 /v1/send
            // Server酱 Turbo：其余 SendKey 走 sctapi.ftqq.com（Server酱³ 已停运，不再支持）
            val maxMatch = Regex("^scx-(\\d+)-").find(setting.sendKey)
            val isMax = maxMatch != null
            val requestUrl = if (isMax) {
                "https://${maxMatch!!.groups[1]?.value}.max.ft07.com/v1/send"
            } else {
                String.format("https://sctapi.ftqq.com/%s.send", setting.sendKey)
            }

            Log.i(TAG, "requestUrl:$requestUrl")

            val request = if (isMax) {
                val body = mutableMapOf<String, Any>("title" to title, "desp" to content)
                if (!TextUtils.isEmpty(setting.tags)) {
                    body["tags"] = setting.tags.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                }
                XHttp.post(requestUrl)
                    .headers("Authorization", "Bearer ${setting.sendKey}")
                    .upJson(Gson().toJson(body))
            } else {
                val req = XHttp.post(requestUrl)
                    .params("title", title)
                    .params("desp", content)
                if (!TextUtils.isEmpty(setting.channel)) req.params("channel", setting.channel)
                if (!TextUtils.isEmpty(setting.openid)) req.params("group", setting.openid)
                req
            }

            request.keepJson(true)
                .retryCount(SettingUtils.requestRetryTimes) //超时重试的次数
                .retryDelay(SettingUtils.requestDelayTime * 1000) //超时重试的延迟时间
                .retryIncreaseDelay(SettingUtils.requestDelayTime * 1000) //超时重试叠加延时
                .timeStamp(!isMax) //Max 接口不追加时间戳，避免专属域名校验异常
                .addInterceptor(LoggingInterceptor(logId)) //增加一个log拦截器, 记录请求日志
                .execute(object : SimpleCallBack<String>() {

                    override fun onError(e: ApiException) {
                        Log.e(TAG, e.detailMessage)
                        val status = 0
                        SendUtils.updateLogs(logId, status, e.displayMessage)
                        SendUtils.senderLogic(status, msgInfo, rule, senderIndex, msgId)
                    }

                    override fun onSuccess(response: String) {
                        Log.i(TAG, response)
                        val resp = Gson().fromJson(response, ServerchanResult::class.java)
                        val status = if (resp?.code == 0L || !resp?.pushid.isNullOrEmpty()) 2 else 0
                        SendUtils.updateLogs(logId, status, response)
                        SendUtils.senderLogic(status, msgInfo, rule, senderIndex, msgId)
                    }

                })

        }

    }
}