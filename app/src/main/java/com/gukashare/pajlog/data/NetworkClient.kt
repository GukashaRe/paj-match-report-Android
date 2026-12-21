package com.gukashare.pajlog.data

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 共享 OkHttpClient：图片（玩家头像 / 式神大头照 / 技能 / 皮肤 / 灵咒）与
 * 官方式神胜率榜 API 共用同一个连接池/超时/重试配置。
 */
object NetworkClient {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()
}
