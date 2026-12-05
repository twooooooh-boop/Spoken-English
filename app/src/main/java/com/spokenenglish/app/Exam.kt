package com.spokenenglish.app

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ───────────────────────── exam model ─────────────────────────

const val ANS_NONE = -2
const val ANS_SKIP = -1

private val ExGood = Color(0xFF22C55E)
private val ExBad = Color(0xFFEF4444)
private val ExSkip = Color(0xFFFFB020)
private val ExBrand = Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF9333EA)))

/** One multiple-choice question: li/wi point at the word in the vocab data, word is kept for display. */
class ExamQuestion(val li: Int, val wi: Int, val word: String, val options: List<String>, val correct: Int)

class ExamSession(val letters: List<Int>, val onlyDone: Boolean, val questions: List<ExamQuestion>) {
    /** Per question: option index, ANS_SKIP, or ANS_NONE (not answered yet). */
    val answers = mutableStateListOf<Int>().apply { repeat(questions.size) { add(ANS_NONE) } }
}

/** A submitted exam, saved in history. answers use the same codes as ExamSession.answers. */
class ExamRecord(
    val id: Long,
    val letters: List<Int>,
    val onlyDone: Boolean,
    val questions: List<ExamQuestion>,
    val answers: List<Int>
) {
    val correctCount: Int = questions.indices.count { answers[it] == questions[it].correct }
    val skippedCount: Int = answers.count { it < 0 }
    val wrongCount: Int = questions.size - correctCount - skippedCount
    val percent: Int = if (questions.isEmpty()) 0 else correctCount * 100 / questions.size
}

/** Same words, new random order. */
fun retakeOf(r: ExamRecord): ExamSession = ExamSession(r.letters, r.onlyDone, r.questions.shuffled())

/**
 * 0 = none, 1 = setup, 2 = taking exam, 3 = result, 4 = history.
 * Lives outside the activity so rotation keeps the exam. Session/record stay set until close().
 */
object ExamStore {
    var stage by mutableIntStateOf(0)
    var session by mutableStateOf<ExamSession?>(null)
    var record by mutableStateOf<ExamRecord?>(null)
    private var fromHistory = false

    fun start(s: ExamSession) { session = s; stage = 2 }
    fun showResult(r: ExamRecord, viaHistory: Boolean) { record = r; fromHistory = viaHistory; stage = 3 }
    fun backFromResult() { if (fromHistory) stage = 4 else close() }
    fun close() { stage = 0; session = null; record = null; fromHistory = false }
}

class ExamHistory(ctx: Context) {
    private val sp = ctx.getSharedPreferences("exams", Context.MODE_PRIVATE)

    fun load(): List<ExamRecord> = try {
        val arr = JSONArray(sp.getString("records", "[]") ?: "[]")
        (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
    } catch (e: Exception) {
        emptyList()
    }

    /** Newest first, keeps the latest 100. */
    fun add(r: ExamRecord) {
        val all = (listOf(r) + load()).take(100)
        val arr = JSONArray()
        all.forEach { arr.put(toJson(it)) }
        sp.edit().putString("records", arr.toString()).apply()
    }

    fun replaceAll(list: List<ExamRecord>) {
        val arr = JSONArray()
        list.take(100).forEach { arr.put(toJson(it)) }
        sp.edit().putString("records", arr.toString()).apply()
    }

    fun toJson(r: ExamRecord): JSONObject {
        val o = JSONObject()
        o.put("id", r.id)
        o.put("t", r.onlyDone)
        o.put("l", JSONArray(r.letters))
        val qa = JSONArray()
        r.questions.forEachIndexed { i, q ->
            val j = JSONObject()
            j.put("li", q.li); j.put("wi", q.wi); j.put("w", q.word)
            j.put("c", q.correct); j.put("a", r.answers[i])
            j.put("o", JSONArray(q.options))
            qa.put(j)
        }
        o.put("q", qa)
        return o
    }

    fun parse(o: JSONObject): ExamRecord {
        val ls = o.getJSONArray("l")
        val letters = (0 until ls.length()).map { ls.getInt(it) }
        val qa = o.getJSONArray("q")
        val qs = ArrayList<ExamQuestion>()
        val ans = ArrayList<Int>()
        for (i in 0 until qa.length()) {
            val j = qa.getJSONObject(i)
            val oa = j.getJSONArray("o")
            qs.add(
                ExamQuestion(
                    j.getInt("li"), j.getInt("wi"), j.getString("w"),
                    (0 until oa.length()).map { oa.getString(it) }, j.getInt("c")
                )
            )
            ans.add(j.getInt("a"))
        }
        return ExamRecord(o.getLong("id"), letters, o.getBoolean("t"), qs, ans)
    }
}

fun buildExam(
    data: List<List<Word>>,
    ticks: Map<Char, Set<Int>>,
    letters: List<Int>,
    count: Int,
    onlyDone: Boolean
): ExamSession {
    val pool = letters.sorted().flatMap { li ->
        data[li].indices.filter {
            data[li][it].meaning.isNotBlank() && (!onlyDone || ticks['a' + li]?.contains(it + 1) == true)
        }.map { li to it }
    }
    val chosen = pool.shuffled().take(count)
    val every = data.flatten().filter { it.meaning.isNotBlank() }
    val qs = chosen.map { (li, wi) ->
        val w = data[li][wi]
        val mine = w.parts.map { it.lowercase() }.toSet()
        val wrong = LinkedHashSet<String>()
        var tries = 0
        while (wrong.size < 3 && tries < 300) {
            tries++
            val c = every.random()
            if (c.meaning == w.meaning || c.meaning in wrong) continue
            if (tries < 150 && c.parts.any { it.lowercase() in mine }) continue
            wrong.add(c.meaning)
        }
        val opts = (wrong.toList() + w.meaning).shuffled()
        ExamQuestion(li, wi, w.word, opts, opts.indexOf(w.meaning))
    }
    return ExamSession(letters.sorted(), onlyDone, qs)
}

// ───────────────────────── setup screen ─────────────────────────

@Composable
fun ExamSetupScreen(
    data: List<List<Word>>,
    ticks: Map<Char, Set<Int>>,
    onStart: (List<Int>, Int, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val allMask = (1 shl 26) - 1
    var mask by rememberSaveable { mutableIntStateOf(0) }
    var onlyDone by rememberSaveable { mutableStateOf(true) }
    var countText by rememberSaveable { mutableStateOf("20") }
    val letters = (0 until 26).filter { ((mask shr it) and 1) == 1 }
    val pool = letters.sumOf { li ->
        data[li].indices.count {
            data[li][it].meaning.isNotBlank() && (!onlyDone || ticks['a' + li]?.contains(it + 1) == true)
        }
    }
    val wanted = countText.toIntOrNull() ?: 0
    val n = wanted.coerceAtMost(pool)
    val ok = n > 0
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Ic.Back, cs.surfaceVariant, cs.onSurface, onBack)
            Spacer(Modifier.width(12.dp))
            Text("Create exam", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Letters", Modifier.weight(1f),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Chip("All", mask == allMask) { mask = allMask }
                Spacer(Modifier.width(8.dp))
                Chip("None", mask == 0) { mask = 0 }
            }
            Spacer(Modifier.height(10.dp))
            (0 until 26).chunked(7).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { li ->
                        val on = ((mask shr li) and 1) == 1
                        val bg by animateColorAsState(
                            if (on) cs.primary else cs.surfaceVariant, tween(150), label = "letterbg"
                        )
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .background(bg).clickable { mask = mask xor (1 shl li) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                ('A' + li).toString(),
                                color = if (on) cs.onPrimary else cs.onSurfaceVariant,
                                fontWeight = FontWeight.ExtraBold, fontSize = 16.sp
                            )
                        }
                    }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "${"%,d".format(pool)} ${if (onlyDone) "ticked " else ""}words available from ${letters.size} letter${if (letters.size == 1) "" else "s"}",
                color = cs.onSurfaceVariant, fontSize = 13.sp
            )
            if (onlyDone && pool == 0 && letters.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "No words are ticked in these letters yet. Tick words as done, or turn off \"Only what's done\".",
                    color = cs.onSurfaceVariant, fontSize = 13.sp
                )
            }

            Spacer(Modifier.height(24.dp))
            Text("Number of questions", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceVariant)
                    .clickable { onlyDone = !onlyDone }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CheckCircle(onlyDone)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Only what's done", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Use only the words you have ticked as learned",
                        color = cs.onSurfaceVariant, fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 25, 50, 100).forEach { c ->
                    Chip("$c", countText == "$c") { countText = "$c" }
                }
                Chip("All", pool > 0 && countText == "$pool") { countText = "$pool" }
            }
            Spacer(Modifier.height(12.dp))
            TextField(
                value = countText,
                onValueChange = { countText = it.filter { ch -> ch.isDigit() }.take(4) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text("Or type a number") },
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = cs.surfaceVariant,
                    unfocusedContainerColor = cs.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = cs.primary
                )
            )
            if (wanted > pool && pool > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Only $pool words available, so the exam will have $pool questions.",
                    color = cs.onSurfaceVariant, fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(24.dp))
        }
        Box(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = nav + 16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (ok) ExBrand else Brush.linearGradient(listOf(cs.surfaceVariant, cs.surfaceVariant)))
                .clickable(enabled = ok) { onStart(letters, n, onlyDone) }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (ok) "Start exam · $n question${if (n == 1) "" else "s"}" else "Pick letters and a number",
                color = if (ok) Color.White else cs.onSurfaceVariant,
                fontSize = 17.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

// ───────────────────────── exam paper ─────────────────────────

@Composable
fun ExamScreen(onSubmit: () -> Unit) {
    val s = ExamStore.session
    if (s == null || s.questions.isEmpty()) {
        if (ExamStore.stage == 2) LaunchedEffect(Unit) { ExamStore.close() }
        return
    }
    val cs = MaterialTheme.colorScheme
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var leave by remember { mutableStateOf(false) }
    var submit by remember { mutableStateOf(false) }
    BackHandler { leave = true }

    val total = s.questions.size
    val answered = s.answers.count { it >= 0 }
    val skipped = total - answered

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Ic.Close, cs.surfaceVariant, cs.onSurface) { leave = true }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Exam", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "$answered of $total answered",
                    color = cs.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium
                )
            }
        }
        Bar(
            answered.toFloat() / total, cs.surfaceVariant, cs.primary,
            Modifier.fillMaxWidth().padding(horizontal = 20.dp), 6.dp
        )
        Spacer(Modifier.height(6.dp))

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(s.questions) { i, q ->
                ExamQuestionRow(i + 1, q.word, q, s.answers[i]) { pick ->
                    if (s.answers[i] == ANS_NONE) s.answers[i] = pick
                }
            }
        }

        Box(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = nav + 16.dp)
                .clip(RoundedCornerShape(18.dp)).background(ExBrand)
                .clickable { if (skipped > 0) submit = true else onSubmit() }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Submit", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (submit) {
        AlertDialog(
            onDismissRequest = { submit = false },
            title = { Text("Submit exam?") },
            text = {
                Text("$skipped question${if (skipped == 1) " is" else "s are"} skipped. Are you sure?")
            },
            confirmButton = {
                TextButton(onClick = { submit = false; onSubmit() }) { Text("Yes") }
            },
            dismissButton = {
                TextButton(onClick = { submit = false }) { Text("No") }
            }
        )
    }
    if (leave) {
        AlertDialog(
            onDismissRequest = { leave = false },
            title = { Text("Leave exam?") },
            text = { Text("Your answers will be lost.") },
            confirmButton = {
                TextButton(onClick = { leave = false; ExamStore.close() }) { Text("Yes") }
            },
            dismissButton = {
                TextButton(onClick = { leave = false }) { Text("No") }
            }
        )
    }
}

/** One paper row: "1. word - ?" with a. b. c. d. options flowing underneath. Answered rows fade. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamQuestionRow(n: Int, word: String, q: ExamQuestion, ans: Int, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val done = ans >= 0
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(cs.surface)
            .border(1.dp, cs.outlineVariant, shape).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$n. $word  -  ?",
                Modifier.weight(1f),
                color = if (done) cs.onSurface.copy(alpha = 0.4f) else cs.onSurface,
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold
            )
            SpeakBtn(word, cs.primary.copy(alpha = if (done) 0.45f else 1f))
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            q.options.forEachIndexed { i, opt ->
                val picked = ans == i
                Text(
                    "${'a' + i}. $opt",
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(
                            if (picked) cs.primary
                            else cs.surfaceVariant.copy(alpha = if (done) 0.45f else 1f)
                        )
                        .clickable(enabled = !done) { onPick(i) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    color = when {
                        picked -> cs.onPrimary
                        done -> cs.onSurface.copy(alpha = 0.4f)
                        else -> cs.onSurface
                    },
                    fontSize = 15.sp,
                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

// ───────────────────────── result ─────────────────────────

@Composable
fun ExamResultScreen(rec: ExamRecord, onRetake: () -> Unit, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    // 0 = all, 1 = correct, 2 = incorrect, 3 = skipped
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val shown = rec.questions.indices.filter {
        when (filter) {
            1 -> rec.answers[it] == rec.questions[it].correct
            2 -> rec.answers[it] >= 0 && rec.answers[it] != rec.questions[it].correct
            3 -> rec.answers[it] < 0
            else -> true
        }
    }
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Ic.Back, cs.surfaceVariant, cs.onSurface, onBack)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Result", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${rec.correctCount} of ${rec.questions.size} correct · ${rec.percent}%",
                    color = cs.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium
                )
            }
        }
        // Pinned: stays on screen while the list below scrolls.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatBox("Correct", rec.correctCount, ExGood, filter == 1, Modifier.weight(1f)) {
                filter = if (filter == 1) 0 else 1
            }
            StatBox("Incorrect", rec.wrongCount, ExBad, filter == 2, Modifier.weight(1f)) {
                filter = if (filter == 2) 0 else 2
            }
            StatBox("Skipped", rec.skippedCount, ExSkip, filter == 3, Modifier.weight(1f)) {
                filter = if (filter == 3) 0 else 3
            }
        }
        Spacer(Modifier.height(6.dp))

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (shown.isEmpty()) {
                item {
                    Text(
                        when (filter) {
                            1 -> "None correct"
                            2 -> "None incorrect"
                            else -> "None skipped"
                        },
                        Modifier.fillMaxWidth().padding(top = 40.dp),
                        color = cs.onSurfaceVariant, fontSize = 16.sp,
                        fontWeight = FontWeight.Medium, textAlign = TextAlign.Center
                    )
                }
            } else {
                items(shown, key = { it }) { i ->
                    ExamResultRow(i + 1, rec.questions[i], rec.answers[i])
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = nav + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.weight(1.4f).clip(RoundedCornerShape(18.dp)).background(ExBrand)
                    .clickable(onClick = onRetake).padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) { Text("Retake", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(cs.surfaceVariant)
                    .clickable(onClick = onBack).padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) { Text("Close", color = cs.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun StatBox(
    label: String, value: Int, color: Color, selected: Boolean,
    modifier: Modifier, onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(color.copy(alpha = if (selected) 0.32f else 0.14f))
            .border(
                if (selected) 2.dp else 1.dp,
                color.copy(alpha = if (selected) 1f else 0.4f),
                RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$value", color = color, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = cs.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Same paper row as the exam, read-only: green = correct, red = incorrect, ashy white = skipped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamResultRow(n: Int, q: ExamQuestion, ans: Int) {
    val cs = MaterialTheme.colorScheme
    val tint = when {
        ans < 0 -> cs.onSurface.copy(alpha = 0.06f)
        ans == q.correct -> ExGood.copy(alpha = 0.16f)
        else -> ExBad.copy(alpha = 0.16f)
    }
    val edge = when {
        ans < 0 -> cs.outlineVariant
        ans == q.correct -> ExGood.copy(alpha = 0.55f)
        else -> ExBad.copy(alpha = 0.55f)
    }
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(cs.surface).background(tint)
            .border(1.dp, edge, shape).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$n. ${q.word}  -  ?",
                Modifier.weight(1f),
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold
            )
            if (ans < 0) {
                Text("Skipped", color = cs.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
            }
            SpeakBtn(q.word, cs.primary)
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            q.options.forEachIndexed { i, opt ->
                val isRight = i == q.correct
                val isWrongPick = i == ans && !isRight
                Text(
                    "${'a' + i}. $opt",
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                isRight -> ExGood
                                isWrongPick -> ExBad
                                else -> cs.surfaceVariant
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    color = if (isRight || isWrongPick) Color.White else cs.onSurface.copy(alpha = 0.7f),
                    fontSize = 15.sp,
                    fontWeight = if (isRight || isWrongPick) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

// ───────────────────────── history ─────────────────────────

private fun lettersLabel(letters: List<Int>, onlyDone: Boolean): String {
    val base = when {
        letters.size >= 26 -> "All letters"
        letters.size <= 8 -> letters.joinToString(", ") { ('A' + it).toString() }
        else -> letters.take(8).joinToString(", ") { ('A' + it).toString() } + " +${letters.size - 8}"
    }
    return if (onlyDone) "$base · ticked words" else base
}

@Composable
fun ExamHistoryScreen(
    records: List<ExamRecord>,
    onOpen: (ExamRecord) -> Unit,
    onRetake: (ExamRecord) -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Ic.Back, cs.surfaceVariant, cs.onSurface, onBack)
            Spacer(Modifier.width(12.dp))
            Text("Exam history", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        }
        if (records.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No exams yet", color = cs.onSurfaceVariant, fontSize = 16.sp)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = nav + 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(records, key = { it.id }) { r ->
                    val pc = when {
                        r.percent >= 70 -> ExGood
                        r.percent >= 40 -> ExSkip
                        else -> ExBad
                    }
                    val shape = RoundedCornerShape(20.dp)
                    Column(
                        Modifier.fillMaxWidth().clip(shape).background(cs.surface)
                            .border(1.dp, cs.outlineVariant, shape)
                            .clickable { onOpen(r) }.padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(fmt.format(Date(r.id)), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    lettersLabel(r.letters, r.onlyDone),
                                    color = cs.onSurfaceVariant, fontSize = 13.sp
                                )
                            }
                            Text("${r.percent}%", color = pc, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${r.questions.size} questions",
                                color = cs.onSurfaceVariant, fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${r.correctCount}", color = ExGood, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("  ", fontSize = 14.sp)
                            Text("${r.wrongCount}", color = ExBad, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("  ", fontSize = 14.sp)
                            Text("${r.skippedCount}", color = ExSkip, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Retake",
                                Modifier.clip(RoundedCornerShape(12.dp)).background(cs.primary.copy(alpha = 0.16f))
                                    .clickable { onRetake(r) }.padding(horizontal = 14.dp, vertical = 8.dp),
                                color = cs.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
