package com.gukashare.pajlog.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 更新下载通道：直连 GitHub，或经 https://gh-proxy.com/ 前缀代理。 */
enum class UpdateProxy(val label: String) {
    DIRECT("直连"),
    GH_PROXY("gh-proxy"),
}

data class AppSettingsState(
    val autoCheckUpdates: Boolean = true,
    val updateProxy: UpdateProxy = UpdateProxy.DIRECT,
    val themeKey: String = "jade",
    /** Android 12+ 的 Material You 动态取色（Material3 dynamicLight/DarkColorScheme） */
    val materialYou: Boolean = false,
)

/**
 * 应用设置（SharedPreferences，"pajlog_settings"）。
 * 这是 Compose 可观察的单一状态源：MainActivity 在 setContent 前 init 一次，
 * 主题、设置页、更新检查都读取 [state]；setter 立即更新状态并 apply 到磁盘。
 */
object AppSettingsStore {
    private const val PREFS = "pajlog_settings"
    private var prefs: SharedPreferences? = null

    var state by mutableStateOf(AppSettingsState())
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val proxy = runCatching {
            UpdateProxy.valueOf(p.getString("update_proxy", UpdateProxy.DIRECT.name) ?: UpdateProxy.DIRECT.name)
        }.getOrDefault(UpdateProxy.DIRECT)
        state = AppSettingsState(
            autoCheckUpdates = p.getBoolean("auto_check_updates", true),
            updateProxy = proxy,
            themeKey = p.getString("theme_key", "jade") ?: "jade",
            materialYou = p.getBoolean("material_you", false),
        )
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        if (state.autoCheckUpdates == enabled) return
        state = state.copy(autoCheckUpdates = enabled)
        prefs?.edit()?.putBoolean("auto_check_updates", enabled)?.apply()
    }

    fun setUpdateProxy(proxy: UpdateProxy) {
        if (state.updateProxy == proxy) return
        state = state.copy(updateProxy = proxy)
        prefs?.edit()?.putString("update_proxy", proxy.name)?.apply()
    }

    fun setThemeKey(key: String) {
        if (state.themeKey == key) return
        state = state.copy(themeKey = key)
        prefs?.edit()?.putString("theme_key", key)?.apply()
    }

    fun setMaterialYou(enabled: Boolean) {
        if (state.materialYou == enabled) return
        state = state.copy(materialYou = enabled)
        prefs?.edit()?.putBoolean("material_you", enabled)?.apply()
    }
}
