package com.tunx2543.allinoneemulator

import android.os.Bundle
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.addObserver
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import java.io.File

class GameActivity : ComponentActivity() {
    private var retroView: GLRetroView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )

        val uri = intent.data
        val platform = intent.getStringExtra(EXTRA_PLATFORM).orEmpty()
        if (uri == null) {
            showMessage("ไม่พบไฟล์เกม")
            return
        }

        val coreName = when (platform) {
            "PSP" -> "ppsspp_libretro_android.so"
            "Game Boy", "Game Boy Color" -> "sameboy_libretro_android.so"
            "Game Boy Advance" -> "mgba_libretro_android.so"
            else -> null
        }
        val core = coreName?.let { File(filesDir, "cores/$it") }
        if (core == null || !core.isFile) {
            showMessage("ยังไม่มี Emulator Core สำหรับ $platform\nกลับไปนำเข้าไฟล์ Core ที่ถูกต้องก่อน")
            return
        }

        val gameFile = File(cacheDir, "current-game.${uri.lastPathSegment?.substringAfterLast('.', "rom") ?: "rom"}")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                gameFile.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("เปิดไฟล์เกมไม่ได้")

            val data = GLRetroViewData(this).apply {
                coreFilePath = core.absolutePath
                gameFilePath = gameFile.absolutePath
                systemDirectory = File(filesDir, "system").apply { mkdirs() }.absolutePath
                savesDirectory = File(filesDir, "saves").apply { mkdirs() }.absolutePath
            }
            val container = FrameLayout(this)
            retroView = GLRetroView(this, data)
            container.addView(
                retroView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            setContentView(container)
            lifecycle.addObserver(retroView!!)
        } catch (error: Exception) {
            showMessage("เปิดเกมไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}")
        }
    }

    private fun showMessage(message: String) {
        val text = TextView(this).apply {
            this.text = message
            textSize = 18f
            setPadding(32, 32, 32, 32)
            gravity = android.view.Gravity.CENTER
        }
        setContentView(FrameLayout(this).apply {
            addView(text, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        })
    }

    companion object {
        const val EXTRA_PLATFORM = "platform"
    }
}
