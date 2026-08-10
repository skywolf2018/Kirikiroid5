package org.tvp.kirikiri2

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.content.Intent
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import java.io.File

class GameSelectActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: GameAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.game_select)

        recyclerView = findViewById(R.id.rv_games)
        recyclerView.layoutManager = LinearLayoutManager(this)

        // 直接在这里执行扫描
        scanGames { gameList ->
            runOnUiThread {
                if (gameList.isEmpty()) {
                    Toast.makeText(this, "未找到游戏，请将游戏放在 /sdcard/ 目录", Toast.LENGTH_LONG).show()
                }
                adapter = GameAdapter(gameList) { gameInfo ->
                    getSharedPreferences("KR2", MODE_PRIVATE)
                        .edit()
                        .putString("GAME_PATH", gameInfo.gamePath)
                        .apply()

                    val intent = Intent()
                    intent.setClassName(packageName, "$packageName.permissioncheck")
                    startActivity(intent)
                }
                recyclerView.adapter = adapter
            }
        }
    }

    private fun scanGames(callback: (List<GameInfo>) -> Unit) {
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