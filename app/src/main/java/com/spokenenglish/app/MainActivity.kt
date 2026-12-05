package com.spokenenglish.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class Word(val word: String, val meaning: String, val pron: String) {
    val parts: List<String> =
        meaning.split(Regex("[,;/]")).map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf(meaning) }
}

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("ticks", Context.MODE_PRIVATE)

    fun load(letter: Char): Set<Int> =
        (sp.getStringSet("t_$letter", emptySet()) ?: emptySet())
            .mapNotNull { it.toIntOrNull() }.toSet()

    fun save(letter: Char, ticked: Set<Int>) {
        sp.edit().putStringSet("t_$letter", ticked.map { it.toString() }.toSet()).apply()
    }
}

private fun loadAll(ctx: Context): List<List<Word>> =
    ('a'..'z').map { c ->
        ctx.assets.open("vocab/$c.txt").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.map {
                val p = it.split("\t", limit = 3)
                Word(p[0], p.getOrElse(1) { "" }, p.getOrElse(2) { "" })
            }.toList()
        }
    }

@Composable
fun FitText(
    text: String,
    maxSp: Float,
    minSp: Float,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    weight: FontWeight? = null
) {
    var size by remember(text, maxSp) { mutableFloatStateOf(maxSp) }
    Text(
        text,
        modifier = modifier,
        color = color,
        fontWeight = weight,
        fontSize = size.sp,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { r ->
            if (r.didOverflowWidth && size > minSp) size = (size - 1f).coerceAtLeast(minSp)
        }
    )
}

@Composable
fun Meanings(parts: List<String>, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val joined = parts.joinToString(", ")
        val fitsOneLine = parts.size == 1 ||
            tm.measure(
                text = joined,
                style = TextStyle(fontSize = 12.sp),
                softWrap = false,
                maxLines = 1
            ).size.width <= constraints.maxWidth
        Column {
            if (fitsOneLine) {
                FitText(joined, 15f, 12f)
            } else {
                parts.forEach { FitText(it, 15f, 12f) }
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

class Hit(val li: Int, val wi: Int, val w: Word)

private fun highlight(text: String, q: String): AnnotatedString = buildAnnotatedString {
    val k = if (q.isEmpty()) -1 else text.lowercase().indexOf(q)
    if (k < 0 || k + q.length > text.length) {
        append(text)
    } else {
        append(text.substring(0, k))
        withStyle(SpanStyle(background = Color(0xFFFFEB3B), color = Color.Black, fontWeight = FontWeight.Bold)) {
            append(text.substring(k, k + q.length))
        }
        append(text.substring(k + q.length))
    }
}

@Composable
fun SearchPane(all: List<Hit>, query: String, modifier: Modifier, onPick: (Hit) -> Unit) {
    val q = query.trim().lowercase()
    val hits = remember(q) {
        if (q.isEmpty()) emptyList()
        else all.filter {
            it.w.word.lowercase().contains(q) || it.w.meaning.lowercase().contains(q) || it.w.pron.contains(q)
        }.sortedBy { if (it.w.word.lowercase().startsWith(q)) 0 else 1 }.take(300)
    }
    val faded = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    if (hits.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(if (q.isEmpty()) "Type to search words or meanings" else "No results", color = faded)
        }
    } else {
        LazyColumn(modifier.fillMaxSize()) {
            items(hits) { h ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(h) }
                        .heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(('A' + h.li).toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text(highlight(h.w.word, q), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (h.w.pron.isNotEmpty()) Text("(${h.w.pron})", fontSize = 12.sp, color = faded, maxLines = 1)
                        Text(highlight(h.w.meaning, q), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text("›", fontSize = 22.sp)
                }
                HorizontalDivider()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    val data = remember { loadAll(ctx) }
    val store = remember { Store(ctx) }
    val ticks = remember {
        mutableStateMapOf<Char, Set<Int>>().apply {
            ('a'..'z').forEach { put(it, store.load(it)) }
        }
    }
    var open by rememberSaveable { mutableIntStateOf(-1) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var target by remember { mutableIntStateOf(-1) }
    var flash by remember { mutableIntStateOf(-1) }
    val all = remember { data.flatMapIndexed { li, ws -> ws.mapIndexed { wi, w -> Hit(li, wi, w) } } }
    fun goBack() {
        if (searching) {
            searching = false
            query = ""
        } else {
            open = -1
        }
    }
    BackHandler(enabled = searching || open >= 0) { goBack() }

    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        if (searching || open >= 0) {
                            IconButton(onClick = { goBack() }) { Text("←", fontSize = 24.sp) }
                        }
                    },
                    title = {
                        if (searching) {
                            val fr = remember { FocusRequester() }
                            LaunchedEffect(Unit) { fr.requestFocus() }
                            TextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                placeholder = { Text("Search…") },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                modifier = Modifier.focusRequester(fr).fillMaxWidth()
                            )
                        } else {
                            Text(if (open < 0) "Spoken English" else "Words with ${'A' + open}")
                        }
                    },
                    actions = {
                        if (searching) {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) { Text("✕", fontSize = 20.sp) }
                            }
                        } else {
                            IconButton(onClick = { searching = true }) { Text("🔍", fontSize = 20.sp) }
                        }
                    }
                )
            }
        ) { pad ->
            if (searching) {
                SearchPane(all, query, Modifier.padding(pad)) { h ->
                    searching = false
                    query = ""
                    flash = -1
                    open = h.li
                    target = h.wi
                }
            } else if (open < 0) {
                LazyColumn(Modifier.padding(pad).fillMaxSize()) {
                    items(26) { i ->
                        val done = ticks['a' + i]?.size ?: 0
                        Row(
                            Modifier.fillMaxWidth().clickable { open = i }
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                ('A' + i).toString(),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(56.dp)
                            )
                            Text("$done / ${data[i].size}", fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Text("›", fontSize = 26.sp)
                        }
                        HorizontalDivider()
                    }
                }
            } else {
                val letter = 'a' + open
                val words = data[open]
                val done = ticks[letter] ?: emptySet()
                val listState = rememberLazyListState()
                LaunchedEffect(open, target) {
                    if (target >= 0 && target < words.size) {
                        val t = target
                        listState.animateScrollToItem(t)
                        flash = t
                        delay(2000)
                        flash = -1
                        target = -1
                    }
                }
                Column(Modifier.padding(pad).fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("✓", Modifier.width(48.dp), fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text("Sl no", Modifier.width(48.dp), fontWeight = FontWeight.Bold)
                        Text("Word", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text("Meaning", Modifier.weight(1.4f).padding(end = 8.dp), fontWeight = FontWeight.Bold)
                    }
                    LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        itemsIndexed(words, key = { i, _ -> i }) { idx, w ->
                            val sl = idx + 1
                            val on = sl in done
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(
                                        when {
                                            idx == flash -> Color(0xFFFFC107).copy(alpha = 0.6f)
                                            on -> Color(0xFF4CAF50).copy(alpha = 0.28f)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable {
                                        val n = if (on) done - sl else done + sl
                                        ticks[letter] = n
                                        store.save(letter, n)
                                    }
                                    .heightIn(min = 76.dp)
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                                    Checkbox(checked = on, onCheckedChange = null)
                                }
                                Text("$sl", Modifier.width(48.dp), fontSize = 14.sp)
                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                    FitText(w.word, 17f, 10f, weight = FontWeight.Medium)
                                    if (w.pron.isNotEmpty()) {
                                        FitText(
                                            "(${w.pron})", 12f, 8f,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                        )
                                    }
                                }
                                Meanings(w.parts, Modifier.weight(1.4f).padding(end = 8.dp))
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
