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
    private var stateFile: File? = null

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

        val extension = gameName.substringAfterLast(".", "").lowercase().takeIf { it in setOf("iso", "cso", "pbp", "gb", "gbc", "gba") }
            ?: when (platform) { "PSP" -> "iso"; "Game Boy" -> "gb"; "Game Boy Color" -> "gbc"; else -> "gba" }
        val gameFile = try {
            if (uri.scheme == "file") {
                File(uri.path ?: throw IllegalStateException("ไม่พบตำแหน่งไฟล์เกม"))
            } else {
                File(cacheDir, "current-game.$extension").also { target ->
                    contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("เปิดไฟล์เกมไม่ได้")
                }
            }
        } catch (error: Exception) {
            showMessage("เปิดไฟล์เกมไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}")
            return
        }
        try {

            val saves = File(filesDir, "saves").apply { mkdirs() }
            val system = File(filesDir, "system").apply { mkdirs() }
            val saveKey = gameName.substringBeforeLast(".", gameName).replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "game" }
            val batterySave = File(saves, "$saveKey.srm")
            sramFile = batterySave
            stateFile = File(File(filesDir, "savestates").apply { mkdirs() }, "$saveKey.slot1.state")
            val data = GLRetroViewData(this).apply {
                coreFilePath = core.absolutePath
                gameFilePath = gameFile.absolutePath
                systemDirectory = system.absolutePath
                savesDirectory = saves.absolutePath
                preferLowLatencyAudio = true
                rumbleEventsEnabled = true
                saveRAMState = batterySave.takeIf { it.isFile }?.readBytes()
            }
            val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
            val emulator = GLRetroView(this, data)
            retroView = emulator
            root.addView(emulator, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
            addTouchControls(root, emulator)
            addSaveStateControls(root, emulator)
            setContentView(root)
            lifecycle.addObserver(emulator)

            // Keep the ROM available for the whole session and clean it up on exit.
            root.keepScreenOn = true
        } catch (error: Exception) {
            showMessage("เปิดเกมไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}")
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun addSaveStateControls(root: FrameLayout, emulator: GLRetroView) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun action(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            minHeight = dp(40)
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setBackgroundResource(android.R.drawable.btn_default)
            alpha = 0.85f
            setOnClickListener { onClick() }
        }
        bar.addView(action("กลับ") { finish() })
        bar.addView(action("SAVE") {
            val target = stateFile ?: return@action
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    val bytes = emulator.serializeState()
                    if (bytes.isEmpty()) error("เกมนี้ไม่รองรับ Save State")
                    target.parentFile?.mkdirs()
                    target.writeBytes(bytes)
                }.onSuccess {
                    runOnUiThread { android.widget.Toast.makeText(this@GameActivity, "บันทึกสถานะเกมแล้ว", android.widget.Toast.LENGTH_SHORT).show() }
                }.onFailure { error ->
                    runOnUiThread { android.widget.Toast.makeText(this@GameActivity, "บันทึกไม่สำเร็จ: ${error.message}", android.widget.Toast.LENGTH_LONG).show() }
                }
            }
        })
        bar.addView(action("LOAD") {
            val source = stateFile ?: return@action
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    if (!source.isFile) error("ยังไม่มีไฟล์บันทึก")
                    if (!emulator.unserializeState(source.readBytes())) error("โหลดสถานะเกมไม่สำเร็จ")
                }.onSuccess {
                    runOnUiThread { android.widget.Toast.makeText(this@GameActivity, "โหลดสถานะเกมแล้ว", android.widget.Toast.LENGTH_SHORT).show() }
                }.onFailure { error ->
                    runOnUiThread { android.widget.Toast.makeText(this@GameActivity, "โหลดไม่สำเร็จ: ${error.message}", android.widget.Toast.LENGTH_LONG).show() }
                }
            }
        })
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        )
        params.topMargin = dp(8)
        root.addView(bar, params)
    }

    private fun addTouchControls(root: FrameLayout, emulator: GLRetroView) {
        fun button(label: String, keyCode: Int, textSizeSp: Float = 16f): TextView = TextView(this).apply {
            text = label
            textSize = textSizeSp
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setBackgroundResource(android.R.drawable.btn_default)
            alpha = 0.75f
            val mappedKey = when (keyCode) {
                KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
                KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
                KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
                KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
                else -> keyCode
            }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                        v.alpha = 1f
                        emulator.sendKeyEvent(KeyEvent.ACTION_DOWN, mappedKey)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                        v.alpha = 0.75f
                        emulator.sendKeyEvent(KeyEvent.ACTION_UP, mappedKey)
                    }
                }
                true
            }
        }

        fun add(view: View, gravity: Int, widthDp: Int, heightDp: Int, marginDp: Int = 14) {
            val params = FrameLayout.LayoutParams(dp(widthDp), dp(heightDp), gravity)
            val margin = dp(marginDp)
            params.setMargins(margin, margin, margin, margin)
            root.addView(view, params)
        }

        // L and R shoulder buttons (for GBA / PSP games)
        add(button("L", KeyEvent.KEYCODE_BUTTON_L1, 14f), Gravity.START or Gravity.TOP, 68, 44, 12)
        add(button("R", KeyEvent.KEYCODE_BUTTON_R1, 14f), Gravity.END or Gravity.TOP, 68, 44, 12)

        val dpad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val middle = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val spacer = View(this)
        dpad.addView(button("▲", KeyEvent.KEYCODE_DPAD_UP), LinearLayout.LayoutParams(dp(50), dp(46)))
        middle.addView(button("◀", KeyEvent.KEYCODE_DPAD_LEFT), LinearLayout.LayoutParams(dp(50), dp(46)))
        middle.addView(spacer, LinearLayout.LayoutParams(dp(36), dp(46)))
        middle.addView(button("▶", KeyEvent.KEYCODE_DPAD_RIGHT), LinearLayout.LayoutParams(dp(50), dp(46)))
        dpad.addView(middle)
        dpad.addView(button("▼", KeyEvent.KEYCODE_DPAD_DOWN), LinearLayout.LayoutParams(dp(50), dp(46)))
        add(dpad, Gravity.START or Gravity.BOTTOM, 148, 148, 14)

        val actionPad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        top.addView(button("X", KeyEvent.KEYCODE_BUTTON_X), LinearLayout.LayoutParams(dp(52), dp(48)))
        top.addView(button("Y", KeyEvent.KEYCODE_BUTTON_Y), LinearLayout.LayoutParams(dp(52), dp(48)))
        bottom.addView(button("B", KeyEvent.KEYCODE_BUTTON_B), LinearLayout.LayoutParams(dp(52), dp(48)))
        bottom.addView(button("A", KeyEvent.KEYCODE_BUTTON_A), LinearLayout.LayoutParams(dp(52), dp(48)))
        actionPad.addView(top)
        actionPad.addView(bottom)
        add(actionPad, Gravity.END or Gravity.BOTTOM, 118, 108, 14)

        val systemPad = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        systemPad.addView(button("SELECT", KeyEvent.KEYCODE_BUTTON_SELECT, 11f), LinearLayout.LayoutParams(dp(74), dp(38)))
        systemPad.addView(button("START", KeyEvent.KEYCODE_BUTTON_START, 11f), LinearLayout.LayoutParams(dp(74), dp(38)))
        add(systemPad, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM, 160, 44, 10)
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
