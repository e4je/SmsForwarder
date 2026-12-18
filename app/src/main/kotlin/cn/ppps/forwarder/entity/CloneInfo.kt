package cn.ppps.forwarder.entity

import com.google.gson.annotations.SerializedName
import cn.ppps.forwarder.database.entity.Rule
import cn.ppps.forwarder.database.entity.Sender
import cn.ppps.forwarder.database.entity.Task
import java.io.Serializable

/**
 * 本地备份文件格式，与旧版克隆/导出共用同一 JSON 结构（Downloads/SmsForwarder.json）。
 * 旧备份中的 frpc_list 节点在新版已无对应字段，Gson 解析时自动忽略。
 */
data class CloneInfo(
    @SerializedName("version_code")
    var versionCode: Int = 0,

    @SerializedName("version_name")
    var versionName: String? = null,

    @SerializedName("settings")
    var settings: String = "",

    @SerializedName("sender_list")
    var senderList: List<Sender>? = null,

    @SerializedName("rule_list")
    var ruleList: List<Rule>? = null,

    @SerializedName("task_list")
    var taskList: List<Task>? = null,
) : Serializable
