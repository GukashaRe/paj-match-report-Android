package com.gukashare.pajlog.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * 本机已安装的平安京（各渠道）探测。
 *
 * 不同渠道/不同机型的包名和日志目录可能不同：
 *   * 渠道包名：com.netease.moba.huawei / .vivo / .oppo / .mi / .bilibili / .aligames ……
 *   * 安装后系统里显示的应用名称也可能不同（通过 PackageManager.getApplicationLabel 读取）
 *
 * 这里用 PackageManager 列出本机应用（manifest 声明了 QUERY_ALL_PACKAGES），
 * 按应用名含「平安京」或包名含 netease.moba 筛出候选渠道包；再结合历史硬编码渠道做兜底。
 * 之后由 Shizuku 只读服务在 Android/data/<包名> 与 Android/media/<包名> 下递归查找含 log*.txt 的目录。
 *
 * 注意：仅本机使用应用列表，不联网、不上传。
 */
data class GameApp(val packageName: String, val label: String)

object GameApps {
    /** 历史硬编码渠道兜底（即使应用列表不可见也尝试） */
    private val LEGACY_PACKAGES = listOf(
        "com.netease.moba.huawei", "com.netease.moba", "com.netease.moba.vivo",
        "com.netease.moba.oppo", "com.netease.moba.mi", "com.netease.moba.bilibili",
        "com.netease.moba.aligames",
    )

    /** 纯函数，便于单测：根据应用名/包名判断是不是平安京的候选渠道 */
    fun isGameCandidate(label: String, packageName: String): Boolean {
        if (label.contains("平安京") || label.contains("决战！平安京") || label.contains("决战!平安京")) return true
        val p = packageName.lowercase()
        return p.contains("netease.moba") || p.startsWith("com.netease.moba")
    }

    fun detect(context: Context): List<GameApp> {
        val pm = context.packageManager
        val infos = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        val out = LinkedHashMap<String, GameApp>()
        for (ai in infos) {
            val pkg = ai.packageName
            if (pkg == context.packageName) continue // 排除本应用（名字里也有「平安京」）
            val label = try {
                pm.getApplicationLabel(ai).toString()
            } catch (_: Throwable) {
                pkg
            }
            if (isGameCandidate(label, pkg)) out[pkg] = GameApp(pkg, label)
        }
        return out.values.sortedWith(compareBy({ it.label }, { it.packageName }))
    }

    /** 候选根目录：检测到的渠道包 + 历史渠道兜底，各取 Android/data 与 Android/media */
    fun roots(context: Context): List<String> {
        val pkgs = LinkedHashSet<String>()
        for (a in detect(context)) pkgs.add(a.packageName)
        pkgs.addAll(LEGACY_PACKAGES)
        val out = ArrayList<String>()
        for (p in pkgs) {
            out.add("/storage/emulated/0/Android/data/$p")
            out.add("/storage/emulated/0/Android/media/$p")
        }
        return out
    }
}
