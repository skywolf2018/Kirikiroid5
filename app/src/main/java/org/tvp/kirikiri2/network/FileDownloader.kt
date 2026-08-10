package org.tvp.kirikiri2.network

import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * 文件下载器
 * 替代原 Cocos2dxDownloader 中基于 android-async-http 的下载逻辑
 */
class FileDownloader {

    /**
     * 下载文件到指定路径
     * @param url 下载地址
     * @param destFile 目标文件
     * @param onProgress 进度回调 (已下载字节数, 总字节数)
     * @param onComplete 完成回调 (成功时返回文件，失败时返回异常)
     */
    fun download(
        url: String,
        destFile: File,
        onProgress: ((Long, Long) -> Unit)? = null,
        onComplete: (Result<File>) -> Unit
    ) {
        val request = Request.Builder().url(url).build()

        NetworkClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onComplete(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                if (!response.isSuccessful) {
                    onComplete(Result.failure(IOException("HTTP ${response.code}")))
                    return
                }

                val body = response.body ?: run {
                    onComplete(Result.failure(IOException("Empty response body")))
                    return
                }

                val totalBytes = body.contentLength()
                var downloadedBytes = 0L

                try {
                    destFile.parentFile?.mkdirs()
                    FileOutputStream(destFile).use { output ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(8192)
                            var bytesRead: Int
                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                output.write(buffer, 0, bytesRead)
                                downloadedBytes += bytesRead
                                onProgress?.invoke(downloadedBytes, totalBytes)
                            }
                        }
                    }
                    onComplete(Result.success(destFile))
                } catch (e: IOException) {
                    destFile.delete() // 下载失败清理残留文件
                    onComplete(Result.failure(e))
                }
            }
        })
    }
}