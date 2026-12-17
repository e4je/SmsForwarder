package cn.ppps.forwarder.entity.result

data class ServerchanResult(
    var code: Long = -1,
    var message: String? = null,
    var data: Any? = null,
    // Server酱 Max /v1/send 成功响应
    var pushid: String? = null,
    var message_id: String? = null,
)
