package com.tunx2543.allinoneemulator

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

private data class GameFile(val name: String, val uri: Uri, val platform: String, val favorite: Boolean = false)
private data class HomebrewGame(val title: String, val fileName: String, val platform: String, val url: String, val license: String, val source: String)
private val HOME_BREW_GAMES = listOf(
    HomebrewGame("Tobu Tobu Girl Deluxe", "tobudx.gb", "Game Boy Color", "https://raw.githubusercontent.com/mxmgorin/oxgbc/main/crates/web/assets/tobudx.gb", "MIT / CC BY 4.0", "https://github.com/SimonLarsen/tobutobugirl-dx"),
    HomebrewGame("Libbet and the Magic Floor", "libbet.gb", "Game Boy", "https://raw.githubusercontent.com/mxmgorin/oxgbc/main/crates/web/assets/libbet.gb", "Zlib", "https://github.com/pinobatch/libbet"),
    HomebrewGame("µCity", "ucity.gbc", "Game Boy Color", "https://raw.githubusercontent.com/mxmgorin/oxgbc/main/crates/web/assets/ucity.gbc", "GPL-3.0-or-later", "https://github.com/AntonioND/ucity"),
    HomebrewGame("Geometrix", "geometrix.gbc", "Game Boy Color", "https://raw.githubusercontent.com/mxmgorin/oxgbc/main/crates/web/assets/geometrix.gbc", "GPL-3.0", "https://github.com/AntonioND/geometrix"),
    HomebrewGame("µCity Advance 1.0.3", "ucity-advance-v1.0.3.gba", "Game Boy Advance", "https://github.com/AntonioND/ucity-advance/releases/download/v1.0.3/ucity-advance-v1.0.3.gba", "Free / open-source project", "https://github.com/AntonioND/ucity-advance")
)

private const val PREFS = "game_library"
private const val LIBRARY_KEY = "games"

private fun coreSpec(platform: String): Pair<String, String>? = when (platform) {
    "PSP" -> "ppsspp" to "libppsspp_libretro_android.so"
    "Game Boy", "Game Boy Color" -> "gambatte" to "libgambatte_libretro_android.so"
    "Game Boy Advance" -> "mgba" to "libmgba_libretro_android.so"
    else -> null
}

private fun isCompatibleAndroidCore(file: File): Boolean {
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
        header[3] != 'F'.code.toByte()) return false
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
        setRequestProperty("User-Agent", "All-in-One-Emulator/0.1")
        setRequestProperty("Accept", "application/vnd.github+json")
    }
    try {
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
        setRequestProperty("User-Agent", "All-in-One-Emulator/0.1")
    }
    try {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            error("ดาวน์โหลด PSP asset ไม่สำเร็จ (HTTP ${connection.responseCode})")
        }
        connection.inputStream.use { input -> temp.outputStream().buffered().use { output -> input.copyTo(output) } }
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

private suspend fun downloadPpssppAssets(filesDir: File) = withContext(Dispatchers.IO) {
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

private suspend fun downloadCore(platform: String, filesDir: File): File = withContext(Dispatchers.IO) {
    val spec = coreSpec(platform) ?: error("ไม่รองรับระบบนี้")
    val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: error("ตรวจสอบ CPU ของเครื่องไม่ได้")
    val url = URL("https://buildbot.libretro.com/nightly/android/latest/$abi/${spec.first}_libretro_android.so.zip")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 60000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "All-in-One-Emulator/0.1")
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { EmulatorHome() } }
    }
}

private fun platformFor(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
    "iso", "cso", "pbp" -> "PSP"
    "gb" -> "Game Boy"
    "gbc" -> "Game Boy Color"
    "gba" -> "Game Boy Advance"
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmulatorHome() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    val games = remember {
        mutableStateListOf<GameFile>().apply {
            val stored = runCatching { JSONArray(prefs.getString(LIBRARY_KEY, "[]")) }.getOrNull()
            if (stored != null) for (i in 0 until stored.length()) {
                val item = stored.optJSONObject(i) ?: continue
                val uri = runCatching { Uri.parse(item.optString("uri")) }.getOrNull() ?: continue
                add(GameFile(item.optString("name"), uri, item.optString("platform"), item.optBoolean("favorite")))
            }
        }
    }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ทั้งหมด") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var showHomebrew by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("พร้อมดาวน์โหลด Core อัตโนมัติเมื่อเปิดเกมครั้งแรก") }
    var busy by remember { mutableStateOf(false) }
    var coreRevision by remember { mutableIntStateOf(0) }

    fun coreInstalled(platform: String): Boolean {
        coreRevision
        val name = coreSpec(platform)?.second ?: return false
        return File(context.filesDir, "cores/$name").isFile
    }

    fun persist() {
        val json = JSONArray()
        games.forEach { game -> json.put(JSONObject().put("name", game.name).put("uri", game.uri.toString())
            .put("platform", game.platform).put("favorite", game.favorite)) }
        prefs.edit().putString(LIBRARY_KEY, json.toString()).apply()
    }

    fun launchGame(game: GameFile) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (!coreInstalled(game.platform)) {
                    notice = "กำลังดาวน์โหลด Emulator Core สำหรับ ${game.platform}..."
                    downloadCore(game.platform, context.filesDir)
                    coreRevision++
                }
                if (game.platform == "PSP") {
                    notice = "กำลังเตรียมไฟล์ระบบ PPSSPP สำหรับเกม PSP..."
                    downloadPpssppAssets(context.filesDir)
                }
                notice = "กำลังเปิด ${game.name}..."
                val intent = Intent(context, GameActivity::class.java)
                    .setData(game.uri)
                    .putExtra(GameActivity.EXTRA_PLATFORM, game.platform)
                    .putExtra(GameActivity.EXTRA_GAME_NAME, game.name)
                context.startActivity(intent)
                notice = "เปิดเกมแล้ว: ${game.name}"
            } catch (error: Exception) {
                notice = "เปิดเกมไม่ได้: ${error.message ?: "ข้อผิดพลาด"}"
            } finally {
                busy = false
            }
        }
    }

    fun importPspHomebrewZip(uri: Uri, archiveName: String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                notice = "กำลังแตกไฟล์ PSP Homebrew..."
                val eboot = withContext(Dispatchers.IO) {
                    val safeName = archiveName.substringBeforeLast(".").replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "PSP_Homebrew" }
                    val root = File(context.filesDir, "psp_homebrew/$safeName").apply { mkdirs() }
                    val rootPath = root.canonicalPath + File.separator
                    var expanded = 0L
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        ZipInputStream(input.buffered()).use { zip ->
                            while (true) {
                                val entry = zip.nextEntry ?: break
                                val output = File(root, entry.name).canonicalFile
                                if (!output.path.startsWith(rootPath) && output.path != root.canonicalPath) {
                                    error("ไฟล์ ZIP มีเส้นทางไม่ปลอดภัย")
                                }
                                if (entry.isDirectory) {
                                    output.mkdirs()
                                } else {
                                    output.parentFile?.mkdirs()
                                    output.outputStream().buffered().use { stream ->
                                        val buffer = ByteArray(8192)
                                        while (true) {
                                            val count = zip.read(buffer)
                                            if (count < 0) break
                                            expanded += count
                                            if (expanded > 512L * 1024L * 1024L) error("ไฟล์ PSP ZIP ใหญ่เกิน 512 MB")
                                            stream.write(buffer, 0, count)
                                        }
                                    }
                                }
                                zip.closeEntry()
                            }
                        }
                    } ?: error("อ่านไฟล์ ZIP ไม่ได้")
                    root.walkTopDown().firstOrNull { it.isFile && it.name.equals("EBOOT.PBP", ignoreCase = true) }
                        ?: error("ไม่พบ EBOOT.PBP ใน ZIP นี้")
                }
                val gameUri = Uri.fromFile(eboot)
                if (games.none { it.uri == gameUri }) {
                    games.add(GameFile("${archiveName.substringBeforeLast(".")}.pbp", gameUri, "PSP"))
                    persist()
                }
                notice = "เพิ่ม PSP Homebrew เข้าในคลังแล้ว: ${eboot.parentFile?.name}"
            } catch (error: Exception) {
                notice = "นำเข้า PSP ZIP ไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}"
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "game-file"
            if (name.substringAfterLast(".", "").equals("zip", ignoreCase = true)) {
                importPspHomebrewZip(uri, name)
            } else {
                val platform = platformFor(name)
                if (platform == null) notice = "ไฟล์นี้ยังไม่รองรับ: $name"
                else if (games.any { it.uri == uri }) notice = "ไฟล์นี้อยู่ในคลังแล้ว"
                else {
                    runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    games.add(GameFile(name, uri, platform))
                    persist()
                    notice = "เพิ่มเข้าในคลังแล้ว: $name"
                }
            }
        }
    }

    fun downloadHomebrew(game: HomebrewGame) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                notice = "กำลังดาวน์โหลด ${game.title}..."
                val file = withContext(Dispatchers.IO) {
                    val directory = File(context.filesDir, "homebrew").apply { mkdirs() }
                    val target = File(directory, game.fileName)
                    if (!target.isFile || target.length() < 1024L) {
                        val temp = File(directory, game.fileName + ".download")
                        val connection = (URL(game.url).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 20000
                            readTimeout = 90000
                            setRequestProperty("User-Agent", "All-in-One-Emulator/0.1")
                        }
                        try {
                            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                                error("ดาวน์โหลดไม่สำเร็จ (HTTP ${connection.responseCode})")
                            }
                            connection.inputStream.use { input ->
                                temp.outputStream().buffered().use { output -> input.copyTo(output) }
                            }
                            if (!temp.isFile || temp.length() < 1024L) error("ไฟล์เกมที่ได้รับไม่สมบูรณ์")
                            if (target.exists()) target.delete()
                            if (!temp.renameTo(target)) {
                                temp.copyTo(target, overwrite = true)
                                temp.delete()
                            }
                        } finally {
                            connection.disconnect()
                        }
                    }
                    target
                }
                val uri = Uri.fromFile(file)
                if (games.none { it.uri == uri }) {
                    games.add(GameFile(game.fileName, uri, game.platform))
                    persist()
                }
                notice = "เพิ่ม ${game.title} เข้าในคลังแล้ว แตะชื่อเกมเพื่อเล่น"
            } catch (error: Exception) {
                notice = "ดาวน์โหลดไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}"
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        val starterGamesNeedRepair = HOME_BREW_GAMES.any { game ->
            !File(context.filesDir, "homebrew/${game.fileName}").isFile || games.none { it.name == game.fileName }
        }
        if ((!prefs.getBoolean("starter_homebrew_installed_v1", false) || starterGamesNeedRepair) && !busy) {
            busy = true
            try {
                var installed = 0
                for (game in HOME_BREW_GAMES) {
                    val file = withContext(Dispatchers.IO) {
                        val directory = File(context.filesDir, "homebrew").apply { mkdirs() }
                        val target = File(directory, game.fileName)
                        if (!target.isFile || target.length() < 1024L) {
                            val temp = File(directory, game.fileName + ".download")
                            val connection = (URL(game.url).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 20000
                                readTimeout = 90000
                                setRequestProperty("User-Agent", "All-in-One-Emulator/0.1")
                            }
                            try {
                                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                                    error("${game.title}: HTTP ${connection.responseCode}")
                                }
                                connection.inputStream.use { input ->
                                    temp.outputStream().buffered().use { output -> input.copyTo(output) }
                                }
                                if (!temp.isFile || temp.length() < 1024L) error("${game.title}: ไฟล์ไม่สมบูรณ์")
                                if (target.exists()) target.delete()
                                if (!temp.renameTo(target)) {
                                    temp.copyTo(target, overwrite = true)
                                    temp.delete()
                                }
                            } finally {
                                connection.disconnect()
                            }
                        }
                        target
                    }
                    val uri = Uri.fromFile(file)
                    if (games.none { it.uri == uri }) {
                        games.add(GameFile(game.fileName, uri, game.platform))
                        persist()
                    }
                    installed++
                    notice = "ติดตั้งเกมฟรีอัตโนมัติแล้ว $installed/${HOME_BREW_GAMES.size}: ${game.title}"
                }
                prefs.edit().putBoolean("starter_homebrew_installed_v1", true).apply()
                notice = "ติดตั้งเกม Homebrew ฟรีครบ $installed เกมแล้ว แตะชื่อเกมเพื่อเล่น"
            } catch (error: Exception) {
                notice = "ติดตั้งเกมเริ่มต้นได้บางส่วน: ${error.message ?: "ตรวจสอบอินเทอร์เน็ต"} — เปิดคลังเกมฟรีเพื่อลองดาวน์โหลดอีกครั้ง"
            } finally {
                busy = false
            }
        }
    }

    val platforms = listOf("ทั้งหมด", "PSP", "Game Boy", "Game Boy Color", "Game Boy Advance")
    val visibleGames = games.filter {
        it.name.contains(search, ignoreCase = true) &&
            (filter == "ทั้งหมด" || it.platform == filter) && (!favoritesOnly || it.favorite)
    }

    if (showHomebrew) {
        AlertDialog(
            onDismissRequest = { showHomebrew = false },
            title = { Text("คลังเกม Homebrew ฟรี") },
            text = {
                Column(
                    Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HOME_BREW_GAMES.forEach { game ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(game.title, style = MaterialTheme.typography.titleSmall)
                                Text("${game.platform} • ${game.license}", style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { downloadHomebrew(game) }, enabled = !busy) { Text("ดาวน์โหลด") }
                                    TextButton(onClick = {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(game.source)))
                                    }) { Text("ที่มา") }
                                }
                            }
                        }
                    }
                    Text("PSP: เลือกเกม Homebrew และ Demo จากคลัง PPSSPP แล้วนำเข้าไฟล์ EBOOT.PBP หรือ ISO/CSO",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.ppsspp.org/gethomebrew/")))
                    }) { Text("เปิดคลัง PSP") }
                }
            },
            confirmButton = { TextButton(onClick = { showHomebrew = false }) { Text("ปิด") } }
        )
    }

    Scaffold(topBar = {
        TopAppBar(title = {
            Column {
                Text("ALL-IN-ONE EMULATOR")
                Text("คลังเกมพกพา", style = MaterialTheme.typography.labelSmall)
            }
        }, actions = {
            IconButton(onClick = { runCatching { picker.launch(arrayOf("*/*")) }.onFailure { notice = "เปิดตัวเลือกไฟล์ไม่ได้ กรุณาลองใหม่" } }) {
                Icon(Icons.Default.Add, contentDescription = "นำเข้าเกม")
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("ระบบเกม", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                platforms.forEach { item ->
                    FilterChip(selected = filter == item, onClick = { filter = item }, label = { Text(item) })
                }
                FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly }, label = { Text("รายการโปรด") })
            }
            OutlinedTextField(value = search, onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("ค้นหาเกมในคลัง") })
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("คลังเกมของฉัน", style = MaterialTheme.typography.titleLarge)
                        Text("${games.size} เกม • PSP / GB / GBC / GBA")
                    }
                    Button(onClick = { runCatching { picker.launch(arrayOf("*/*")) }.onFailure { notice = "เปิดตัวเลือกไฟล์ไม่ได้ กรุณาลองใหม่" } }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("นำเข้าไฟล์เกม")
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("เลือกเกมฟรีเพื่อเล่น", style = MaterialTheme.typography.titleLarge)
                    Text("แตะดาวน์โหลดที่เกมที่ต้องการ เกมจะเพิ่มเข้าคลังด้านล่างโดยอัตโนมัติ")
                    HOME_BREW_GAMES.forEach { game ->
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Row(
                                Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(game.title, style = MaterialTheme.typography.titleSmall)
                                    Text(game.platform, style = MaterialTheme.typography.labelSmall)
                                }
                                Button(onClick = { downloadHomebrew(game) }, enabled = !busy) {
                                    Text(if (games.any { it.name == game.fileName }) "อยู่ในคลังแล้ว" else "ดาวน์โหลด")
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.ppsspp.org/gethomebrew/"))) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("เลือกเกม Homebrew สำหรับ PSP") }
                    Text("เกม PSP ต้องดาวน์โหลดไฟล์ Homebrew/Demo แล้วกดนำเข้าไฟล์เกม", style = MaterialTheme.typography.bodySmall)
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Emulator Core", style = MaterialTheme.typography.titleMedium)
                    Text("ดาวน์โหลด Core จากเซิร์ฟเวอร์ Libretro ตาม CPU ของมือถือโดยอัตโนมัติ")
                    Text("สถานะ: PSP ${if (coreInstalled("PSP")) "พร้อม" else "ดาวน์โหลดเมื่อเปิด"} • GB/GBC ${if (coreInstalled("Game Boy")) "พร้อม" else "ดาวน์โหลดเมื่อเปิด"} • GBA ${if (coreInstalled("Game Boy Advance")) "พร้อม" else "ดาวน์โหลดเมื่อเปิด"}",
                        style = MaterialTheme.typography.labelSmall)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            Text(notice, style = MaterialTheme.typography.bodySmall)
            if (visibleGames.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Gamepad, contentDescription = null, modifier = Modifier.size(48.dp))
                        Text(if (games.isEmpty()) "ยังไม่มีเกมในคลัง" else "ไม่พบเกมที่ตรงกับการค้นหา")
                        Text("รองรับ ISO, CSO, GB, GBC และ GBA", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(visibleGames, key = { it.uri.toString() }) { game ->
                        ListItem(modifier = Modifier.clickable { launchGame(game) },
                            headlineContent = { Text(game.name, maxLines = 1) },
                            supportingContent = { Text("${game.platform} • แตะเพื่อเล่น") },
                            leadingContent = { Icon(Icons.Default.Gamepad, contentDescription = null) },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = {
                                        val index = games.indexOfFirst { it.uri == game.uri }
                                        if (index >= 0) { games[index] = games[index].copy(favorite = !games[index].favorite); persist() }
                                    }) {
                                        Icon(if (game.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = "รายการโปรด")
                                    }
                                    IconButton(onClick = {
                                        games.removeAll { it.uri == game.uri }
                                        persist()
                                        notice = "ลบออกจากคลังแล้ว"
                                    }) { Icon(Icons.Default.Delete, contentDescription = "ลบเกม") }
                                }
                            })
                        HorizontalDivider()
                    }
                }
            }
            Text("เปิดเกมครั้งแรกจะติดตั้ง Core ให้อัตโนมัติ ต้องเชื่อมต่ออินเทอร์เน็ต",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}
