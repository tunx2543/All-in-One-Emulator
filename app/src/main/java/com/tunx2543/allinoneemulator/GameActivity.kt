package com.tunx2543.allinoneemulator

import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import java.io.File

class GameActivity : ComponentActivity() {
    private var retroView: GLRetroView? = null
    private var sramFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )

        val uri = intent.data
        val platform = intent.getStringExtra(EXTRA_PLATFORM).orEmpty()
        val gameName = intent.getStringExtra(EXTRA_GAME_NAME).orEmpty()
        if (uri == null) {
            showMessage("ไม่พบไฟล์เกม")
            return
        }

        val coreName = when (platform) {
            "PSP" -> "libppsspp_libretro_android.so"
            "Game Boy", "Game Boy Color" -> "libgambatte_libretro_android.so"
            "Game Boy Advance" -> "libmgba_libretro_android.so"
            else -> null
        }
        val core = coreName?.let { File(filesDir, "cores/$it") }
        if (core == null || !core.isFile) {
            showMessage("ยังไม่มี Emulator Core สำหรับ $platform\nกลับไปหน้าคลังเกมและตรวจสอบการเชื่อมต่ออินเทอร์เน็ต")
            return
        }

        val extension = gameName.substringAfterLast(".", "").lowercase().takeIf { it in setOf("iso", "cso", "gb", "gbc", "gba") }
            ?: when (platform) { "PSP" -> "iso"; "Game Boy" -> "gb"; "Game Boy Color" -> "gbc"; else -> "gba" }
        val gameFile = File(cacheDir, "current-game.$extension")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                gameFile.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("เปิดไฟล์เกมไม่ได้")

            val saves = File(filesDir, "saves").apply { mkdirs() }
            val system = File(filesDir, "system").apply { mkdirs() }
            val saveKey = gameName.substringBeforeLast(".", gameName).replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "game" }
            val batterySave = File(saves, "$saveKey.srm")
            sramFile = batterySave
            val data = GLRetroViewData(this).apply {
                coreFilePath = core.absolutePath
                gameFilePath = gameFile.absolutePath
                systemDirectory = system.absolutePath
                savesDirectory = saves.absolutePath
                preferLowLatencyAudio = true
                rumbleEventsEnabled = true
                saveRAMState = batterySave.takeIf { it.isFile }?.readBytes()
            }
            val root = FrameLayout(this)
            val emulator = GLRetroView(this, data)
            retroView = emulator
            root.addView(emulator, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
            addTouchControls(root, emulator)
            setContentView(root)
            lifecycle.addObserver(emulator)

            // Keep the ROM available for the whole session and clean it up on exit.
            root.keepScreenOn = true
        } catch (error: Exception) {
            showMessage("เปิดเกมไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}")
        }
    }

    private fun addTouchControls(root: FrameLayout, emulator: GLRetroView) {
        fun button(label: String, keyCode: Int): TextView = TextView(this).apply {
            text = label
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setBackgroundResource(android.R.drawable.btn_default)
            alpha = 0.72f
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                        emulator.sendKeyEvent(KeyEvent.ACTION_DOWN, keyCode)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP ->
                        emulator.sendKeyEvent(KeyEvent.ACTION_UP, keyCode)
                }
                true
            }
        }

        fun add(view: View, gravity: Int, width: Int, height: Int, margin: Int = 18) {
            val params = FrameLayout.LayoutParams(width, height, gravity)
            params.setMargins(margin, margin, margin, margin)
            root.addView(view, params)
        }

        val dpad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val middle = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val spacer = View(this)
        dpad.addView(button("▲", KeyEvent.KEYCODE_DPAD_UP), LinearLayout.LayoutParams(58, 48))
        middle.addView(button("◀", KeyEvent.KEYCODE_DPAD_LEFT), LinearLayout.LayoutParams(58, 48))
        middle.addView(spacer, LinearLayout.LayoutParams(48, 48))
        middle.addView(button("▶", KeyEvent.KEYCODE_DPAD_RIGHT), LinearLayout.LayoutParams(58, 48))
        dpad.addView(middle)
        dpad.addView(button("▼", KeyEvent.KEYCODE_DPAD_DOWN), LinearLayout.LayoutParams(58, 48))
        add(dpad, Gravity.START or Gravity.BOTTOM, 222, 172)

        val actionPad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        top.addView(button("X", KeyEvent.KEYCODE_BUTTON_X), LinearLayout.LayoutParams(58, 48))
        top.addView(button("Y", KeyEvent.KEYCODE_BUTTON_Y), LinearLayout.LayoutParams(58, 48))
        bottom.addView(button("B", KeyEvent.KEYCODE_BUTTON_B), LinearLayout.LayoutParams(58, 48))
        bottom.addView(button("A", KeyEvent.KEYCODE_BUTTON_A), LinearLayout.LayoutParams(58, 48))
        actionPad.addView(top)
        actionPad.addView(bottom)
        add(actionPad, Gravity.END or Gravity.BOTTOM, 150, 112)

        val systemPad = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        systemPad.addView(button("SELECT", KeyEvent.KEYCODE_BUTTON_SELECT), LinearLayout.LayoutParams(82, 38))
        systemPad.addView(button("START", KeyEvent.KEYCODE_BUTTON_START), LinearLayout.LayoutParams(82, 38))
        add(systemPad, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM, 190, 48, 10)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val view = retroView ?: return super.dispatchKeyEvent(event)
        val supported = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2
        )
        if (event.keyCode !in supported) return super.dispatchKeyEvent(event)
        val mappedKey = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
            KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
            KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
            else -> event.keyCode
        }
        view.sendKeyEvent(event.action, mappedKey)
        return true
    }

    override fun onPause() {
        val view = retroView
        val saveFile = sramFile
        if (view != null && saveFile != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { view.serializeSRAM() }.onSuccess { bytes ->
                    if (bytes.isNotEmpty()) runCatching { saveFile.writeBytes(bytes) }
                }
            }
        }
        super.onPause()
    }

    private fun showMessage(message: String) {
        val text = TextView(this).apply {
            this.text = message
            textSize = 18f
            setPadding(32, 32, 32, 32)
            gravity = Gravity.CENTER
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
        const val EXTRA_GAME_NAME = "game_name"
    }
}
