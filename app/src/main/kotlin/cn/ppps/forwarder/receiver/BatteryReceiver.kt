package cn.ppps.forwarder.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import cn.ppps.forwarder.core.Core
import cn.ppps.forwarder.entity.MsgInfo
import cn.ppps.forwarder.entity.setting.ServerchanSetting
import cn.ppps.forwarder.utils.BatteryUtils
import cn.ppps.forwarder.utils.DeviceStateUtils
import cn.ppps.forwarder.utils.Log
import cn.ppps.forwarder.utils.SettingUtils
import cn.ppps.forwarder.utils.TYPE_SERVERCHAN
import cn.ppps.forwarder.utils.sender.ServerchanUtils
import com.google.gson.Gson
import java.util.Date

@Suppress("PrivatePropertyName")
class BatteryReceiver : BroadcastReceiver() {

    private val TAG: String = BatteryReceiver::class.java.simpleName

    override fun onReceive(context: Context?, intent: Intent?) {

        if (context == null || intent?.action != Intent.ACTION_BATTERY_CHANGED) return

        DeviceStateUtils.batteryInfo = BatteryUtils.getBatteryInfo(intent).toString()
        val levelNew = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        DeviceStateUtils.batteryLevel = levelNew
        val scale: Int = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        DeviceStateUtils.batteryPct = levelNew.toFloat() / scale.toFloat() * 100
        val pluggedNew: Int = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        DeviceStateUtils.batteryPlugged = pluggedNew
        DeviceStateUtils.batteryStatus = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        DeviceStateUtils.batteryVoltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        //EXTRA_TEMPERATURE 单位为 0.1℃，换算为 ℃
        DeviceStateUtils.batteryTemperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10
        DeviceStateUtils.batteryHealth =
            intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)

        //低电量提醒：低于20%且未充电时经已配置的 Max 通道推一条，同一放电周期只推一次，充电后重置
        if (pluggedNew != 0) {
            if (SettingUtils.lowBatteryNotified) SettingUtils.lowBatteryNotified = false
        } else if (DeviceStateUtils.batteryPct < 20 && !SettingUtils.lowBatteryNotified) {
            SettingUtils.lowBatteryNotified = true
            Thread {
                try {
                    val sender = Core.sender.getAllNonCache().firstOrNull { it.status == 1 && it.type == TYPE_SERVERCHAN }
                    if (sender != null) {
                        val setting = Gson().fromJson(sender.jsonSetting, ServerchanSetting::class.java)
                        val pct = DeviceStateUtils.batteryPct.toInt()
                        val msgInfo = MsgInfo(
                            "app", "低电量提醒",
                            "设备电量仅剩 $pct%，且未在充电，请及时充电，避免短信转发中断。",
                            Date(), "", -1, 0
                        )
                        ServerchanUtils.sendMsg(setting, msgInfo, null, 0, -1L, 0L)
                    } else {
                        Log.e(TAG, "低电量提醒：未配置启用的 Server酱 Max 通道")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "低电量提醒失败：${e.message}")
                }
            }.start()
        }
    }
}
