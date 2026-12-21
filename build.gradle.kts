// 顶层构建：只声明插件版本。
// AGP 9 起 Kotlin 支持内置（不再需要 org.jetbrains.kotlin.android），
// Compose 编译器仍由 org.jetbrains.kotlin.plugin.compose 提供（它同时对齐 KGP 版本）。
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
