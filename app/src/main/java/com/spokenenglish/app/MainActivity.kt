package com.spokenenglish.app

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

// ───────────────────────── data ─────────────────────────

class Word(val word: String, val meaning: String, val pron: String) {
    val parts: List<String> =
        meaning.split(Regex("[,;/]")).map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf(meaning) }
}

class Hit(val li: Int, val wi: Int, val w: Word)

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

// ───────────────────────── theme ─────────────────────────

private val Brand1 = Color(0xFF4F46E5)
private val Brand2 = Color(0xFF9333EA)
private val Good = Color(0xFF22C55E)
private val Amber = Color(0xFFFFB020)
private val Brand = Brush.linearGradient(listOf(Brand1, Brand2))
private val White = Color.White

private fun accentOf(i: Int) = Color.hsv((i * 14f + 235f) % 360f, 0.55f, 0.95f)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = Color(0xFF8E8CFF), onPrimary = Color(0xFF0B0B1E),
            background = Color(0xFF0A0E1A), onBackground = Color(0xFFF1F3FA),
            surface = Color(0xFF141A2A), onSurface = Color(0xFFF1F3FA),
            surfaceVariant = Color(0xFF1D2438), onSurfaceVariant = Color(0xFF9AA3B8),
            outline = Color(0xFF3A4462), outlineVariant = Color(0xFF252D44)
        )
    } else {
        lightColorScheme(
            primary = Brand1, onPrimary = Color.White,
            background = Color(0xFFF4F5FB), onBackground = Color(0xFF111827),
            surface = Color.White, onSurface = Color(0xFF111827),
            surfaceVariant = Color(0xFFE9EBF5), onSurfaceVariant = Color(0xFF6B7280),
            outline = Color(0xFFB8BED0), outlineVariant = Color(0xFFE3E6F0)
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

// ───────────────────────── small building blocks ─────────────────────────

enum class Ic { Back, Search, Close, Check, Volume }

@Composable
fun IconDraw(kind: Ic, color: Color, iconSize: Dp = 22.dp, strokeWidth: Dp = 2.2.dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val sw = strokeWidth.toPx()
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            Ic.Back -> {
                val p = Path().apply {
                    moveTo(w * 0.6f, h * 0.2f); lineTo(w * 0.28f, h * 0.5f); lineTo(w * 0.6f, h * 0.8f)
                }
                drawPath(p, color, style = st)
                drawLine(color, Offset(w * 0.28f, h * 0.5f), Offset(w * 0.82f, h * 0.5f), sw, StrokeCap.Round)
            }
            Ic.Search -> {
                drawCircle(color, radius = w * 0.29f, center = Offset(w * 0.43f, h * 0.43f), style = st)
                drawLine(color, Offset(w * 0.65f, h * 0.65f), Offset(w * 0.86f, h * 0.86f), sw, StrokeCap.Round)
            }
            Ic.Close -> {
                drawLine(color, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.78f, h * 0.78f), sw, StrokeCap.Round)
                drawLine(color, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.22f, h * 0.78f), sw, StrokeCap.Round)
            }
            Ic.Check -> {
                val p = Path().apply {
                    moveTo(w * 0.2f, h * 0.53f); lineTo(w * 0.42f, h * 0.74f); lineTo(w * 0.8f, h * 0.3f)
                }
                drawPath(p, color, style = st)
            }
            Ic.Volume -> {
                val body = Path().apply {
                    moveTo(w * 0.12f, h * 0.4f); lineTo(w * 0.28f, h * 0.4f); lineTo(w * 0.48f, h * 0.22f)
                    lineTo(w * 0.48f, h * 0.78f); lineTo(w * 0.28f, h * 0.6f); lineTo(w * 0.12f, h * 0.6f); close()
                }
                drawPath(body, color)
                val r1 = w * 0.16f
                drawArc(color, -50f, 100f, false, topLeft = Offset(w * 0.48f - r1, h * 0.5f - r1), size = Size(r1 * 2, r1 * 2), style = st)
                val r2 = w * 0.32f
                drawArc(color, -50f, 100f, false, topLeft = Offset(w * 0.48f - r2, h * 0.5f - r2), size = Size(r2 * 2, r2 * 2), style = st)
            }
        }
    }
}

@Composable
fun RoundBtn(kind: Ic, bg: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { IconDraw(kind, tint) }
}

@Composable
fun Bar(p: Float, track: Color, fill: Color, modifier: Modifier = Modifier, h: Dp = 8.dp) {
    val a by animateFloatAsState(p, tween(600), label = "bar")
    Box(modifier.height(h).clip(RoundedCornerShape(h)).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(a.coerceIn(0f, 1f)).clip(RoundedCornerShape(h)).background(fill))
    }
}

@Composable
fun Ring(p: Float, accent: Color, track: Color, ringSize: Dp, content: @Composable () -> Unit) {
    val a by animateFloatAsState(p, tween(700), label = "ring")
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 5.dp.toPx()
            val box = Size(size.width - sw, size.height - sw)
            val tl = Offset(sw / 2, sw / 2)
            drawArc(track, 0f, 360f, false, topLeft = tl, size = box, style = Stroke(sw, cap = StrokeCap.Round))
            if (a > 0.001f) {
                drawArc(accent, -90f, 360f * a, false, topLeft = tl, size = box, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

@Composable
fun CheckCircle(on: Boolean) {
    val cs = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (on) Good else Color.Transparent, tween(200), label = "cf")
    val line by animateColorAsState(if (on) Good else cs.outline, tween(200), label = "cl")
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(fill).border(2.dp, line, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(visible = on, enter = scaleIn(tween(180)) + fadeIn(tween(180)), exit = fadeOut(tween(100))) {
            IconDraw(Ic.Check, Color.White, 14.dp, 2.6.dp)
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.primary else cs.surfaceVariant, tween(200), label = "chip")
    Text(
        text,
        Modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold
    )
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
        val fitsOneLine = tm.measure(
            text = joined,
            style = TextStyle(fontSize = 12.sp),
            softWrap = false,
            maxLines = 1
        ).size.width <= constraints.maxWidth
        Column {
            if (fitsOneLine) {
                FitText(joined, 15f, 12f)
            } else {
                parts.forEachIndexed { i, part ->
                    Text(
                        if (i < parts.lastIndex) "$part," else part,
                        fontSize = 14.sp, lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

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

// ───────────────────────── home ─────────────────────────

@Composable
fun Home(
    data: List<List<Word>>,
    ticks: Map<Char, Set<Int>>,
    onOpen: (Int) -> Unit,
    onSearch: () -> Unit,
    onExam: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val total = data.sumOf { it.size }
    val done = ticks.values.sumOf { it.size }
    val frac = if (total == 0) 0f else done.toFloat() / total
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val rows = remember { (0 until 26).chunked(3) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = nav + 24.dp)) {
        item {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    .background(Brand)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Spoken English", color = White, fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(White.copy(alpha = 0.18f))
                            .clickable(onClick = onSettings).padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("Settings", color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    "Master ${"%,d".format(total)} words, one letter at a time",
                    color = White.copy(alpha = 0.8f), fontSize = 14.sp
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(White.copy(alpha = 0.18f)).clickable(onClick = onSearch)
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconDraw(Ic.Search, White, 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Search words or meanings", color = White.copy(alpha = 0.85f), fontSize = 15.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .background(White).clickable(onClick = onExam)
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconDraw(Ic.Check, Brand1, 20.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Take an exam", color = Brand1, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp))
                            .background(White.copy(alpha = 0.18f)).clickable(onClick = onHistory)
                            .padding(horizontal = 18.dp, vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("History", color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${"%.2f".format(frac * 100)}%", color = White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "${"%,d".format(done)} of ${"%,d".format(total)} learned",
                        color = White.copy(alpha = 0.85f), fontSize = 14.sp,
                        modifier = Modifier.padding(bottom = 9.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Bar(frac, White.copy(alpha = 0.25f), White, Modifier.fillMaxWidth(), 8.dp)
            }
            Spacer(Modifier.height(8.dp))
        }
        items(rows) { r ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                r.forEach { i ->
                    val d = ticks['a' + i]?.size ?: 0
                    LetterTile(Modifier.weight(1f), i, d, data[i].size) { onOpen(i) }
                }
                repeat(3 - r.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun LetterTile(modifier: Modifier, i: Int, done: Int, total: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val p = if (total == 0) 0f else done.toFloat() / total
    val complete = total > 0 && done >= total
    val accent = if (complete) Good else accentOf(i)
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(cs.surface)
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Ring(p, accent, accent.copy(alpha = 0.18f), 66.dp) {
            Text(('A' + i).toString(), color = accent, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(8.dp))
        Text("$done / $total", color = cs.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

// ───────────────────────── speech ─────────────────────────

object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            val t = tts
            if (status == TextToSpeech.SUCCESS && t != null) {
                val r = t.setLanguage(Locale.US)
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    t.setLanguage(Locale.ENGLISH)
                }
                t.setSpeechRate(0.85f)
                ready = true
                pending?.let { speak(it) }
                pending = null
            }
        }
    }

    fun speak(text: String) {
        val t = tts
        val clean = text.replace('/', ',').trim()
        if (!ready || t == null) { pending = clean; return }
        t.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "word")
    }
}

@Composable
fun SpeakBtn(word: String, tint: Color) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f))
            .clickable { Speaker.speak(word) },
        contentAlignment = Alignment.Center
    ) { IconDraw(Ic.Volume, tint, 20.dp, 2.dp) }
}

// ───────────────────────── letter screen ─────────────────────────

@Composable
fun LetterScreen(
    li: Int,
    words: List<Word>,
    done: Set<Int>,
    target: Int,
    onShown: () -> Unit,
    onToggle: (Int) -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var flash by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val visible = remember(words, done, filter) {
        words.withIndex().filter {
            when (filter) {
                1 -> (it.index + 1) in done
                2 -> (it.index + 1) !in done
                else -> true
            }
        }
    }
    LaunchedEffect(target) {
        if (target >= 0 && target < words.size) {
            listState.animateScrollToItem(target)
            flash = target
            delay(2000)
            flash = -1
            onShown()
        }
    }
    val frac = if (words.isEmpty()) 0f else done.size.toFloat() / words.size

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(Brand)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Ic.Back, White.copy(alpha = 0.2f), White, onBack)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Words with ${'A' + li}", color = White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${done.size} of ${words.size} learned", color = White.copy(alpha = 0.8f), fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Bar(frac, White.copy(alpha = 0.25f), White, Modifier.fillMaxWidth(), 6.dp)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Chip("All ${words.size}", filter == 0) { filter = 0 }
            Chip("Learned ${done.size}", filter == 1) { filter = 1 }
            Chip("Remaining ${words.size - done.size}", filter == 2) { filter = 2 }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
            Spacer(Modifier.width(34.dp))
            val lab = TextStyle(fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant)
            Text("#", Modifier.width(34.dp), style = lab, textAlign = TextAlign.Center)
            Text("WORD", Modifier.weight(1f).padding(end = 8.dp), style = lab)
            Text("MEANING", Modifier.weight(1.4f), style = lab)
        }
        Spacer(Modifier.height(6.dp))
        if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nothing here yet", color = cs.onSurfaceVariant, fontSize = 15.sp)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = nav + 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visible, key = { it.index }) { iv ->
                    val sl = iv.index + 1
                    WordCard(sl, iv.value, sl in done, iv.index == flash) { onToggle(sl) }
                }
            }
        }
    }
}

@Composable
fun WordCard(sl: Int, w: Word, on: Boolean, flashing: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        when {
            flashing -> Amber.copy(alpha = 0.45f).compositeOver(cs.surface)
            on -> Good.copy(alpha = 0.14f).compositeOver(cs.surface)
            else -> cs.surface
        },
        tween(300), label = "cardbg"
    )
    val edge = if (on) Good.copy(alpha = 0.4f) else cs.outlineVariant
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
            .border(1.dp, edge, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 78.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CheckCircle(on)
        Spacer(Modifier.width(8.dp))
        Text("$sl", Modifier.width(34.dp), color = cs.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center)
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            FitText(w.word, 17f, 10f, weight = FontWeight.SemiBold)
            if (w.pron.isNotEmpty()) {
                FitText("(${w.pron})", 12f, 8f, color = cs.onSurface.copy(alpha = 0.5f))
            }
        }
        SpeakBtn(w.word, cs.primary)
        Spacer(Modifier.width(8.dp))
        Meanings(w.parts, Modifier.weight(1.4f))
    }
}

// ───────────────────────── search ─────────────────────────

@Composable
fun SearchScreen(
    all: List<Hit>,
    ticks: Map<Char, Set<Int>>,
    query: String,
    onQuery: (String) -> Unit,
    onBack: () -> Unit,
    onPick: (Hit) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { fr.requestFocus() }
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val q = query.trim().lowercase()
    val hits = remember(q) {
        if (q.isEmpty()) emptyList()
        else all.filter {
            it.w.word.lowercase().contains(q) || it.w.meaning.lowercase().contains(q) || it.w.pron.contains(q)
        }.sortedBy { if (it.w.word.lowercase().startsWith(q)) 0 else 1 }.take(300)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(Brand)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Ic.Back, White.copy(alpha = 0.2f), White, onBack)
            Spacer(Modifier.width(12.dp))
            TextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                placeholder = { Text("Search words or meanings") },
                shape = RoundedCornerShape(26.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = cs.surface,
                    unfocusedContainerColor = cs.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = cs.primary
                ),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable { onQuery("") },
                            contentAlignment = Alignment.Center
                        ) { IconDraw(Ic.Close, cs.onSurfaceVariant, 16.dp) }
                    }
                },
                modifier = Modifier.weight(1f).focusRequester(fr)
            )
        }
        if (hits.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (q.isEmpty()) "Type to search all words" else "No results",
                    color = cs.onSurfaceVariant, fontSize = 15.sp
                )
            }
        } else {
            Text(
                "${hits.size}${if (hits.size >= 300) "+" else ""} results",
                Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                color = cs.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
            )
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = nav + 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(hits) { h ->
                    val accent = accentOf(h.li)
                    val learned = ticks['a' + h.li]?.contains(h.wi + 1) == true
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surface)
                            .border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp))
                            .clickable { onPick(h) }
                            .heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(accent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(('A' + h.li).toString(), color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(highlight(h.w.word, q), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (h.w.pron.isNotEmpty()) {
                                Text("(${h.w.pron})", fontSize = 12.sp, color = cs.onSurface.copy(alpha = 0.5f), maxLines = 1)
                            }
                            Text(highlight(h.w.meaning, q), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        SpeakBtn(h.w.word, accent)
                        if (learned) {
                            Spacer(Modifier.width(8.dp))
                            CheckCircle(true)
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── app ─────────────────────────

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Speaker.init(this)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent { App() }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val data = remember { loadAll(ctx) }
    val store = remember { Store(ctx) }
    val history = remember { ExamHistory(ctx) }
    remember { Migration.run(ctx, data, store, history) }
    val records = remember { mutableStateListOf<ExamRecord>().apply { addAll(history.load()) } }
    val ticks = remember {
        mutableStateMapOf<Char, Set<Int>>().apply {
            ('a'..'z').forEach { put(it, store.load(it)) }
        }
    }
    val all = remember { data.flatMapIndexed { li, ws -> ws.mapIndexed { wi, w -> Hit(li, wi, w) } } }
    var open by rememberSaveable { mutableIntStateOf(-1) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var target by remember { mutableIntStateOf(-1) }
    val focus = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current

    fun goBack() {
        if (searching) {
            focus.clearFocus()
            searching = false
            query = ""
        } else {
            open = -1
        }
    }
    BackHandler(enabled = searching || open >= 0) { goBack() }
    BackHandler(enabled = settings) { settings = false }

    AppTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AnimatedContent(
                targetState = when {
                    settings -> -7
                    searching -> -2
                    ExamStore.stage == 1 -> -3
                    ExamStore.stage == 2 -> -4
                    ExamStore.stage == 3 -> -5
                    ExamStore.stage == 4 -> -6
                    else -> open
                },
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 10 }) togetherWith fadeOut(tween(140))
                },
                label = "nav"
            ) { screen ->
                when {
                    screen == -2 -> SearchScreen(
                        all, ticks, query,
                        onQuery = { query = it },
                        onBack = { goBack() },
                        onPick = { h ->
                            focus.clearFocus()
                            searching = false
                            query = ""
                            open = h.li
                            target = h.wi
                        }
                    )
                    screen == -3 -> ExamSetupScreen(
                        data, ticks,
                        onStart = { letters, count, onlyDone ->
                            ExamStore.start(buildExam(data, ticks, letters, count, onlyDone))
                        },
                        onBack = { ExamStore.close() }
                    )
                    screen == -4 -> ExamScreen(
                        onSubmit = {
                            val sess = ExamStore.session
                            if (sess != null) {
                                val rec = ExamRecord(
                                    System.currentTimeMillis(), sess.letters, sess.onlyDone,
                                    sess.questions, sess.answers.toList()
                                )
                                history.add(rec)
                                records.add(0, rec)
                                while (records.size > 100) records.removeAt(records.size - 1)
                                ExamStore.showResult(rec, false)
                            }
                        }
                    )
                    screen == -5 -> {
                        val rec = ExamStore.record
                        if (rec != null) {
                            ExamResultScreen(
                                rec,
                                onRetake = { ExamStore.start(retakeOf(rec)) },
                                onBack = { ExamStore.backFromResult() }
                            )
                        } else if (ExamStore.stage == 3) {
                            LaunchedEffect(Unit) { ExamStore.close() }
                        }
                    }
                    screen == -7 -> SettingsScreen(
                        ticks, records, history, data,
                        onRestore = { p ->
                            ('a'..'z').forEach { c ->
                                val set = p.ticks[c] ?: emptySet()
                                ticks[c] = set
                                store.save(c, set)
                            }
                            history.replaceAll(p.exams)
                            records.clear()
                            records.addAll(p.exams)
                        },
                        onBack = { settings = false }
                    )
                    screen == -6 -> ExamHistoryScreen(
                        records,
                        onOpen = { ExamStore.showResult(it, true) },
                        onRetake = { ExamStore.start(retakeOf(it)) },
                        onBack = { ExamStore.close() }
                    )
                    screen < 0 -> Home(
                        data, ticks,
                        onOpen = { open = it },
                        onSearch = { searching = true },
                        onExam = { ExamStore.stage = 1 },
                        onHistory = { ExamStore.stage = 4 },
                        onSettings = { settings = true }
                    )
                    else -> {
                        val letter = 'a' + screen
                        LetterScreen(
                            li = screen,
                            words = data[screen],
                            done = ticks[letter] ?: emptySet(),
                            target = target,
                            onShown = { target = -1 },
                            onToggle = { sl ->
                                val cur = ticks[letter] ?: emptySet()
                                val n = if (sl in cur) cur - sl else cur + sl
                                ticks[letter] = n
                                store.save(letter, n)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onBack = { goBack() }
                        )
                    }
                }
            }
        }
    }
}
