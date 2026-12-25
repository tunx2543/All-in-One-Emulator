package com.tunx2543.allinoneemulator

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

private data class GameFile(
    val name: String,
    val uri: Uri,
    val platform: String,
    val favorite: Boolean = false,
    val imageUrl: String = "",
    val genre: String = ""
)

private const val PREFS = "game_library"
private const val LIBRARY_KEY = "games"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme { EmulatorHome() } }
    }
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
                add(
                    GameFile(
                        name = item.optString("name"),
                        uri = uri,
                        platform = item.optString("platform"),
                        favorite = item.optBoolean("favorite"),
                        imageUrl = item.optString("imageUrl"),
                        genre = item.optString("genre")
                    )
                )
            }
        }
    }

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ทั้งหมด") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var catalogSourceFilter by remember { mutableStateOf("ทั้งหมด") }
    var notice by remember { mutableStateOf("พร้อมดาวน์โหลด Core อัตโนมัติเมื่อเปิดเกมครั้งแรก") }
    var busy by remember { mutableStateOf(false) }
    var catalogLoading by remember { mutableStateOf(false) }
    var coreRevision by remember { mutableIntStateOf(0) }

    val catalogGames = remember {
        mutableStateListOf<HomebrewGame>().apply { addAll(STARTER_HOMEBREW_GAMES) }
    }
    var catalogSummary by remember { mutableStateOf("กำลังโหลดรายการเกมออนไลน์...") }
    var hubPage by remember { mutableIntStateOf(1) }
    var hubTotalPages by remember { mutableIntStateOf(1) }
    var hubTotalResults by remember { mutableIntStateOf(0) }
    var activeOnlineQuery by remember { mutableStateOf("") }
    var previewGame by remember { mutableStateOf<HomebrewGame?>(null) }

    fun coreInstalled(platform: String): Boolean {
        coreRevision
        val name = coreSpec(platform)?.second ?: return false
        return File(context.filesDir, "cores/$name").isFile
    }

    fun persist() {
        val json = JSONArray()
        games.forEach { game ->
            json.put(
                JSONObject()
                    .put("name", game.name)
                    .put("uri", game.uri.toString())
                    .put("platform", game.platform)
                    .put("favorite", game.favorite)
                    .put("imageUrl", game.imageUrl)
                    .put("genre", game.genre)
            )
        }
        prefs.edit().putString(LIBRARY_KEY, json.toString()).apply()
    }

    fun backfillLibraryArtwork() {
        var changed = false
        for (i in games.indices) {
            val current = games[i]
            if (current.imageUrl.isBlank() || current.genre.isBlank()) {
                val match = catalogGames.firstOrNull {
                    it.platform == current.platform && it.fileName.equals(current.name, ignoreCase = true)
                }
                if (match != null) {
                    val newImage = current.imageUrl.ifBlank { match.imageUrl.orEmpty() }
                    val newGenre = current.genre.ifBlank { match.genre }
                    if (newImage != current.imageUrl || newGenre != current.genre) {
                        games[i] = current.copy(imageUrl = newImage, genre = newGenre)
                        changed = true
                    }
                }
            }
        }
        if (changed) persist()
    }

    fun mergeCatalogGames(incoming: List<HomebrewGame>) {
        val existingKeys = catalogGames.mapTo(mutableSetOf()) { "${it.platform}:${it.fileName.lowercase(Locale.US)}" }
        incoming.forEach { game ->
            val key = "${game.platform}:${game.fileName.lowercase(Locale.US)}"
            if (existingKeys.add(key)) catalogGames.add(game)
        }
    }

    fun refreshAllCatalogs() {
        if (catalogLoading) return
        catalogLoading = true
        activeOnlineQuery = ""
        scope.launch {
            try {
                val result = loadAllOnlineCatalogs()
                catalogGames.clear()
                catalogGames.addAll(result.games)
                backfillLibraryArtwork()
                hubPage = result.hubPage
                hubTotalPages = result.hubTotalPages
                hubTotalResults = result.hubTotalResults
                catalogSummary = if (result.sourcesSucceeded.isNotEmpty()) {
                    "ออนไลน์ ${result.games.size} เกม (${result.sourcesSucceeded.joinToString(" • ")})"
                } else {
                    "โหลดออนไลน์ไม่ได้ แสดงเกมเริ่มต้น ${STARTER_HOMEBREW_GAMES.size} เกม"
                }
                if (result.errors.isNotEmpty() && result.sourcesSucceeded.isEmpty()) {
                    notice = "โหลดคลังเกมออนไลน์ไม่สำเร็จ กรุณาตรวจสอบอินเทอร์เน็ต"
                }
            } finally {
                catalogLoading = false
            }
        }
    }

    fun loadMoreFromHub(query: String = activeOnlineQuery, resetPage: Boolean = false) {
        if (catalogLoading) return
        catalogLoading = true
        val targetPage = if (resetPage) 1 else hubPage + 1
        val targetPlatform = if (filter == "PSP") "ทั้งหมด" else filter
        scope.launch {
            try {
                val pageResult = fetchHomebrewHubPage(
                    platformFilter = targetPlatform,
                    query = query,
                    page = targetPage,
                    pageElements = 30
                )
                activeOnlineQuery = query
                hubPage = pageResult.currentPage
                hubTotalPages = pageResult.totalPages
                hubTotalResults = pageResult.totalResults
                val before = catalogGames.size
                mergeCatalogGames(pageResult.games)
                backfillLibraryArtwork()
                val added = catalogGames.size - before
                notice = if (query.isNotBlank()) {
                    "ค้นหาออนไลน์ \"$query\" พบ ${pageResult.totalResults} เกม (เพิ่มในรายการ $added เกม)"
                } else {
                    "โหลดเพิ่มจาก Homebrew Hub หน้า $hubPage/$hubTotalPages (เพิ่ม $added เกม)"
                }
                catalogSummary = "รวมในรายการ ${catalogGames.size} เกม • Homebrew Hub มีทั้งหมด ${pageResult.totalResults} เกม"
            } catch (error: Exception) {
                notice = "โหลดเกมเพิ่มไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}"
            } finally {
                catalogLoading = false
            }
        }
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
                    val safeName = archiveName.substringBeforeLast(".")
                        .replace(Regex("[^A-Za-z0-9._-]"), "_")
                        .ifBlank { "PSP_Homebrew" }
                    val root = File(context.filesDir, "psp_homebrew/$safeName").apply { mkdirs() }
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        extractPspZipStream(input.buffered(), root)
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

    fun downloadHomebrew(game: HomebrewGame) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                notice = if (game.isArchive) {
                    "กำลังดาวน์โหลดและแตกไฟล์ ${game.title} (PSP)..."
                } else {
                    "กำลังดาวน์โหลด ${game.title}..."
                }
                val file = downloadHomebrewToFile(game, context.filesDir)
                val uri = Uri.fromFile(file)
                val existingIdx = games.indexOfFirst { it.uri == uri }
                if (existingIdx < 0) {
                    games.add(
                        GameFile(
                            name = game.fileName,
                            uri = uri,
                            platform = game.platform,
                            imageUrl = game.imageUrl.orEmpty(),
                            genre = game.genre
                        )
                    )
                    persist()
                } else if (games[existingIdx].imageUrl.isBlank() && !game.imageUrl.isNullOrBlank()) {
                    games[existingIdx] = games[existingIdx].copy(
                        imageUrl = game.imageUrl.orEmpty(),
                        genre = games[existingIdx].genre.ifBlank { game.genre }
                    )
                    persist()
                }
                notice = "เพิ่ม ${game.title} เข้าในคลังแล้ว แตะเล่นเลยเพื่อเริ่มเกม"
            } catch (error: Exception) {
                notice = "ดาวน์โหลดไม่สำเร็จ: ${error.message ?: "ข้อผิดพลาด"}"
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

    LaunchedEffect(Unit) {
        File(context.filesDir, "homebrew").mkdirs()
        refreshAllCatalogs()
    }

    val platforms = listOf("ทั้งหมด", "PSP", "Game Boy", "Game Boy Color", "Game Boy Advance")
    val catalogSources = listOf("ทั้งหมด", "RetroBrews", "Homebrew Hub", "PSP Homebrew")

    val visibleGames = games.filter {
        it.name.contains(search, ignoreCase = true) &&
            (filter == "ทั้งหมด" || it.platform == filter) &&
            (!favoritesOnly || it.favorite)
    }

    val visibleCatalog by remember {
        derivedStateOf {
            catalogGames.filter { game ->
                val matchPlatform = filter == "ทั้งหมด" || game.platform == filter
                val matchSource = when (catalogSourceFilter) {
                    "ทั้งหมด" -> true
                    "RetroBrews" -> game.catalogLabel == "RetroBrews"
                    "Homebrew Hub" -> game.catalogLabel == "Homebrew Hub"
                    "PSP Homebrew" -> game.platform == "PSP"
                    else -> true
                }
                val matchQuery = search.isBlank() ||
                    game.title.contains(search, ignoreCase = true) ||
                    game.developer.contains(search, ignoreCase = true) ||
                    game.summary.contains(search, ignoreCase = true) ||
                    game.fileName.contains(search, ignoreCase = true)
                matchPlatform && matchSource && matchQuery
            }
        }
    }

    val openPicker = {
        runCatching { picker.launch(arrayOf("*/*")) }
            .onFailure { notice = "เปิดตัวเลือกไฟล์ไม่ได้ กรุณาลองใหม่" }
        Unit
    }

    @Composable
    fun CoreStatusCard() {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Core: PSP ${if (coreInstalled("PSP")) "พร้อม" else "โหลดเมื่อเปิด"} • GB/GBC ${if (coreInstalled("Game Boy")) "พร้อม" else "โหลดเมื่อเปิด"} • GBA ${if (coreInstalled("Game Boy Advance")) "พร้อม" else "โหลดเมื่อเปิด"}",
                    style = MaterialTheme.typography.labelMedium
                )
                Text(notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Text(catalogSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }

    @Composable
    fun LibraryHeaderControls() {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                platforms.forEach { item ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(item) },
                        modifier = Modifier.testTag("filter_$item")
                    )
                }
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    label = { Text("รายการโปรด") },
                    modifier = Modifier.testTag("filter_favorites")
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.weight(1f).testTag("search_input"),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    label = { Text("ค้นหาเกม (คลัง / ออนไลน์)") }
                )
                FilledTonalButton(
                    onClick = { loadMoreFromHub(query = search.trim(), resetPage = true) },
                    enabled = !catalogLoading && filter != "PSP",
                    modifier = Modifier.height(52.dp).testTag("online_search_button")
                ) {
                    Text("ค้นหาเพิ่ม")
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("คลังเกมของฉัน (${games.size})", style = MaterialTheme.typography.titleSmall)
                        Text("รองรับ ISO, CSO, PBP, ZIP, GB, GBC, GBA", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = openPicker,
                        enabled = !busy,
                        modifier = Modifier.testTag("import_game_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("นำเข้า")
                    }
                }
            }
        }
    }

    @Composable
    fun GameLibraryItem(game: GameFile) {
        ListItem(
            modifier = Modifier
                .clickable { launchGame(game) }
                .testTag("game_item_${game.name}"),
            headlineContent = { Text(game.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    GenreChipBadge(genre = game.genre, platform = game.platform)
                    Text(game.platform, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            },
            leadingContent = {
                GameThumbnail(
                    imageUrl = game.imageUrl,
                    title = game.name,
                    platform = game.platform,
                    genre = game.genre,
                    modifier = Modifier.size(width = 64.dp, height = 48.dp),
                    showFallbackLabel = false
                )
            },
            trailingContent = {
                Row {
                    IconButton(onClick = {
                        val index = games.indexOfFirst { it.uri == game.uri }
                        if (index >= 0) {
                            games[index] = games[index].copy(favorite = !games[index].favorite)
                            persist()
                        }
                    }) {
                        Icon(
                            if (game.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "รายการโปรด"
                        )
                    }
                    IconButton(onClick = {
                        games.removeAll { it.uri == game.uri }
                        persist()
                        notice = "ลบออกจากคลังแล้ว"
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "ลบเกม")
                    }
                }
            }
        )
        HorizontalDivider()
    }

    @Composable
    fun CatalogFilterHeader() {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "คลังเกมฟรีออนไลน์ (${visibleCatalog.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.ppsspp.org/gethomebrew/"))) },
                    modifier = Modifier.testTag("open_psp_catalog_button")
                ) {
                    Text("คลัง PPSSPP")
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                catalogSources.forEach { src ->
                    FilterChip(
                        selected = catalogSourceFilter == src,
                        onClick = { catalogSourceFilter = src },
                        label = { Text(src) },
                        modifier = Modifier.testTag("source_$src")
                    )
                }
            }
        }
    }

    @Composable
    fun CatalogGameCard(game: HomebrewGame) {
        val installed = games.firstOrNull { it.name.equals(game.fileName, ignoreCase = true) }
        val sizeText = formatFileSize(game.sizeBytes)
        Card(
            Modifier
                .fillMaxWidth()
                .clickable { previewGame = game }
                .testTag("catalog_card_${game.id}"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GameThumbnail(
                    imageUrl = game.imageUrl,
                    title = game.title,
                    platform = game.platform,
                    genre = game.genre,
                    summary = game.summary,
                    modifier = Modifier.size(width = 84.dp, height = 64.dp),
                    showFallbackLabel = true
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(game.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GenreChipBadge(game.genre, game.summary, game.platform)
                        Text(game.platform, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    val metaParts = buildList {
                        add(game.catalogLabel)
                        if (sizeText.isNotEmpty()) add(sizeText)
                        if (game.developer.isNotBlank()) add(game.developer)
                    }
                    Text(metaParts.joinToString(" • "), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (game.summary.isNotBlank()) {
                        Text(game.summary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Button(
                    onClick = {
                        if (installed != null) launchGame(installed) else downloadHomebrew(game)
                    },
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("homebrew_btn_${game.id}")
                ) {
                    if (installed == null) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("โหลด")
                    } else {
                        Text("เล่นเลย")
                    }
                }
            }
        }
    }

    @Composable
    fun LoadMoreFooter() {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (hubPage < hubTotalPages || hubTotalResults > catalogGames.size) {
                OutlinedButton(
                    onClick = { loadMoreFromHub() },
                    enabled = !catalogLoading,
                    modifier = Modifier.fillMaxWidth().testTag("load_more_hub_button")
                ) {
                    Text("โหลดเพิ่มจาก Homebrew Hub (หน้า $hubPage/$hubTotalPages • มีทั้งหมด $hubTotalResults เกม)")
                }
            }
            Text(
                "รวมเฉพาะเกม Homebrew / Open-Source ที่แจกจ่ายได้อย่างถูกกฎหมาย • เปิดเกมครั้งแรกจะโหลด Core อัตโนมัติ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }

    previewGame?.let { selected ->
        val installed = games.firstOrNull { it.name.equals(selected.fileName, ignoreCase = true) }
        GamePreviewDialog(
            game = selected,
            installed = installed != null,
            busy = busy,
            onDismiss = { previewGame = null },
            onPrimaryAction = {
                if (installed != null) launchGame(installed) else downloadHomebrew(selected)
            }
        )
    }

    Scaffold(topBar = {
        Column {
            TopAppBar(
                title = {
                    Column {
                        Text("ALL-IN-ONE EMULATOR")
                        Text("PSP / GB / GBC / GBA • คลังเกม Homebrew ออนไลน์", style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { refreshAllCatalogs() },
                        enabled = !catalogLoading,
                        modifier = Modifier.testTag("refresh_catalog_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "รีเฟรชคลังเกม")
                    }
                    IconButton(
                        onClick = openPicker,
                        modifier = Modifier.testTag("topbar_import_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "นำเข้าเกม")
                    }
                }
            )
            if (busy || catalogLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }) { padding ->
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (maxWidth >= 600.dp) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(
                        Modifier.weight(0.95f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LibraryHeaderControls()
                        if (visibleGames.isEmpty()) {
                            Card(Modifier.fillMaxWidth().weight(1f)) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                                        Icon(Icons.Default.Gamepad, contentDescription = null, modifier = Modifier.size(36.dp))
                                        Spacer(Modifier.height(6.dp))
                                        Text(if (games.isEmpty()) "ยังไม่มีเกมในคลัง" else "ไม่พบเกมที่ตรงกับการค้นหา")
                                        Text("เลือกดาวน์โหลดเกมทางขวา หรือกดนำเข้าไฟล์", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.weight(1f)) {
                                items(visibleGames, key = { it.uri.toString() }) { game ->
                                    GameLibraryItem(game)
                                }
                            }
                        }
                    }
                    LazyColumn(
                        Modifier.weight(1.05f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        item { CoreStatusCard() }
                        item { CatalogFilterHeader() }
                        if (visibleCatalog.isEmpty()) {
                            item {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(if (catalogLoading) "กำลังโหลดรายการเกม..." else "ไม่พบเกมที่ตรงกับตัวกรอง")
                                        Text("ลองเปลี่ยนตัวกรอง หรือกดค้นหาเพิ่ม / รีเฟรช", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        } else {
                            items(visibleCatalog, key = { it.id }) { game ->
                                CatalogGameCard(game)
                            }
                        }
                        item { LoadMoreFooter() }
                    }
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item { LibraryHeaderControls() }
                    item { CoreStatusCard() }
                    if (visibleGames.isEmpty()) {
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Gamepad, contentDescription = null, modifier = Modifier.size(36.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text(if (games.isEmpty()) "ยังไม่มีเกมในคลัง" else "ไม่พบเกมที่ตรงกับการค้นหา")
                                    Text("ดาวน์โหลดเกมฟรีจากรายการด้านล่างได้เลย", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    } else {
                        items(visibleGames, key = { it.uri.toString() }) { game ->
                            GameLibraryItem(game)
                        }
                    }
                    item { CatalogFilterHeader() }
                    items(visibleCatalog, key = { it.id }) { game ->
                        CatalogGameCard(game)
                    }
                    item { LoadMoreFooter() }
                }
            }
        }
    }
}
