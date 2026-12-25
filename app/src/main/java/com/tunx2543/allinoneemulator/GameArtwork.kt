package com.tunx2543.allinoneemulator

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import java.util.Locale

internal data class GameGenreBadge(
    val labelTh: String,
    val icon: ImageVector
)

internal fun resolveGameGenre(genre: String, summary: String = "", platform: String = ""): GameGenreBadge {
    val haystack = "$genre $summary".lowercase(Locale.US)
    return when {
        "platform" in haystack || "jump" in haystack || "กระโดด" in haystack || "แพลตฟอร์ม" in haystack ->
            GameGenreBadge("แพลตฟอร์ม", Icons.Default.DirectionsRun)
        "puzzle" in haystack || "match" in haystack || "block" in haystack || "tetris" in haystack || "2048" in haystack || "พัซเซิล" in haystack || "เรียงบล็อก" in haystack ->
            GameGenreBadge("พัซเซิล", Icons.Default.Extension)
        "sim" in haystack || "city" in haystack || "builder" in haystack || "สร้างเมือง" in haystack ->
            GameGenreBadge("จำลอง/สร้างเมือง", Icons.Default.LocationCity)
        "rpg" in haystack || "role" in haystack || "dungeon" in haystack || "roguelike" in haystack ->
            GameGenreBadge("RPG", Icons.Default.AutoStories)
        "shoot" in haystack || "shmup" in haystack || "space" in haystack || "fps" in haystack || "ยิง" in haystack ->
            GameGenreBadge("ยิงปืน", Icons.Default.RocketLaunch)
        "rac" in haystack || "car" in haystack || "drive" in haystack || "แข่งรถ" in haystack ->
            GameGenreBadge("แข่งรถ", Icons.Default.DirectionsCar)
        "sport" in haystack || "soccer" in haystack || "football" in haystack || "golf" in haystack || "กีฬา" in haystack ->
            GameGenreBadge("กีฬา", Icons.Default.SportsSoccer)
        "music" in haystack || "rhythm" in haystack || "เพลง" in haystack ->
            GameGenreBadge("ดนตรี", Icons.Default.MusicNote)
        "adventure" in haystack || "zelda" in haystack || "quest" in haystack || "ผจญภัย" in haystack ->
            GameGenreBadge("ผจญภัย", Icons.Default.AutoStories)
        "strategy" in haystack || "tactic" in haystack || "board" in haystack || "card" in haystack || "chess" in haystack || "วางแผน" in haystack ->
            GameGenreBadge("วางแผน", Icons.Default.Extension)
        "action" in haystack || "fight" in haystack || "beat" in haystack || "แอคชัน" in haystack ->
            GameGenreBadge("แอคชัน", Icons.Default.SportsEsports)
        "arcade" in haystack || "อาร์เคด" in haystack ->
            GameGenreBadge("อาร์เคด", Icons.Default.VideogameAsset)
        "demo" in haystack || "เดโม" in haystack ->
            GameGenreBadge("เดโม", Icons.Default.Science)
        platform == "PSP" -> GameGenreBadge("เกม PSP", Icons.Default.SportsEsports)
        platform == "Game Boy Advance" -> GameGenreBadge("เกม GBA", Icons.Default.Gamepad)
        platform == "Game Boy Color" -> GameGenreBadge("เกม GBC", Icons.Default.Gamepad)
        else -> GameGenreBadge("เกมพกพา", Icons.Default.Gamepad)
    }
}

@Composable
internal fun GameThumbnail(
    imageUrl: String?,
    title: String,
    platform: String,
    genre: String,
    summary: String = "",
    modifier: Modifier = Modifier,
    showFallbackLabel: Boolean = true
) {
    val context = LocalContext.current
    val badge = remember(genre, summary, platform) { resolveGameGenre(genre, summary, platform) }
    val shape = RoundedCornerShape(8.dp)
    val containerColor = when (platform) {
        "PSP" -> MaterialTheme.colorScheme.primaryContainer
        "Game Boy Advance" -> MaterialTheme.colorScheme.secondaryContainer
        "Game Boy Color" -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = when (platform) {
        "PSP" -> MaterialTheme.colorScheme.onPrimaryContainer
        "Game Boy Advance" -> MaterialTheme.colorScheme.onSecondaryContainer
        "Game Boy Color" -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    @Composable
    fun FallbackPoster() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(4.dp)
            ) {
                Icon(
                    imageVector = badge.icon,
                    contentDescription = badge.labelTh,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
                if (showFallbackLabel) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = badge.labelTh,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    Box(modifier = modifier.clip(shape)) {
        if (imageUrl.isNullOrBlank()) {
            FallbackPoster()
        } else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "ภาพตัวอย่างเกม $title",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { FallbackPoster() },
                error = { FallbackPoster() }
            )
        }
    }
}

@Composable
internal fun GenreChipBadge(
    genre: String,
    summary: String = "",
    platform: String = ""
) {
    val badge = remember(genre, summary, platform) { resolveGameGenre(genre, summary, platform) }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = badge.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = badge.labelTh,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun GamePreviewDialog(
    game: HomebrewGame,
    installed: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    val context = LocalContext.current
    var imageIndex by remember(game.id) { mutableIntStateOf(0) }
    val shots = game.imageUrls
    val activeImage = shots.getOrNull(imageIndex)
    val badge = remember(game.genre, game.summary, game.platform) {
        resolveGameGenre(game.genre, game.summary, game.platform)
    }
    val sizeText = formatFileSize(game.sizeBytes)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(game.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                ) {
                    GameThumbnail(
                        imageUrl = activeImage,
                        title = game.title,
                        platform = game.platform,
                        genre = game.genre,
                        summary = game.summary,
                        modifier = Modifier.fillMaxSize(),
                        showFallbackLabel = true
                    )
                    if (shots.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.Center)
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FilledTonalIconButton(
                                onClick = { imageIndex = if (imageIndex == 0) shots.lastIndex else imageIndex - 1 },
                                modifier = Modifier.testTag("preview_prev_image")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "ภาพก่อนหน้า")
                            }
                            FilledTonalIconButton(
                                onClick = { imageIndex = (imageIndex + 1) % shots.size },
                                modifier = Modifier.testTag("preview_next_image")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "ภาพถัดไป")
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        ) {
                            Text(
                                "${imageIndex + 1}/${shots.size}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GenreChipBadge(game.genre, game.summary, game.platform)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            game.platform,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            game.catalogLabel,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (game.summary.isNotBlank()) {
                    Text(game.summary, style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("แนวเกม: ${badge.labelTh} สำหรับ ${game.platform}", style = MaterialTheme.typography.bodySmall)
                }
                val meta = buildList {
                    if (game.developer.isNotBlank()) add("ผู้พัฒนา: ${game.developer}")
                    if (game.license.isNotBlank()) add("สัญญาอนุญาต: ${game.license}")
                    if (sizeText.isNotEmpty()) add("ขนาด: $sizeText")
                }.joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (game.source.startsWith("https://")) {
                    TextButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(game.source))) },
                        modifier = Modifier.testTag("preview_source_button")
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ที่มา")
                    }
                }
                TextButton(onClick = onDismiss) { Text("ปิด") }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onPrimaryAction()
                },
                enabled = !busy,
                modifier = Modifier.testTag("preview_primary_button")
            ) {
                if (!installed) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ดาวน์โหลด")
                } else {
                    Text("เล่นเลย")
                }
            }
        }
    )
}
