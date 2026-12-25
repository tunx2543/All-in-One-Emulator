package com.tunx2543.allinoneemulator

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private data class GameFile(val name: String, val uri: Uri, val platform: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { EmulatorHome() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmulatorHome() {
    val context = LocalContext.current
    val games = remember { mutableStateListOf<GameFile>() }
    var search by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("นำเข้าไฟล์เกมที่คุณมีสิทธิ์ใช้งานได้จากปุ่ม +") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "เกมที่นำเข้า"
            val ext = name.substringAfterLast('.', "").lowercase()
            val platform = when (ext) {
                "iso", "cso" -> "PSP"
                "gb" -> "Game Boy"
                "gbc" -> "Game Boy Color"
                "gba" -> "Game Boy Advance"
                else -> "ไม่ทราบระบบ"
            }
            games.add(GameFile(name, uri, platform))
            notice = "นำเข้าแล้ว: $name"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("ALL-IN-ONE EMULATOR")
                        Text("คลังเกมพกพาของคุณ", style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = {
                    IconButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.Add, contentDescription = "นำเข้าเกม")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("แพลตฟอร์มที่วางแผนรองรับ", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("PSP", "Game Boy", "GBC", "GBA").forEach {
                    AssistChip(onClick = { notice = "เลือกตัวกรอง: $it" }, label = { Text(it) })
                }
            }
            OutlinedTextField(
                value = search, onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("ค้นหาเกมในเครื่อง") }
            )
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("คลังเกมของฉัน", style = MaterialTheme.typography.titleLarge)
                    Text("นำเข้า ISO / CSO / GB / GBC / GBA จากอุปกรณ์ Android")
                    Button(onClick = { picker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("นำเข้าไฟล์เกม")
                    }
                }
            }
            Text(notice, style = MaterialTheme.typography.bodySmall)
            if (games.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Gamepad, contentDescription = null, modifier = Modifier.size(48.dp))
                        Text("ยังไม่มีเกมในคลัง")
                        Text("เพิ่มไฟล์จากอุปกรณ์ของคุณ", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(games.filter { it.name.contains(search, ignoreCase = true) }) { game ->
                        ListItem(
                            headlineContent = { Text(game.name) },
                            supportingContent = { Text(game.platform) },
                            leadingContent = { Icon(Icons.Default.Gamepad, contentDescription = null) },
                            trailingContent = { Text("ยังไม่เชื่อม Core", style = MaterialTheme.typography.labelSmall) }
                        )
                        HorizontalDivider()
                    }
                }
            }
            Text(
                "หมายเหตุ: รุ่นเริ่มต้นนี้เป็นหน้าคลังและนำเข้าไฟล์ ยังไม่สามารถเปิดเล่นได้จนกว่าจะติดตั้งและทดสอบ Emulator Core จริง",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}
