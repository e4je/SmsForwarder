package cn.ppps.forwarder.utils

import android.os.Environment
import cn.ppps.forwarder.R
import cn.ppps.forwarder.core.Core
import cn.ppps.forwarder.entity.CloneInfo
import com.xuexiang.xutil.resource.ResUtils.getString
import java.io.File

/**
 * 本地导出/导入配置（恢复自旧版 CloneFragment 的离线模式）。
 * 备份文件：Downloads/SmsForwarder.json，JSON 格式与旧版一致，旧备份可直接导入。
 * 旧备份中的 frpc_list 已无对应功能，解析时自动忽略；单条数据异常时跳过该条，不中断整体导入。
 */
object BackupUtils {

    private const val TAG = "BackupUtils"
    const val BACKUP_FILE = "SmsForwarder.json"

    fun backupFile(): File {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(dir, BACKUP_FILE)
    }

    //判断版本是否可导入：备份版本不高于本机即可（旧版备份允许导入，更新版备份拒绝）
    fun compareVersion(cloneInfo: CloneInfo) {
        val versionCode = cloneInfo.versionCode
        if (versionCode == 0) throw Exception(getString(R.string.version_code_required))

        val requestVersion = versionCode.toString().substring(1).toIntOrNull() ?: versionCode
        val localVersion = AppUtils.getAppVersionCode().toString().substring(1).toIntOrNull() ?: 0
        Log.d(TAG, "compareVersion: localVersion=$localVersion, requestVersion=$requestVersion")
        if (requestVersion > localVersion) {
            throw Exception(getString(R.string.inconsistent_version))
        }
    }

    //导出设置
    fun exportSettings(): CloneInfo {
        val cloneInfo = CloneInfo()
        cloneInfo.versionCode = AppUtils.getAppVersionCode()
        cloneInfo.versionName = AppUtils.getAppVersionName()
        cloneInfo.settings = SharedPreference.exportPreference()
        cloneInfo.senderList = Core.sender.getAllNonCache()
        cloneInfo.ruleList = Core.rule.getAllNonCache()
        cloneInfo.taskList = Core.task.getAllNonCache()
        return cloneInfo
    }

    //还原设置
    fun restoreSettings(cloneInfo: CloneInfo): Boolean {
        //保留设备名称、SIM卡主键/备注
        val extraDeviceMark = SettingUtils.extraDeviceMark
        val subidSim1 = SettingUtils.subidSim1
        val extraSim1 = SettingUtils.extraSim1
        val subidSim2 = SettingUtils.subidSim2
        val extraSim2 = SettingUtils.extraSim2
        //应用配置
        SharedPreference.clearPreference()
        if (cloneInfo.settings.isNotEmpty()) {
            SharedPreference.importPreference(cloneInfo.settings)
        }
        //需要排除的配置
        SettingUtils.extraDeviceMark = extraDeviceMark
        SettingUtils.subidSim1 = subidSim1
        SettingUtils.extraSim1 = extraSim1
        SettingUtils.subidSim2 = subidSim2
        SettingUtils.extraSim2 = extraSim2
        //删除消息与转发日志
        Core.logs.deleteAll()
        Core.msg.deleteAll()
        //发送通道（单条异常跳过，避免整批导入失败）
        Core.sender.deleteAll()
        cloneInfo.senderList?.forEach { sender ->
            try {
                Core.sender.insert(sender)
            } catch (e: Exception) {
                Log.e(TAG, "restore sender skipped: ${e.message}")
            }
        }
        //转发规则
        Core.rule.deleteAll()
        cloneInfo.ruleList?.forEach { rule ->
            try {
                if (rule.title.isNullOrEmpty()) rule.title = "" //兼容旧版本
                Core.rule.insert(rule)
            } catch (e: Exception) {
                Log.e(TAG, "restore rule skipped: ${e.message}")
            }
        }
        //Task配置（已删类型的旧任务条件/动作执行时自动跳过）
        Core.task.deleteAll()
        cloneInfo.taskList?.forEach { task ->
            try {
                Core.task.insert(task)
            } catch (e: Exception) {
                Log.e(TAG, "restore task skipped: ${e.message}")
            }
        }
        return true
    }
}
