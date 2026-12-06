package com.spokenenglish.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** JSON backup of learned-word ticks and exam history. */
object Backup {
    class Parsed(val ticks: Map<Char, Set<Int>>, val exams: List<ExamRecord>) {
        val wordCount: Int get() = ticks.values.sumOf { it.size }
    }

    fun build(
        ticks: Map<Char, Set<Int>>, records: List<ExamRecord>, history: ExamHistory,
        data: List<List<Word>>
    ): String {
        val o = JSONObject()
        o.put("app", "SpokenEnglish")
        o.put("version", 2)
        o.put("time", System.currentTimeMillis())
        val t = JSONObject()
        ('a'..'z').forEachIndexed { li, c ->
            val words = (ticks[c] ?: emptySet()).sorted().mapNotNull { data[li].getOrNull(it - 1)?.word }
            t.put(c.toString(), JSONArray(words))
        }
        o.put("ticks", t)
        val e = JSONArray()
        records.forEach { e.put(history.toJson(it)) }
        o.put("exams", e)
        return o.toString(2)
    }

    fun parse(text: String, history: ExamHistory, data: List<List<Word>>, ctx: Context): Parsed? = try {
        val o = JSONObject(text)
        if (o.optString("app") != "SpokenEnglish") {
            null
        } else {
            val t = o.getJSONObject("ticks")
            val v = o.optInt("version", 1)
            val ticks = HashMap<Char, Set<Int>>()
            ('a'..'z').forEachIndexed { li, c ->
                val a = t.optJSONArray(c.toString())
                ticks[c] = if (a == null) {
                    emptySet()
                } else if (v >= 2) {
                    val ws = data[li]
                    (0 until a.length()).mapNotNull { k ->
                        val name = a.getString(k)
                        ws.indexOfFirst { it.word == name }.takeIf { it >= 0 }
                            ?: ws.indexOfFirst { it.word.equals(name, true) }.takeIf { it >= 0 }
                    }.map { it + 1 }.toSet()
                } else {
                    // old backup: serials of the previous unsorted lists
                    Migration.remap((0 until a.length()).map { a.getInt(it) }.toSet(), Migration.readMap(ctx, c))
                }
            }
            val ea = o.optJSONArray("exams") ?: JSONArray()
            val exams = (0 until ea.length()).map { history.parse(ea.getJSONObject(it)) }.take(100)
            Parsed(ticks, exams)
        }
    } catch (e: Exception) {
        null
    }
}

private val SBrand = Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF9333EA)))

@Composable
private fun ActionButton(text: String, filled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .then(if (filled) Modifier.background(SBrand) else Modifier.background(cs.surfaceVariant))
            .clickable(onClick = onClick).padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (filled) Color.White else cs.onSurface,
            fontSize = 15.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SettingsScreen(
    ticks: Map<Char, Set<Int>>,
    records: List<ExamRecord>,
    history: ExamHistory,
    data: List<List<Word>>,
    onRestore: (Backup.Parsed) -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ctx: Context = LocalContext.current
    var status by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Backup.Parsed?>(null) }

    BackHandler { onBack() }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            status = try {
                ctx.contentResolver.openOutputStream(uri, "wt")!!.use {
                    it.write(Backup.build(ticks, records, history, data).toByteArray(Charsets.UTF_8))
                }
                "Backup saved"
            } catch (e: Exception) {
                "Backup failed: ${e.message}"
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                val p = Backup.parse(text, history, data, ctx)
                if (p == null) status = "That file is not a valid Spoken English backup" else pending = p
            } catch (e: Exception) {
                status = "Restore failed: ${e.message}"
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Ic.Back, cs.surfaceVariant, cs.onSurface, onBack)
            Spacer(Modifier.width(14.dp))
            Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cs.surface).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Backup and restore", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Saves your learned words and exam history in one JSON file. " +
                        "Currently ${ticks.values.sumOf { it.size }} learned words and ${records.size} exams.",
                    color = cs.onSurfaceVariant, fontSize = 14.sp
                )
                Spacer(Modifier.height(4.dp))
                ActionButton("Back up to JSON", true) {
                    val name = "spoken-english-backup-" +
                        SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json"
                    saver.launch(name)
                }
                ActionButton("Restore from JSON", false) { picker.launch(arrayOf("*/*")) }
                if (status.isNotEmpty()) {
                    Text(status, color = cs.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    val p = pending
    if (p != null) {
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Restore backup?") },
            text = {
                Text(
                    "This replaces your current progress with ${p.wordCount} learned words " +
                        "and ${p.exams.size} exams from the backup."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRestore(p)
                    pending = null
                    status = "Backup restored"
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
        )
    }
}
