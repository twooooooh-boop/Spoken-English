package com.spokenenglish.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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

// ───────────────────────── exam model ─────────────────────────

const val ANS_NONE = -2
const val ANS_SKIP = -1

private val ExGood = Color(0xFF22C55E)
private val ExBad = Color(0xFFEF4444)
private val ExSkip = Color(0xFFFFB020)
private val ExBrand = Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF9333EA)))

/** One multiple-choice question: li/wi point at the word inside the vocab data. */
class ExamQuestion(val li: Int, val wi: Int, val options: List<String>, val correct: Int)

class ExamSession(val letters: List<Int>, val questions: List<ExamQuestion>) {
    /** Per question: option index, ANS_SKIP, or ANS_NONE (not answered yet). */
    val answers = mutableStateListOf<Int>().apply { repeat(questions.size) { add(ANS_NONE) } }
    var index by mutableIntStateOf(0)

    val correctCount: Int get() = questions.indices.count { answers[it] == questions[it].correct }
    val skippedCount: Int get() = answers.count { it < 0 }
    val wrongCount: Int get() = questions.size - correctCount - skippedCount
}

/** 0 = no exam, 1 = setup, 2 = taking exam, 3 = finished. Lives outside the activity so rotation keeps the exam. */
object ExamStore {
    var stage by mutableIntStateOf(0)
    var session by mutableStateOf<ExamSession?>(null)

    fun start(s: ExamSession) { session = s; stage = 2 }
    fun finish() { stage = 3 }
    fun close() { stage = 0; session = null }
}

fun buildExam(data: List<List<Word>>, letters: List<Int>, count: Int): ExamSession {
    val pool = letters.sorted().flatMap { li ->
        data[li].indices.filter { data[li][it].meaning.isNotBlank() }.map { li to it }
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
        ExamQuestion(li, wi, opts, opts.indexOf(w.meaning))
    }
    return ExamSession(letters.sorted(), qs)
}

// ───────────────────────── setup screen ─────────────────────────

@Composable
fun ExamSetupScreen(
    data: List<List<Word>>,
    onStart: (List<Int>, Int) -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val allMask = (1 shl 26) - 1
    var mask by rememberSaveable { mutableIntStateOf(allMask) }
    var countText by rememberSaveable { mutableStateOf("20") }
    val letters = (0 until 26).filter { ((mask shr it) and 1) == 1 }
    val pool = letters.sumOf { li -> data[li].count { it.meaning.isNotBlank() } }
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
                "${"%,d".format(pool)} words available from ${letters.size} letter${if (letters.size == 1) "" else "s"}",
                color = cs.onSurfaceVariant, fontSize = 13.sp
            )

            Spacer(Modifier.height(24.dp))
            Text("Number of questions", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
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
                .clickable(enabled = ok) { onStart(letters, n) }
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
fun ExamScreen(data: List<List<Word>>) {
    val s = ExamStore.session
    if (s == null || s.questions.isEmpty()) {
        LaunchedEffect(Unit) { ExamStore.close() }
        return
    }
    val cs = MaterialTheme.colorScheme
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var confirm by remember { mutableStateOf(false) }
    BackHandler { confirm = true }

    val total = s.questions.size
    val idx = s.index.coerceIn(0, total - 1)
    val q = s.questions[idx]
    val w = data[q.li][q.wi]
    val ans = s.answers[idx]
    val last = idx == total - 1

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundBtn(Ic.Close, cs.surfaceVariant, cs.onSurface) { confirm = true }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Question ${idx + 1} of $total",
                    color = cs.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Bar((idx + 1f) / total, cs.surfaceVariant, cs.primary, Modifier.fillMaxWidth(), 8.dp)
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(ExBrand).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "What does this word mean?",
                    color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                FitText(w.word, 36f, 18f, color = Color.White, weight = FontWeight.ExtraBold)
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))
                        .clickable { Speaker.speak(w.word) },
                    contentAlignment = Alignment.Center
                ) { IconDraw(Ic.Volume, Color.White, 22.dp, 2.dp) }
            }
            Spacer(Modifier.height(20.dp))
            q.options.forEachIndexed { i, opt ->
                ExamOption(('A' + i), opt, ans == i) {
                    s.answers[idx] = if (ans == i) ANS_NONE else i
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = nav + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExamBtn("Back", idx > 0, false, Modifier.weight(1f)) { s.index = idx - 1 }
            ExamBtn("Skip", true, false, Modifier.weight(1f)) {
                s.answers[idx] = ANS_SKIP
                if (!last) s.index = idx + 1
            }
            ExamBtn(if (last) "Finish" else "Next", ans != ANS_NONE, true, Modifier.weight(1.4f)) {
                if (last) ExamStore.finish() else s.index = idx + 1
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("End exam?") },
            text = { Text("Questions you haven't answered will count as skipped.") },
            confirmButton = {
                TextButton(onClick = { confirm = false; ExamStore.finish() }) { Text("Finish exam") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text("Keep going") }
            }
        )
    }
}

@Composable
private fun ExamOption(label: Char, text: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) cs.primary.copy(alpha = 0.14f) else cs.surface, tween(150), label = "optbg"
    )
    val edge by animateColorAsState(
        if (selected) cs.primary else cs.outlineVariant, tween(150), label = "optedge"
    )
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .clip(RoundedCornerShape(18.dp)).background(bg)
            .border(if (selected) 2.dp else 1.dp, edge, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (selected) cs.primary else cs.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label.toString(),
                color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                fontWeight = FontWeight.Bold, fontSize = 14.sp
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(text, Modifier.weight(1f), fontSize = 17.sp)
    }
}

@Composable
private fun ExamBtn(text: String, enabled: Boolean, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val lit = primary && enabled
    val base = modifier.clip(RoundedCornerShape(16.dp))
    Box(
        (if (lit) base.background(ExBrand) else base.background(cs.surfaceVariant))
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = when {
                lit -> Color.White
                enabled -> cs.onSurface
                else -> cs.onSurfaceVariant.copy(alpha = 0.5f)
            },
            fontWeight = FontWeight.SemiBold, fontSize = 16.sp
        )
    }
}

// ───────────────────────── finished (basic, full result screen comes next) ─────────────────────────

@Composable
fun ExamDoneScreen() {
    val s = ExamStore.session
    val cs = MaterialTheme.colorScheme
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BackHandler { ExamStore.close() }
    if (s == null) {
        LaunchedEffect(Unit) { ExamStore.close() }
        return
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = nav + 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        Text("Exam finished", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "${s.correctCount} of ${s.questions.size} correct",
            color = cs.onSurfaceVariant, fontSize = 16.sp
        )
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DoneStat("Correct", s.correctCount, ExGood, Modifier.weight(1f))
            DoneStat("Incorrect", s.wrongCount, ExBad, Modifier.weight(1f))
            DoneStat("Skipped", s.skippedCount, ExSkip, Modifier.weight(1f))
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ExBrand)
                .clickable { ExamStore.close() }.padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Done", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DoneStat(label: String, value: Int, color: Color, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(20.dp)).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$value", color = color, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = cs.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
