package com.tunx2543.allinoneemulator

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

internal fun coreSpec(platform: String): Pair<String, String>? = when (platform) {
    "PSP" -> "ppsspp" to "libppsspp_libretro_android.so"
    "Game Boy", "Game Boy Color" -> "gambatte" to "libgambatte_libretro_android.so"
    "Game Boy Advance" -> "mgba" to "libmgba_libretro_android.so"
    else -> null
}

internal fun platformFor(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
    "iso", "cso", "pbp" -> "PSP"
    "gb" -> "Game Boy"
    "gbc" -> "Game Boy Color"
    "gba" -> "Game Boy Advance"
    else -> null
}

internal fun isCompatibleAndroidCore(file: File): Boolean {
    val header = ByteArray(20)
    val complete = FileInputStream(file).use { input ->
        var offset = 0
        while (offset < header.size) {
            val read = input.read(header, offset, header.size - offset)
            if (read < 0) break
            offset += read
        }
        offset == header.size
    }
    if (!complete || header[0] != 0x7f.toByte() ||
        header[1] != 'E'.code.toByte() || header[2] != 'L'.code.toByte() ||
        header[3] != 'F'.code.toByte()
    ) return false
    val machine = ByteBuffer.wrap(header, 18, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xffff
    val expected = when (Build.SUPPORTED_ABIS.firstOrNull()) {
        "arm64-v8a" -> 183
        "armeabi-v7a", "armeabi" -> 40
        "x86_64" -> 62
        "x86" -> 3
        else -> return false
    }
    return machine == expected
}

private fun fetchPpssppAssetIndex(apiUrl: String): JSONArray {
    val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 60000
        setRequestProperty("User-Agent", "All-in-One-Emulator/0.2")
        setRequestProperty("Accept", "application/vnd.github+json")
    }
    try {
        if (connection.responseCode == HttpURLConnection.HTTP_FORBIDDEN) {
            error("GitHub API เกินขีดจำกัดชั่วคราว (HTTP 403) กรุณาลองใหม่อีกครั้งภายหลัง")
        }
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            error("อ่านรายการ PSP assets ไม่สำเร็จ (HTTP ${connection.responseCode})")
        }
        return JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
    } finally {
        connection.disconnect()
    }
}

private fun downloadPpssppAssetFile(downloadUrl: String, destination: File) {
    if (destination.isFile && destination.length() > 0) return
    destination.parentFile?.mkdirs()
    val temp = File(destination.parentFile, destination.name + ".download")
    val connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 60000
        setRequestProperty("User-Agent", "All-in-One-Emulator/0.2")
    }
    try {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            error("ดาวน์โหลด PSP asset ไม่สำเร็จ (HTTP ${connection.responseCode})")
        }
        connection.inputStream.use { input ->
            temp.outputStream().buffered().use { output -> input.copyTo(output) }
        }
        if (!temp.isFile || temp.length() == 0L) error("ไฟล์ PSP asset ว่างเปล่า")
        if (destination.exists()) destination.delete()
        if (!temp.renameTo(destination)) {
            temp.copyTo(destination, overwrite = true)
            temp.delete()
        }
    } finally {
        connection.disconnect()
    }
}

internal suspend fun downloadPpssppAssets(filesDir: File) = withContext(Dispatchers.IO) {
    val target = File(filesDir, "system/PPSSPP")
    val installedMarker = File(target, ".assets-installed")
    if (installedMarker.isFile && File(target, "ppge_atlas.zim").isFile) return@withContext
    fun copyDirectory(apiUrl: String, outputDir: File) {
        outputDir.mkdirs()
        val entries = fetchPpssppAssetIndex(apiUrl)
        for (index in 0 until entries.length()) {
            val item = entries.getJSONObject(index)
            val name = item.optString("name")
            when (item.optString("type")) {
                "dir" -> copyDirectory(item.getString("url"), File(outputDir, name))
                "file" -> {
                    val downloadUrl = item.optString("download_url")
                    if (downloadUrl.startsWith("https://raw.githubusercontent.com/")) {
                        downloadPpssppAssetFile(downloadUrl, File(outputDir, name))
                    }
                }
            }
        }
    }
    copyDirectory("https://api.github.com/repos/hrydgard/ppsspp/contents/assets?ref=master", target)
    if (!File(target, "ppge_atlas.zim").isFile) error("ดาวน์โหลด PSP assets แล้วแต่ไม่พบ ppge_atlas.zim")
    installedMarker.writeText("source=hrydgard/ppsspp assets; ref=master")
}

internal suspend fun downloadCore(platform: String, filesDir: File): File = withContext(Dispatchers.IO) {
    val spec = coreSpec(platform) ?: error("ไม่รองรับระบบนี้")
    val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: error("ตรวจสอบ CPU ของเครื่องไม่ได้")
    val url = URL("https://buildbot.libretro.com/nightly/android/latest/$abi/${spec.first}_libretro_android.so.zip")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 60000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "All-in-One-Emulator/0.2")
    }
    try {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            error("ดาวน์โหลด Core ไม่สำเร็จ (HTTP ${connection.responseCode})")
        }
        val coreDir = File(filesDir, "cores").apply { mkdirs() }
        val target = File(coreDir, spec.second)
        val temp = File(coreDir, "${spec.second}.download")
        var extracted = false
        ZipInputStream(connection.inputStream.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name.substringAfterLast('/').removePrefix("lib") == spec.second.removePrefix("lib")) {
                    temp.outputStream().buffered().use { output -> zip.copyTo(output) }
                    extracted = true
                    break
                }
                zip.closeEntry()
            }
        }
        if (!extracted || !temp.isFile || temp.length() < 1024) {
            temp.delete()
            error("ไม่พบไฟล์ Core ใน ZIP ที่ดาวน์โหลด")
        }
        if (!isCompatibleAndroidCore(temp)) {
            temp.delete()
            error("Core ที่ดาวน์โหลดไม่ตรงกับ CPU ของมือถือ")
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        target
    } finally {
        connection.disconnect()
    }
}
