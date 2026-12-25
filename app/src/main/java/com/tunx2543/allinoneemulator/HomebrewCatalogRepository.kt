package com.tunx2543.allinoneemulator

import android.net.Uri
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.ZipInputStream

internal data class HomebrewGame(
    val id: String,
    val title: String,
    val fileName: String,
    val platform: String,
    val url: String,
    val license: String,
    val source: String,
    val developer: String = "",
    val summary: String = "",
    val catalogLabel: String = "Starter",
    val sizeBytes: Long = 0L,
    val isArchive: Boolean = false,
    val imageUrls: List<String> = emptyList(),
    val genre: String = ""
) {
    val imageUrl: String? get() = imageUrls.firstOrNull()
}

internal data class HomebrewHubPage(
    val games: List<HomebrewGame>,
    val currentPage: Int,
    val totalPages: Int,
    val totalResults: Int
)

internal data class CatalogLoadResult(
    val games: List<HomebrewGame>,
    val hubTotalResults: Int,
    val hubPage: Int,
    val hubTotalPages: Int,
    val pspCount: Int,
    val retroBrewsCount: Int,
    val sourcesSucceeded: List<String>,
    val errors: List<String>
)

internal val STARTER_HOMEBREW_GAMES = listOf(
    HomebrewGame(
        id = "starter_tobudx",
        title = "Tobu Tobu Girl Deluxe",
        fileName = "tobudx.gb",
        platform = "Game Boy Color",
        url = "https://raw.githubusercontent.com/mxmgorin/oxgbc/main/crates/web/assets/tobudx.gb",
        license = "MIT / CC BY 4.0",
        source = "https://github.com/SimonLarsen/tobutobugirl-dx",
        developer = "Simon Larsen",
        summary = "เกมกระโดดขึ้นตึกสุดคลาสสิกสำหรับ Game Boy / GBC",
        catalogLabel = "Starter",
        genre = "Platformer"
    ),
    HomebrewGame(
        id = "starter_libbet",
        title = "Libbet and the Magic Floor",
        fileName = "libbet.gb",
        platform = "Game Boy",
        url = "https://raw.githubusercontent.com/mxmgorin/oxgbc/main/crates/web/assets/libbet.gb",
        license = "Zlib",
        source = "https://github.com/pinobatch/libbet",
        developer = "Damian Yerrick",
        summary = "เกมพัซเซิลเขาวงกตสไตล์ Game Boy แท้",
        catalogLabel = "Starter",
        genre = "Puzzle"
    ),
    HomebrewGame(
        id = "starter_ucity",
        title = "µCity",
        fileName = "ucity.gbc",
        platform = "Game Boy Color",
        url = "https://raw.githubusercontent.com/mxmgorin/oxgbc/main/crates/web/assets/ucity.gbc",
        license = "GPL-3.0-or-later",
        source = "https://github.com/AntonioND/ucity",
        developer = "Antonio Niño Díaz",
        summary = "เกมสร้างเมืองแบบ SimCity บน Game Boy Color",
        catalogLabel = "Starter",
        genre = "Simulation"
    ),
    HomebrewGame(
        id = "starter_geometrix",
        title = "Geometrix",
        fileName = "geometrix.gbc",
        platform = "Game Boy Color",
        url = "https://raw.githubusercontent.com/mxmgorin/oxgbc/main/crates/web/assets/geometrix.gbc",
        license = "GPL-3.0",
        source = "https://github.com/AntonioND/geometrix",
        developer = "Antonio Niño Díaz",
        summary = "เกมเรียงบล็อกพัซเซิลสำหรับ Game Boy Color",
        catalogLabel = "Starter",
        genre = "Puzzle"
    ),
    HomebrewGame(
        id = "starter_ucity_advance",
        title = "µCity Advance 1.0.3",
        fileName = "ucity-advance-v1.0.3.gba",
        platform = "Game Boy Advance",
        url = "https://github.com/AntonioND/ucity-advance/releases/download/v1.0.3/ucity-advance-v1.0.3.gba",
        license = "Open Source",
        source = "https://github.com/AntonioND/ucity-advance",
        developer = "Antonio Niño Díaz",
        summary = "เกมสร้างเมืองเวอร์ชัน Game Boy Advance กราฟิกสวยขึ้น",
        catalogLabel = "Starter",
        genre = "Simulation"
    )
)

private const val USER_AGENT = "All-in-One-Emulator/0.2"
private const val HH_API_BASE = "https://hh3.gbdev.io/api"
private const val RETROBREWS_GBA_BASE = "https://raw.githubusercontent.com/retrobrews/gba-games/master"
private const val RETROBREWS_GBC_BASE = "https://raw.githubusercontent.com/retrobrews/gbc-games/master"
private val PSP_CATALOG_URLS = listOf(
    "https://pspdev.github.io/homebrew/catalog.json",
    "https://chriopter.github.io/pspdx-catalog/catalog.json"
)

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}

private fun httpGetText(urlString: String, readTimeoutMs: Int = 25000): String {
    val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = readTimeoutMs
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", USER_AGENT)
        setRequestProperty("Accept", "application/json, application/xml, text/xml, */*")
    }
    try {
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            error("HTTP $code")
        }
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private fun encodeUrlPath(path: String): String =
    path.trimStart('.', '/').split('/').filter { it.isNotEmpty() }.joinToString("/") { Uri.encode(it) }

private fun safeFileName(raw: String, fallback: String): String =
    raw.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { fallback }

private fun normalizeHhPlatform(raw: String): String? = when (raw.trim().uppercase(Locale.US)) {
    "GB" -> "Game Boy"
    "GBC" -> "Game Boy Color"
    "GBA" -> "Game Boy Advance"
    else -> null
}

private fun hhPlatformParam(filterPlatform: String): String? = when (filterPlatform) {
    "Game Boy" -> "GB"
    "Game Boy Color" -> "GBC"
    "Game Boy Advance" -> "GBA"
    else -> null
}

internal suspend fun fetchHomebrewHubPage(
    platformFilter: String = "ทั้งหมด",
    query: String = "",
    page: Int = 1,
    pageElements: Int = 24
): HomebrewHubPage = withContext(Dispatchers.IO) {
    val params = mutableListOf(
        "typetag=game",
        "page=$page",
        "page_elements=$pageElements"
    )
    hhPlatformParam(platformFilter)?.let { params.add("platform=$it") }
    if (query.isNotBlank()) params.add("title=${Uri.encode(query.trim())}")

    val json = JSONObject(httpGetText("$HH_API_BASE/search?${params.joinToString("&")}"))
    val entries = json.optJSONArray("entries") ?: return@withContext HomebrewHubPage(emptyList(), page, 1, 0)
    val results = mutableListOf<HomebrewGame>()

    for (i in 0 until entries.length()) {
        val item = entries.optJSONObject(i) ?: continue
        val slug = item.optString("slug").takeIf { it.isNotBlank() } ?: continue
        val title = item.optString("title").ifBlank { slug }
        val platformRaw = item.optString("platform")
        val files = item.optJSONArray("files") ?: continue

        var chosenFile: String? = null
        for (j in 0 until files.length()) {
            val fileObj = files.optJSONObject(j) ?: continue
            val name = fileObj.optString("filename")
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            if (ext in setOf("gb", "gbc", "gba")) {
                if (fileObj.optBoolean("default", false) || chosenFile == null) {
                    chosenFile = name
                    if (fileObj.optBoolean("default", false)) break
                }
            }
        }
        val fileName = chosenFile ?: continue
        val platform = normalizeHhPlatform(platformRaw) ?: platformFor(fileName) ?: continue
        val license = item.optString("license").ifBlank { "Homebrew" }
        val developer = item.optString("developer")
        val source = item.optString("repository").ifBlank { "https://hh.gbdev.io/game/$slug" }
        val tagsArr = item.optJSONArray("tags")
        val allTags = buildList {
            if (tagsArr != null) {
                for (k in 0 until tagsArr.length()) {
                    val t = tagsArr.optString(k)
                    if (t.isNotBlank()) add(t)
                }
            }
        }
        val genre = allTags.firstOrNull {
            val lower = it.lowercase(Locale.US)
            lower !in setOf("open source", "homebrew", "game", "freeware", "gb", "gbc", "gba")
        }.orEmpty()
        val tags = allTags.take(3).joinToString(" • ")

        val screenshotsArr = item.optJSONArray("screenshots")
        val imageUrls = buildList {
            if (screenshotsArr != null) {
                for (s in 0 until screenshotsArr.length()) {
                    val shot = screenshotsArr.optString(s)
                    val ext = shot.substringAfterLast('.', "").lowercase(Locale.US)
                    if (shot.isNotBlank() && ext in setOf("png", "jpg", "jpeg", "gif", "webp")) {
                        val url = if (shot.startsWith("https://")) shot
                        else "$HH_API_BASE/entry/${Uri.encode(slug)}/${encodeUrlPath(shot)}"
                        add(url)
                    }
                }
            }
        }

        val romUrl = "$HH_API_BASE/entry/${Uri.encode(slug)}/${encodeUrlPath(fileName)}"
        results.add(
            HomebrewGame(
                id = "hh_$slug",
                title = title,
                fileName = fileName.substringAfterLast('/'),
                platform = platform,
                url = romUrl,
                license = license,
                source = source,
                developer = developer,
                summary = tags,
                catalogLabel = "Homebrew Hub",
                imageUrls = imageUrls,
                genre = genre
            )
        )
    }

    HomebrewHubPage(
        games = results,
        currentPage = json.optInt("page_current", page),
        totalPages = json.optInt("page_total", 1),
        totalResults = json.optInt("results", results.size)
    )
}

internal suspend fun fetchRetroBrewsList(platform: String): List<HomebrewGame> = withContext(Dispatchers.IO) {
    val baseUrl = when (platform) {
        "Game Boy Advance" -> RETROBREWS_GBA_BASE
        "Game Boy Color" -> RETROBREWS_GBC_BASE
        else -> return@withContext emptyList()
    }
    val xmlText = httpGetText("$baseUrl/gamelist.xml")
    val games = mutableListOf<HomebrewGame>()
    val parser = Xml.newPullParser()
    parser.setInput(xmlText.reader())

    var inGame = false
    var currentTag = ""
    var path = ""
    var name = ""
    var developer = ""
    var desc = ""
    var imagePath = ""
    var genre = ""

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> {
                currentTag = parser.name.lowercase(Locale.US)
                if (currentTag == "game") {
                    inGame = true
                    path = ""
                    name = ""
                    developer = ""
                    desc = ""
                    imagePath = ""
                    genre = ""
                }
            }
            XmlPullParser.TEXT -> {
                if (inGame) {
                    val text = parser.text?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        when (currentTag) {
                            "path" -> path += text
                            "name" -> name += text
                            "developer" -> developer += text
                            "desc" -> desc += text
                            "image" -> imagePath += text
                            "genre" -> genre += text
                        }
                    }
                }
            }
            XmlPullParser.END_TAG -> {
                val tag = parser.name.lowercase(Locale.US)
                if (tag == "game" && inGame) {
                    inGame = false
                    val cleanPath = path.trimStart('.', '/')
                    val fileName = cleanPath.substringAfterLast('/')
                    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
                    if (cleanPath.isNotBlank() && ext in setOf("gb", "gbc", "gba")) {
                        val resolvedPlatform = platformFor(fileName) ?: platform
                        val encoded = encodeUrlPath(cleanPath)
                        val title = name.ifBlank { fileName.substringBeforeLast('.') }
                        val cleanImage = imagePath.trim()
                        val images = if (cleanImage.isNotBlank()) {
                            val imgUrl = if (cleanImage.startsWith("https://")) cleanImage
                            else "$baseUrl/${encodeUrlPath(cleanImage)}"
                            listOf(imgUrl)
                        } else emptyList()
                        val cleanGenre = genre.trim().takeIf {
                            it.isNotBlank() && !it.equals(title, ignoreCase = true)
                        }.orEmpty()
                        games.add(
                            HomebrewGame(
                                id = "rb_${resolvedPlatform}_${fileName}",
                                title = title,
                                fileName = fileName,
                                platform = resolvedPlatform,
                                url = "$baseUrl/$encoded",
                                license = "Freeware / Homebrew",
                                source = if (platform == "Game Boy Advance") {
                                    "https://github.com/retrobrews/gba-games"
                                } else {
                                    "https://github.com/retrobrews/gbc-games"
                                },
                                developer = developer,
                                summary = desc.replace(Regex("\\s+"), " ").trim().take(120),
                                catalogLabel = "RetroBrews",
                                imageUrls = images,
                                genre = cleanGenre
                            )
                        )
                    }
                }
                currentTag = ""
            }
        }
        event = parser.next()
    }
    games
}

internal suspend fun fetchPspHomebrewCatalog(): List<HomebrewGame> = withContext(Dispatchers.IO) {
    val combined = LinkedHashMap<String, HomebrewGame>()
    var lastError: Exception? = null

    for (catalogUrl in PSP_CATALOG_URLS) {
        try {
            val json = JSONObject(httpGetText(catalogUrl, readTimeoutMs = 30000))
            val apps = json.optJSONArray("apps") ?: continue
            val catalogSource = if (catalogUrl.contains("pspdev")) "pspdev" else "PSPDX"

            for (i in 0 until apps.length()) {
                val app = apps.optJSONObject(i) ?: continue
                val category = app.optString("category").lowercase(Locale.US)
                if (category !in setOf("game", "games", "demo", "demos")) continue

                val id = app.optString("id").ifBlank { app.optString("name") }
                val title = app.optString("name")
                if (title.isBlank()) continue
                val releases = app.optJSONArray("releases") ?: continue

                var downloadUrl: String? = null
                var sizeBytes = 0L
                var isZip = false
                var targetFileName = ""

                for (r in 0 until releases.length()) {
                    val rel = releases.optJSONObject(r) ?: continue
                    val candidateUrl = rel.optString("url")
                    if (!candidateUrl.startsWith("https://")) continue
                    val cleanPath = candidateUrl.substringBefore('?').substringBefore('#')
                    val ext = cleanPath.substringAfterLast('.', "").lowercase(Locale.US)
                    if (ext in setOf("zip", "pbp", "iso", "cso")) {
                        downloadUrl = candidateUrl
                        sizeBytes = rel.optLong("size", 0L)
                        isZip = ext == "zip"
                        val rawName = cleanPath.substringAfterLast('/').ifBlank { "${safeFileName(title, "psp_game")}.$ext" }
                        targetFileName = if (isZip) "${rawName.substringBeforeLast('.')}.pbp" else rawName
                        break
                    }
                }
                val finalUrl = downloadUrl ?: continue
                if (combined.containsKey(id)) continue

                val baseDir = catalogUrl.substringBeforeLast('/') + "/"
                val mediaObj = app.optJSONObject("media")
                val imageUrls = buildList {
                    if (mediaObj != null) {
                        val shots = mediaObj.optJSONArray("screenshots")
                        if (shots != null) {
                            for (s in 0 until shots.length()) {
                                val raw = shots.optString(s)
                                val ext = raw.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.US)
                                if (raw.isNotBlank() && ext in setOf("png", "jpg", "jpeg", "webp")) {
                                    add(if (raw.startsWith("https://")) raw else baseDir + raw.trimStart('/'))
                                }
                            }
                        }
                        val icon = mediaObj.optString("icon")
                        if (icon.isNotBlank()) {
                            val ext = icon.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.US)
                            if (ext in setOf("png", "jpg", "jpeg", "webp")) {
                                val iconUrl = if (icon.startsWith("https://")) icon else baseDir + icon.trimStart('/')
                                if (iconUrl !in this) add(iconUrl)
                            }
                        }
                    }
                }
                val tagsArr = app.optJSONArray("tags")
                val genre = buildList {
                    if (tagsArr != null) {
                        for (k in 0 until tagsArr.length()) {
                            val t = tagsArr.optString(k)
                            if (t.isNotBlank()) add(t)
                        }
                    }
                }.firstOrNull().orEmpty().ifBlank { if (category.startsWith("demo")) "Demo" else "Game" }

                val license = app.optString("license").ifBlank { "Homebrew" }
                val developer = app.optString("author")
                val summary = app.optString("summary").ifBlank { app.optString("description") }
                    .replace(Regex("\\s+"), " ").trim().take(160)
                val source = app.optString("source").ifBlank { "https://pspdev.github.io/homebrew/" }

                combined[id] = HomebrewGame(
                    id = "psp_$id",
                    title = title,
                    fileName = safeFileName(targetFileName, "psp_game.pbp"),
                    platform = "PSP",
                    url = finalUrl,
                    license = license,
                    source = source,
                    developer = developer,
                    summary = summary,
                    catalogLabel = catalogSource,
                    sizeBytes = sizeBytes,
                    isArchive = isZip,
                    imageUrls = imageUrls,
                    genre = genre
                )
            }
        } catch (e: Exception) {
            lastError = e
        }
    }

    if (combined.isEmpty() && lastError != null) throw lastError
    combined.values.sortedBy { it.title.lowercase(Locale.US) }
}

internal suspend fun loadAllOnlineCatalogs(): CatalogLoadResult = coroutineScope {
    val errors = mutableListOf<String>()
    val sourcesSucceeded = mutableListOf<String>()

    val gbaRetroDeferred = async { runCatching { fetchRetroBrewsList("Game Boy Advance") } }
    val gbcRetroDeferred = async { runCatching { fetchRetroBrewsList("Game Boy Color") } }
    val hubGbDeferred = async { runCatching { fetchHomebrewHubPage(platformFilter = "Game Boy", page = 1, pageElements = 24) } }
    val hubGbcDeferred = async { runCatching { fetchHomebrewHubPage(platformFilter = "Game Boy Color", page = 1, pageElements = 24) } }
    val hubGbaDeferred = async { runCatching { fetchHomebrewHubPage(platformFilter = "Game Boy Advance", page = 1, pageElements = 24) } }
    val pspDeferred = async { runCatching { fetchPspHomebrewCatalog() } }

    val gbaRetro = gbaRetroDeferred.await()
    val gbcRetro = gbcRetroDeferred.await()
    val hubGb = hubGbDeferred.await()
    val hubGbc = hubGbcDeferred.await()
    val hubGba = hubGbaDeferred.await()
    val psp = pspDeferred.await()

    val merged = LinkedHashMap<String, HomebrewGame>()
    fun mergeEntry(game: HomebrewGame) {
        val key = "${game.platform}:${game.fileName.lowercase(Locale.US)}"
        val existing = merged[key]
        if (existing == null) {
            merged[key] = game
        } else if (existing.imageUrls.isEmpty() && game.imageUrls.isNotEmpty()) {
            merged[key] = existing.copy(
                imageUrls = game.imageUrls,
                genre = existing.genre.ifBlank { game.genre },
                summary = existing.summary.ifBlank { game.summary },
                developer = existing.developer.ifBlank { game.developer }
            )
        } else if (existing.genre.isBlank() && game.genre.isNotBlank()) {
            merged[key] = existing.copy(genre = game.genre)
        }
    }

    STARTER_HOMEBREW_GAMES.forEach { mergeEntry(it) }

    var retroCount = 0
    gbaRetro.onSuccess { list ->
        retroCount += list.size
        if (list.isNotEmpty()) sourcesSucceeded.add("RetroBrews GBA (${list.size})")
        list.forEach { mergeEntry(it) }
    }.onFailure { errors.add("RetroBrews GBA: ${it.message}") }

    gbcRetro.onSuccess { list ->
        retroCount += list.size
        if (list.isNotEmpty()) sourcesSucceeded.add("RetroBrews GBC (${list.size})")
        list.forEach { mergeEntry(it) }
    }.onFailure { errors.add("RetroBrews GBC: ${it.message}") }

    var hubTotal = 0
    var hubMaxPages = 1
    listOf(
        "GB" to hubGb,
        "GBC" to hubGbc,
        "GBA" to hubGba
    ).forEach { (label, result) ->
        result.onSuccess { page ->
            hubTotal += page.totalResults
            hubMaxPages = maxOf(hubMaxPages, page.totalPages)
            if (page.games.isNotEmpty()) sourcesSucceeded.add("Homebrew Hub $label (${page.totalResults})")
            page.games.forEach { mergeEntry(it) }
        }.onFailure { errors.add("Homebrew Hub $label: ${it.message}") }
    }

    var pspCount = 0
    psp.onSuccess { list ->
        pspCount = list.size
        if (list.isNotEmpty()) sourcesSucceeded.add("PSP Homebrew (${list.size})")
        list.forEach { mergeEntry(it) }
    }.onFailure { errors.add("PSP Catalog: ${it.message}") }

    CatalogLoadResult(
        games = merged.values.toList(),
        hubTotalResults = hubTotal,
        hubPage = 1,
        hubTotalPages = hubMaxPages,
        pspCount = pspCount,
        retroBrewsCount = retroCount,
        sourcesSucceeded = sourcesSucceeded,
        errors = errors
    )
}

internal suspend fun downloadHomebrewToFile(game: HomebrewGame, filesDir: File): File = withContext(Dispatchers.IO) {
    if (!game.url.startsWith("https://")) error("ลิงก์ดาวน์โหลดต้องเป็น HTTPS เท่านั้น")

    val connection = (URL(game.url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20000
        readTimeout = 120000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", USER_AGENT)
    }

    try {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            error("ดาวน์โหลดไม่สำเร็จ (HTTP ${connection.responseCode})")
        }

        if (game.isArchive) {
            val safeFolder = safeFileName(game.fileName.substringBeforeLast('.'), "PSP_Homebrew")
            val root = File(filesDir, "psp_homebrew/$safeFolder").apply { mkdirs() }
            val existing = root.walkTopDown().firstOrNull { it.isFile && it.name.equals("EBOOT.PBP", ignoreCase = true) }
            if (existing != null && existing.length() > 1024L) return@withContext existing

            connection.inputStream.buffered().use { input ->
                extractPspZipStream(input, root)
            }
            root.walkTopDown().firstOrNull { it.isFile && it.name.equals("EBOOT.PBP", ignoreCase = true) }
                ?: error("ไม่พบ EBOOT.PBP ในไฟล์ ZIP ของเกมนี้")
        } else if (game.platform == "PSP" && game.fileName.endsWith(".pbp", ignoreCase = true)) {
            val safeFolder = safeFileName(game.fileName.substringBeforeLast('.'), "PSP_Homebrew")
            val dir = File(filesDir, "psp_homebrew/$safeFolder").apply { mkdirs() }
            val target = File(dir, "EBOOT.PBP")
            if (target.isFile && target.length() >= 1024L) return@withContext target
            writeStreamAtomically(connection.inputStream, target)
            target
        } else {
            val directory = File(filesDir, "homebrew").apply { mkdirs() }
            val target = File(directory, safeFileName(game.fileName, "game.gb"))
            if (target.isFile && target.length() >= 1024L) return@withContext target
            writeStreamAtomically(connection.inputStream, target)
            target
        }
    } finally {
        connection.disconnect()
    }
}

private fun writeStreamAtomically(input: InputStream, target: File) {
    val temp = File(target.parentFile, target.name + ".download")
    input.use { stream ->
        temp.outputStream().buffered().use { output -> stream.copyTo(output) }
    }
    if (!temp.isFile || temp.length() < 1024L) {
        temp.delete()
        error("ไฟล์เกมที่ได้รับไม่สมบูรณ์")
    }
    if (target.exists()) target.delete()
    if (!temp.renameTo(target)) {
        temp.copyTo(target, overwrite = true)
        temp.delete()
    }
}

internal fun extractPspZipStream(input: InputStream, root: File) {
    val rootPath = root.canonicalPath + File.separator
    var expanded = 0L
    ZipInputStream(input).use { zip ->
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
}
