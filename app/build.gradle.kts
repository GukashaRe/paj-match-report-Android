plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 可选：GitHub Actions 用 secret 提供 release 签名（base64 -> 解码到文件后设置 ANDROID_KEYSTORE_FILE）。
// 本地/没有 secret 时返回 null，release 回退到 debug 签名（自用）。
val releaseKeystorePath: String? = System.getenv("ANDROID_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.gukashare.pajlog"
    // Compose 1.13（BOM 2026.12）要求 API 37.1；AGP 9 的新 DSL 用它指定 minor API level
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.gukashare.pajlog"
        minSdk = 26
        targetSdk = 37
        versionCode = 18
        versionName = "0.12.0"
    }

    signingConfigs {
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            // 正式 release 构建：R8 代码压缩/优化 + 资源压缩，显著减小 APK 体积。
            // 有 ANDROID_KEYSTORE_FILE（CI secrets）时用 release 签名；否则回退 debug 签名（与旧版可覆盖安装，自用）。
            signingConfig = if (releaseKeystorePath != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // 图片网络请求（玩家头像 / 式神大头照 / 技能图标 / 皮肤预览图）：OkHttp
    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    // Shizuku：api 负责 binder/权限/UserService，provider 负责从 Shizuku 管理器接收 binder
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    testImplementation("junit:junit:4.13.2")
}
