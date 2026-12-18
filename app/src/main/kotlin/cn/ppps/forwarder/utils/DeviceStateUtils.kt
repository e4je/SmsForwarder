package cn.ppps.forwarder.utils

import android.os.BatteryManager

/**
 * 设备状态（电量），供自定义模板标签与低电量提醒使用。
 * 原任务系统 TaskUtils 的电量字段迁至此处，SharedPreference key 保持不变。
 */
object DeviceStateUtils {

    //电池信息
    var batteryInfo: String by SharedPreference(SP_BATTERY_INFO, "")

    //当前电量
    var batteryLevel: Int by SharedPreference(SP_BATTERY_LEVEL, 0)

    //当前电量百分比（level/scale）
    var batteryPct: Float by SharedPreference(SP_BATTERY_PCT, 0.00F)

    //电池状态
    var batteryStatus: Int by SharedPreference(SP_BATTERY_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)

    //充电方式
    var batteryPlugged: Int by SharedPreference(SP_BATTERY_PLUGGED, BatteryManager.BATTERY_PLUGGED_AC)

    //电池电压（mV）
    var batteryVoltage: Int by SharedPreference(SP_BATTERY_VOLTAGE, 0)

    //电池健康度
    var batteryHealth: Int by SharedPreference(SP_BATTERY_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)

    //电池温度（℃）
    var batteryTemperature: Int by SharedPreference(SP_BATTERY_TEMPERATURE, 0)
}
