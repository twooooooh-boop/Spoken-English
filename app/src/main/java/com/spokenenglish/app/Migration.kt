package com.spokenenglish.app

import android.content.Context

/**
 * One-time move of saved progress to the sorted vocab lists.
 * assets/vocab_map/<letter>.txt line N lists the new serials (comma separated) for old serial N.
 */
object Migration {
    const val VERSION = 2

    fun readMap(ctx: Context, c: Char): List<List<Int>> =
        ctx.assets.open("vocab_map/$c.txt").bufferedReader().readLines().map { line ->
            line.split(",").mapNotNull { it.trim().toIntOrNull() }
        }

    fun remap(old: Set<Int>, map: List<List<Int>>): Set<Int> =
        old.flatMap { s -> map.getOrNull(s - 1) ?: emptyList() }.toSet()

    fun run(ctx: Context, data: List<List<Word>>, store: Store, history: ExamHistory) {
        val sp = ctx.getSharedPreferences("meta", Context.MODE_PRIVATE)
        if (sp.getInt("vocab_v", 1) >= VERSION) return
        try {
            ('a'..'z').forEach { c ->
                val old = store.load(c)
                if (old.isNotEmpty()) store.save(c, remap(old, readMap(ctx, c)))
            }
            val recs = history.load()
            if (recs.isNotEmpty()) {
                history.replaceAll(recs.map { r ->
                    ExamRecord(
                        r.id, r.letters, r.onlyDone,
                        r.questions.map { q ->
                            val wi = data.getOrNull(q.li)?.indexOfFirst { it.word.equals(q.word, true) } ?: -1
                            ExamQuestion(q.li, if (wi >= 0) wi else q.wi, q.word, q.options, q.correct)
                        },
                        r.answers
                    )
                })
            }
            sp.edit().putInt("vocab_v", VERSION).apply()
        } catch (e: Exception) {
            // leave progress as it was; will retry next launch
        }
    }
}
