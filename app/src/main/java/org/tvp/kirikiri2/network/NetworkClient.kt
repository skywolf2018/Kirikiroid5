package org.tvp.kirikiri2.network

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 统一网络请求客户端
 * 替代原 android-async-http 的所有网络请求功能
 */
object NetworkClient {

    // OkHttpClient 单例，全局复用连接池
    val okHttpClient: OkHttpClient by lazy {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            // 调试模式打印完整请求/响应日志，发布版关闭
            level = if (org.tvp.kirikiri2.BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)  // 连接超时
            .readTimeout(30, TimeUnit.SECONDS)     // 读取超时（下载文件需要更长时间）
            .writeTimeout(30, TimeUnit.SECONDS)    // 写入超时
            .build()
    }

    // Retrofit 实例工厂
    fun createRetrofit(baseUrl: String): Retrofit {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
}