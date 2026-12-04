package com.serhiy.mylists

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.TextUtils
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import androidx.compose.material.icons.automirrored.filled.List as ListIcon

// ---------- model / theme ----------

sealed class Screen {
    object Home : Screen()
    data class Editor(val t: Tbl?) : Screen()
    data class Records(val t: Tbl) : Screen()
    data class Form(val t: Tbl, val recId: Long?) : Screen()
}

val TYPES = listOf("text", "note", "image", "date", "link")

val PALETTE: List<Int> = listOf(
    0xFFB71C1C, 0xFFC2185B, 0xFF6A1B9A, 0xFF283593, 0xFF1565C0,
    0xFF00796B, 0xFF2E7D32, 0xFFEF6C00, 0xFF4E342E, 0xFF455A64
).map { it.toInt() }
val DEFAULT_COLOR = PALETTE[4]

fun Tbl.accent() = Color(if (color == 0) DEFAULT_COLOR else color)
fun onAccent(c: Color) = if (c.luminance() > 0.5f) Color.Black else Color.White

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Makes status bar icons dark or light so they stay readable on the current header colour. */
@Composable
fun StatusBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    SideEffect {
        val w = (view.context as Activity).window
        WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = darkIcons
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val db = Db(this)
        setContent { AppTheme { Surface(Modifier.fillMaxSize()) { App(db) } } }
    }
}

@Composable
fun App(db: Db) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var ver by remember { mutableIntStateOf(0) }
    BackHandler(screen != Screen.Home) {
        screen = when (val s = screen) {
            is Screen.Form -> Screen.Records(s.t)
            is Screen.Editor -> s.t?.let { Screen.Records(it) } ?: Screen.Home
            else -> Screen.Home
        }
    }
    when (val s = screen) {
        Screen.Home -> HomeScreen(db, ver, { screen = it }, { ver++ })
        is Screen.Editor -> TableEditorScreen(
            db, s.t,
            back = { screen = s.t?.let { Screen.Records(it) } ?: Screen.Home }
        ) { saved -> ver++; screen = if (saved != null) Screen.Records(saved) else Screen.Home }
        is Screen.Records -> RecordsScreen(db, s.t, ver) { screen = it }
        is Screen.Form -> FormScreen(db, s.t, s.recId) { ver++; screen = Screen.Records(s.t) }
    }
}

// ---------- home ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(db: Db, ver: Int, go: (Screen) -> Unit, changed: () -> Unit) {
    val tables = remember(ver) { db.tables() }
    var del by remember { mutableStateOf<Tbl?>(null) }
    val headerColor = MaterialTheme.colorScheme.primary
    val fg = MaterialTheme.colorScheme.onPrimary
    StatusBarIcons(headerColor.luminance() > 0.5f)
    Scaffold(
        topBar = {
            // Colourful header with icon and big title
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                    .background(headerColor)
                    .statusBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 28.dp)
            ) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(fg.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ListIcon, null, tint = fg, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "My Tables", style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold, color = fg
                )
                Text(
                    "${tables.size} table${if (tables.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodyLarge, color = fg.copy(alpha = 0.8f)
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { go(Screen.Editor(null)) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("New table") }
            )
        }
    ) { pad ->
        if (tables.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text(
                    "No tables yet.\nTap “New table” to create one.",
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                Modifier.padding(pad),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(tables, key = { it.id }) { t ->
                    Card(
                        onClick = { go(Screen.Records(t)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(t.accent()),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    t.name.take(1).uppercase(), color = onAccent(t.accent()),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Text(
                                t.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge
                            )
                            IconButton(onClick = { del = t }) { Icon(Icons.Default.Delete, "Delete table") }
                        }
                    }
                }
            }
        }
    }
    del?.let { t ->
        AlertDialog(
            onDismissRequest = { del = null },
            title = { Text("Delete table?") },
            text = { Text("“${t.name}” and all its records will be deleted.") },
            confirmButton = { TextButton(onClick = { db.deleteTable(t.id); del = null; changed() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("Cancel") } }
        )
    }
}

// ---------- create / edit table ----------

data class FieldDraft(val id: Long?, val name: String, val type: String, val origType: String? = null)

private val TEXT_LIKE = setOf("text", "note")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableEditorScreen(db: Db, editing: Tbl?, back: () -> Unit, done: (Tbl?) -> Unit) {
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var color by remember { mutableIntStateOf(editing?.let { if (it.color == 0) DEFAULT_COLOR else it.color } ?: DEFAULT_COLOR) }
    val fields = remember {
        mutableStateListOf<FieldDraft>().apply {
            if (editing != null) addAll(db.fields(editing.id).map { FieldDraft(it.id, it.name, it.type, it.type) })
            else add(FieldDraft(null, "", "text"))
        }
    }
    var removeAsk by remember { mutableStateOf<Int?>(null) }
    val swap = { a: Int, b: Int -> val x = fields[a]; fields[a] = fields[b]; fields[b] = x }
    val valid = name.isNotBlank() && fields.any { it.name.isNotBlank() } &&
            fields.none { it.id != null && it.name.isBlank() }
    StatusBarIcons(!isSystemInDarkTheme())
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (editing == null) "New table" else "Edit table") },
                navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    if (valid) {
                        val list = fields.filter { it.name.isNotBlank() }
                        if (editing == null) {
                            db.addTable(name.trim(), color, list.map { it.name.trim() to it.type })
                            done(null)
                        } else {
                            db.updateTable(editing.id, name.trim(), color, list.map { Triple(it.id, it.name.trim(), it.type) })
                            done(Tbl(editing.id, name.trim(), color))
                        }
                    }
                },
                containerColor = if (valid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                icon = { Icon(Icons.Default.Check, null) },
                text = { Text("Save") }
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text("Table name") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Text("Header colour", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(color)).padding(20.dp)
            ) {
                Text(
                    name.ifBlank { "Table name" }, style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, color = onAccent(Color(color))
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PALETTE.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { c ->
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(Color(c)).clickable { color = c },
                                contentAlignment = Alignment.Center
                            ) {
                                if (c == color) Icon(Icons.Default.Check, "Selected", tint = Color.White)
                            }
                        }
                    }
                }
            }
            Text("Fields", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            if (editing != null) Text(
                "Existing fields can be renamed or removed. Only Text and Note can be switched into each other; other types are fixed.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            fields.forEachIndexed { i, d ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Field ${i + 1}", Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(enabled = i > 0, onClick = { swap(i, i - 1) }) {
                                Icon(Icons.Default.KeyboardArrowUp, "Move up")
                            }
                            IconButton(enabled = i < fields.size - 1, onClick = { swap(i, i + 1) }) {
                                Icon(Icons.Default.KeyboardArrowDown, "Move down")
                            }
                            if (fields.size > 1) IconButton(onClick = { if (d.id != null) removeAsk = i else fields.removeAt(i) }) {
                                Icon(Icons.Default.Close, "Remove field")
                            }
                        }
                        OutlinedTextField(
                            value = d.name, onValueChange = { fields[i] = d.copy(name = it) },
                            label = { Text("Field name") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TYPES.forEach { ty ->
                                val o = d.origType
                                val locked = o != null && ty != o && !(o in TEXT_LIKE && ty in TEXT_LIKE)
                                FilterChip(
                                    selected = d.type == ty, enabled = !locked,
                                    onClick = { fields[i] = d.copy(type = ty) },
                                    label = { Text(ty.replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { fields.add(FieldDraft(null, "", "text")) }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Add field")
            }
            Spacer(Modifier.height(72.dp))
        }
    }
    removeAsk?.let { i ->
        AlertDialog(
            onDismissRequest = { removeAsk = null },
            title = { Text("Remove field?") },
            text = { Text("“${fields.getOrNull(i)?.name.orEmpty()}” and all its data will be deleted when you save.") },
            confirmButton = {
                TextButton(onClick = { if (i < fields.size) fields.removeAt(i); removeAsk = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removeAsk = null }) { Text("Cancel") } }
        )
    }
}

// ---------- records list ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordsScreen(db: Db, t: Tbl, ver: Int, go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val accent = t.accent()
    val fg = onAccent(accent)
    val fields = remember(t) { db.fields(t.id) }
    val recs = remember(t, ver) { db.records(t.id) }
    var q by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val shown = recs.filter { r -> q.isBlank() || r.values.values.any { it.contains(q, ignoreCase = true) } }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) ctx.contentResolver.openOutputStream(uri)?.use { it.write(toCsv(fields, shown).toByteArray()) }
    }
    StatusBarIcons(accent.luminance() > 0.5f)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { go(Screen.Home) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit table") }, onClick = { menu = false; go(Screen.Editor(t)) })
                        DropdownMenuItem(text = { Text("Export CSV") }, onClick = { menu = false; export.launch("${t.name}.csv") })
                        DropdownMenuItem(
                            text = { Text("Print") },
                            onClick = { menu = false; printHtml(ctx, t.name, toHtml(ctx, t, fields, shown)) }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = accent, titleContentColor = fg,
                    navigationIconContentColor = fg, actionIconContentColor = fg
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { go(Screen.Form(t, null)) }, containerColor = accent, contentColor = fg
            ) { Icon(Icons.Default.Add, "Add record") }
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(
                value = q, onValueChange = { q = it }, placeholder = { Text("Search") },
                singleLine = true, shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Default.Clear, "Clear") } },
                modifier = Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 4.dp)
            )
            Text(
                "${shown.size} record${if (shown.size == 1) "" else "s"}",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(shown, key = { it.id }) { r ->
                    val img = fields.firstOrNull { it.type == "image" }?.let { r.values[it.id] }.orEmpty()
                    val texts = fields.filter { it.type != "image" }
                        .mapNotNull { f -> r.values[f.id]?.takeIf { it.isNotBlank() }?.replace("\n", " ") }
                    Card(
                        onClick = { go(Screen.Form(t, r.id)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (img.isNotEmpty()) {
                                Thumb(ctx, img, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), ContentScale.Crop, 8)
                                Spacer(Modifier.width(12.dp))
                            }
                            Column {
                                Text(
                                    texts.firstOrNull() ?: "(empty)", style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                if (texts.size > 1) Text(
                                    texts.drop(1).joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- record form ----------

@Composable
fun FormScreen(db: Db, t: Tbl, recId: Long?, done: () -> Unit) {
    val ctx = LocalContext.current
    val accent = t.accent()
    val fg = onAccent(accent)
    val fields = remember(t) { db.fields(t.id) }
    val vals = remember {
        mutableStateMapOf<Long, String>().apply {
            if (recId != null) db.records(t.id).firstOrNull { it.id == recId }?.let { putAll(it.values) }
        }
    }
    var pickFor by remember { mutableStateOf<Long?>(null) }
    var confirmDel by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val f = pickFor
        if (uri != null && f != null) importImage(ctx, uri)?.let { vals[f] = it }
    }
    StatusBarIcons(accent.luminance() > 0.5f)
    Scaffold(
        topBar = {
            // Header: table colour background + big table title
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                    .background(accent)
                    .statusBarsPadding()
                    .padding(bottom = 24.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = done) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = fg) }
                    Spacer(Modifier.weight(1f))
                    if (recId != null) IconButton(onClick = { confirmDel = true }) {
                        Icon(Icons.Default.Delete, "Delete record", tint = fg)
                    }
                }
                Text(
                    if (recId == null) "NEW RECORD" else "RECORD",
                    style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Text(
                    t.name, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
                    color = fg, modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    db.saveRecord(t.id, recId, fields.associate { it.id to vals[it.id].orEmpty() })
                    done()
                },
                containerColor = accent, contentColor = fg,
                icon = { Icon(Icons.Default.Check, null) }, text = { Text("Save") }
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            fields.forEach { f ->
                val v = vals[f.id].orEmpty()
                when (f.type) {
                    "image" -> OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(f.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (v.isNotEmpty()) Thumb(
                                ctx, v,
                                Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(max = 280.dp).clip(RoundedCornerShape(12.dp)),
                                ContentScale.Fit, 2
                            )
                            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalButton(onClick = {
                                    pickFor = f.id
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) {
                                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp))
                                    Text(if (v.isEmpty()) "Choose photo" else "Change photo")
                                }
                                if (v.isNotEmpty()) TextButton(onClick = { vals[f.id] = "" }) { Text("Remove") }
                            }
                        }
                    }
                    "date" -> OutlinedCard(onClick = { pickDate(ctx, v) { vals[f.id] = it } }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    v.ifEmpty { "Select date" }, style = MaterialTheme.typography.bodyLarge,
                                    color = if (v.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (v.isNotEmpty()) IconButton(onClick = { vals[f.id] = "" }) { Icon(Icons.Default.Close, "Clear date") }
                            Icon(Icons.Default.DateRange, null)
                        }
                    }
                    "link" -> OutlinedTextField(
                        value = v, onValueChange = { vals[f.id] = it }, label = { Text(f.name) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        trailingIcon = { if (v.isNotBlank()) TextButton(onClick = { openLink(ctx, v) }) { Text("Open") } }
                    )
                    "note" -> OutlinedTextField(
                        value = v, onValueChange = { vals[f.id] = it }, label = { Text(f.name) },
                        minLines = 4, modifier = Modifier.fillMaxWidth()
                    )
                    else -> OutlinedTextField(
                        value = v, onValueChange = { vals[f.id] = it },
                        label = { Text(f.name) }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(Modifier.height(72.dp))
        }
    }
    if (confirmDel && recId != null) {
        AlertDialog(
            onDismissRequest = { confirmDel = false },
            title = { Text("Delete this record?") },
            confirmButton = { TextButton(onClick = { db.deleteRecord(recId); confirmDel = false; done() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDel = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun Thumb(ctx: Context, name: String, modifier: Modifier, scale: ContentScale, sample: Int) {
    val bmp = remember(name) {
        BitmapFactory.decodeFile(
            File(ctx.filesDir, "img/$name").path,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )?.asImageBitmap()
    }
    if (bmp != null) Image(bmp, null, modifier, contentScale = scale)
}

// ---------- helpers ----------

fun pickDate(ctx: Context, cur: String, set: (String) -> Unit) {
    val c = Calendar.getInstance()
    cur.split("-").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 }?.let { c.set(it[0], it[1] - 1, it[2]) }
    DatePickerDialog(
        ctx, { _, y, m, d -> set("%04d-%02d-%02d".format(y, m + 1, d)) },
        c[Calendar.YEAR], c[Calendar.MONTH], c[Calendar.DAY_OF_MONTH]
    ).show()
}

fun openLink(ctx: Context, s: String) {
    val u = if (s.contains("://")) s else "https://$s"
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Copies the chosen photo into app storage (max ~2000 px, rotated correctly) and returns its file name. */
fun importImage(ctx: Context, uri: Uri): String? = runCatching {
    val cr = ctx.contentResolver
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    var s = 1
    while (o.outWidth / s > 2000 || o.outHeight / s > 2000) s *= 2
    var bmp = cr.openInputStream(uri)!!.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
    }!!
    val rot = cr.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
    val deg = when (rot) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
    if (deg != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
    val name = "img_${System.currentTimeMillis()}.jpg"
    File(ctx.filesDir, "img").mkdirs()
    FileOutputStream(File(ctx.filesDir, "img/$name")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    name
}.getOrNull()

fun toCsv(fields: List<Fld>, recs: List<Rec>): String {
    fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    val sb = StringBuilder("\uFEFF") // BOM so Excel reads UTF-8 correctly
    sb.append(fields.joinToString(",") { q(it.name) }).append("\r\n")
    recs.forEach { r -> sb.append(fields.joinToString(",") { q(r.values[it.id].orEmpty()) }).append("\r\n") }
    return sb.toString()
}

fun toHtml(ctx: Context, t: Tbl, fields: List<Fld>, recs: List<Rec>): String {
    fun e(s: String) = TextUtils.htmlEncode(s)
    val bg = "#%06X".format(0xFFFFFF and t.accent().toArgb())
    val fgc = if (onAccent(t.accent()) == Color.Black) "#000" else "#fff"
    val sb = StringBuilder(
        "<html><head><meta charset='utf-8'><style>" +
                "body{font-family:sans-serif;font-size:12px}table{border-collapse:collapse;width:100%}" +
                "td,th{border:1px solid #999;padding:4px;vertical-align:top}" +
                "th{background:$bg;color:$fgc}h2{color:$bg}img{max-width:120px;max-height:120px}" +
                "</style></head><body><h2>${e(t.name)}</h2><table><tr>"
    )
    fields.forEach { sb.append("<th>${e(it.name)}</th>") }
    sb.append("</tr>")
    recs.forEach { r ->
        sb.append("<tr>")
        fields.forEach { f ->
            val v = r.values[f.id].orEmpty()
            sb.append("<td>")
            if (f.type == "image" && v.isNotEmpty()) sb.append("<img src='file://${File(ctx.filesDir, "img/$v").path}'>")
            else sb.append(e(v).replace("\n", "<br>"))
            sb.append("</td>")
        }
        sb.append("</tr>")
    }
    sb.append("</table></body></html>")
    return sb.toString()
}

private var keepAlive: WebView? = null

fun printHtml(ctx: Context, title: String, html: String) {
    val wv = WebView(ctx)
    keepAlive = wv
    wv.settings.allowFileAccess = true
    wv.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String?) {
            val pm = ctx.getSystemService(Context.PRINT_SERVICE) as PrintManager
            pm.print(title, view.createPrintDocumentAdapter(title), PrintAttributes.Builder().build())
        }
    }
    wv.loadDataWithBaseURL("file:///", html, "text/html", "utf-8", null)
}
