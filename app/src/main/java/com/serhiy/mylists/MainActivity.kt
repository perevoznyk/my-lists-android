package com.serhiy.mylists

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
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
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

sealed class Screen {
    object Home : Screen()
    object NewTable : Screen()
    data class Records(val t: Tbl) : Screen()
    data class Form(val t: Tbl, val recId: Long?) : Screen()
}

val TYPES = listOf("text", "image", "date", "link")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = Db(this)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { App(db) } } }
    }
}

@Composable
fun App(db: Db) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var ver by remember { mutableIntStateOf(0) }
    BackHandler(screen != Screen.Home) {
        screen = when (val s = screen) {
            is Screen.Form -> Screen.Records(s.t)
            else -> Screen.Home
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(12.dp)) {
        when (val s = screen) {
            Screen.Home -> HomeScreen(db, ver, { screen = it }, { ver++ })
            Screen.NewTable -> NewTableScreen(db) { ver++; screen = Screen.Home }
            is Screen.Records -> RecordsScreen(db, s.t, ver) { screen = it }
            is Screen.Form -> FormScreen(db, s.t, s.recId) { ver++; screen = Screen.Records(s.t) }
        }
    }
}

@Composable
fun HomeScreen(db: Db, ver: Int, go: (Screen) -> Unit, changed: () -> Unit) {
    val tables = remember(ver) { db.tables() }
    var del by remember { mutableStateOf<Tbl?>(null) }
    Text("My tables", style = MaterialTheme.typography.headlineSmall)
    Button(onClick = { go(Screen.NewTable) }, Modifier.padding(vertical = 8.dp)) { Text("+ New table") }
    LazyColumn {
        items(tables) { t ->
            Row(
                Modifier.fillMaxWidth().clickable { go(Screen.Records(t)) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(t.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { del = t }) { Text("Delete") }
            }
            HorizontalDivider()
        }
    }
    del?.let { t ->
        AlertDialog(
            onDismissRequest = { del = null },
            title = { Text("Delete \"${t.name}\" and all its records?") },
            confirmButton = { TextButton(onClick = { db.deleteTable(t.id); del = null; changed() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun NewTableScreen(db: Db, done: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val fields = remember { mutableStateListOf("" to "text") }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("New table", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Table name") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        Text(
            "Fields (tap the type button to switch: text / image / date / link)",
            style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp)
        )
        fields.forEachIndexed { i, (n, t) ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = n, onValueChange = { fields[i] = it to t },
                    label = { Text("Field name") }, modifier = Modifier.weight(1f), singleLine = true
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { fields[i] = n to TYPES[(TYPES.indexOf(t) + 1) % TYPES.size] }) { Text(t) }
                if (fields.size > 1) TextButton(onClick = { fields.removeAt(i) }) { Text("✕") }
            }
        }
        Row(Modifier.padding(top = 12.dp)) {
            OutlinedButton(onClick = { fields.add("" to "text") }) { Text("+ Add field") }
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = name.isNotBlank() && fields.any { it.first.isNotBlank() },
                onClick = {
                    db.addTable(name.trim(), fields.filter { it.first.isNotBlank() }.map { it.first.trim() to it.second })
                    done()
                }
            ) { Text("Save") }
        }
    }
}

@Composable
fun RecordsScreen(db: Db, t: Tbl, ver: Int, go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val fields = remember(t) { db.fields(t.id) }
    val recs = remember(t, ver) { db.records(t.id) }
    var q by remember { mutableStateOf("") }
    val shown = recs.filter { r -> q.isBlank() || r.values.values.any { it.contains(q, ignoreCase = true) } }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) ctx.contentResolver.openOutputStream(uri)?.use { it.write(toCsv(fields, shown).toByteArray()) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { go(Screen.Home) }) { Text("‹ Back") }
        Text(t.name, style = MaterialTheme.typography.headlineSmall)
    }
    OutlinedTextField(
        value = q, onValueChange = { q = it }, label = { Text("Search") },
        singleLine = true, modifier = Modifier.fillMaxWidth()
    )
    Row(Modifier.padding(vertical = 8.dp)) {
        Button(onClick = { go(Screen.Form(t, null)) }) { Text("+ Add") }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { export.launch("${t.name}.csv") }) { Text("CSV") }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { printHtml(ctx, t.name, toHtml(ctx, t.name, fields, shown)) }) { Text("Print") }
    }
    LazyColumn {
        items(shown, key = { it.id }) { r ->
            val img = fields.firstOrNull { it.type == "image" }?.let { r.values[it.id] }.orEmpty()
            val texts = fields.filter { it.type != "image" }
                .mapNotNull { f -> r.values[f.id]?.takeIf { it.isNotBlank() } }
            Row(
                Modifier.fillMaxWidth().clickable { go(Screen.Form(t, r.id)) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (img.isNotEmpty()) {
                    Thumb(ctx, img, Modifier.size(56.dp), ContentScale.Crop, 8)
                    Spacer(Modifier.width(12.dp))
                }
                Column {
                    Text(texts.firstOrNull() ?: "(empty)", style = MaterialTheme.typography.titleMedium)
                    if (texts.size > 1) Text(
                        texts.drop(1).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, maxLines = 2
                    )
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
fun FormScreen(db: Db, t: Tbl, recId: Long?, done: () -> Unit) {
    val ctx = LocalContext.current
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
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(if (recId == null) "New record" else "Record", style = MaterialTheme.typography.headlineSmall)
        fields.forEach { f ->
            Text(f.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            val v = vals[f.id].orEmpty()
            when (f.type) {
                "image" -> {
                    if (v.isNotEmpty()) Thumb(ctx, v, Modifier.fillMaxWidth().heightIn(max = 260.dp), ContentScale.Fit, 2)
                    Row {
                        OutlinedButton(onClick = {
                            pickFor = f.id
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text(if (v.isEmpty()) "Choose photo" else "Change photo") }
                        if (v.isNotEmpty()) TextButton(onClick = { vals[f.id] = "" }) { Text("Remove") }
                    }
                }
                "date" -> Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickDate(ctx, v) { vals[f.id] = it } }) { Text(v.ifEmpty { "Pick date" }) }
                    if (v.isNotEmpty()) TextButton(onClick = { vals[f.id] = "" }) { Text("Clear") }
                }
                "link" -> Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = v, onValueChange = { vals[f.id] = it }, modifier = Modifier.weight(1f),
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                    )
                    if (v.isNotBlank()) TextButton(onClick = { openLink(ctx, v) }) { Text("Open") }
                }
                else -> OutlinedTextField(value = v, onValueChange = { vals[f.id] = it }, modifier = Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                db.saveRecord(t.id, recId, fields.associate { it.id to vals[it.id].orEmpty() })
                done()
            }) { Text("Save") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = done) { Text("Cancel") }
            if (recId != null) TextButton(onClick = { confirmDel = true }) { Text("Delete") }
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

fun toHtml(ctx: Context, title: String, fields: List<Fld>, recs: List<Rec>): String {
    fun e(s: String) = TextUtils.htmlEncode(s)
    val sb = StringBuilder(
        "<html><head><meta charset='utf-8'><style>" +
                "body{font-family:sans-serif;font-size:12px}table{border-collapse:collapse;width:100%}" +
                "td,th{border:1px solid #999;padding:4px;vertical-align:top}img{max-width:120px;max-height:120px}" +
                "</style></head><body><h2>${e(title)}</h2><table><tr>"
    )
    fields.forEach { sb.append("<th>${e(it.name)}</th>") }
    sb.append("</tr>")
    recs.forEach { r ->
        sb.append("<tr>")
        fields.forEach { f ->
            val v = r.values[f.id].orEmpty()
            sb.append("<td>")
            if (f.type == "image" && v.isNotEmpty()) sb.append("<img src='file://${File(ctx.filesDir, "img/$v").path}'>")
            else sb.append(e(v))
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