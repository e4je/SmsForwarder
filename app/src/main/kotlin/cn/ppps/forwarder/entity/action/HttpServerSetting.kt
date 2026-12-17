package cn.ppps.forwarder.entity.action

import cn.ppps.forwarder.utils.HttpServerUtils
import java.io.Serializable

data class HttpServerSetting(
    var description: String = "", //描述
    var action: String = "start", //动作: start=启动, stop=停止
    var enableApiSmsSend: Boolean = HttpServerUtils.enableApiSmsSend, //是否启用远程发短信
    var enableApiSmsQuery: Boolean = HttpServerUtils.enableApiSmsQuery, //是否启用远程查短信
    var enableApiBatteryQuery: Boolean = HttpServerUtils.enableApiBatteryQuery, //是否启用远程查电量
) : Serializable
