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

    // ── 多渠道共存时的渠道选择（持久化在 SharedPreferences，供主界面与悬浮窗共用） ──

    private const val PREFS_NAME = "pajlog_settings"
    private const val KEY_ACTIVE_CHANNEL = "active_channel"

    /** 用户选中的渠道包名；null = 自动（所有已检测到的渠道）。 */
    fun activePackage(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_CHANNEL, null)?.takeIf { it.isNotBlank() }

    fun setActivePackage(context: Context, packageName: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACTIVE_CHANNEL, packageName ?: "").apply()
    }

    /** 从日志目录路径中提取包名，例如 /storage/emulated/0/Android/data/<pkg>/files/... */
    fun packageFromDir(dir: String): String? =
        Regex("/Android/(?:data|media)/([^/]+)").find(dir)?.groupValues?.getOrNull(1)

    /**
     * 候选根目录：
     *   * onlyPackage 非空（用户选择了某个共存渠道）→ 只取该渠道的 Android/data 与 Android/media
     *   * 否则（自动）→ 检测到的所有渠道 + 历史渠道兜底
     */
    fun roots(context: Context, onlyPackage: String? = null): List<String> {
        if (!onlyPackage.isNullOrBlank()) {
            return listOf(
                "/storage/emulated/0/Android/data/$onlyPackage",
                "/storage/emulated/0/Android/media/$onlyPackage",
            )
        }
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
