package cn.ppps.forwarder.entity.setting

import java.io.Serializable

data class ServerchanSetting(
    var sendKey: String = "",
    var channel: String = "",
    var openid: String = "",
    var titleTemplate: String = "",
    var tags: String = "", // Server酱 Max 标签，多个用竖线|隔开
) : Serializable