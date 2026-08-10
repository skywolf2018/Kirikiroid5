package org.tvp.kirikiri2

import android.os.Handler
import android.os.Looper
import java.io.File

object GameScanner {
    fun scanGames(callback: (List<GameInfo>) -> Unit) {
        Thread {
            val gameList = mutableListOf<GameInfo>()
            val scanRoot = File("/sdcard/")
            val targetFiles = arrayOf("data.xp3", "game.xp3")

            scanRoot.listFiles()?.forEach { folder ->
                if (folder.isDirectory && !folder.name.startsWith(".")) {
                    val hasGameFile = targetFiles.any { fileName ->
                        File(folder, fileName).exists()
                    }
                    if (hasGameFile) {
                        gameList.add(
                            GameInfo(
                                gameName = folder.name,
                                gamePath = folder.absolutePath,
                                hasDataXp3 = true
                            )
                        )
                    }
                }
            }
            Handler(Looper.getMainLooper()).post {
                callback(gameList.sortedBy { it.gameName })
            }
        }.start()
    }
}