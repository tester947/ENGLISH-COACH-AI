package com.englishcoach.ai.ai

/**
 * Pronunciation estimate: aligns recognised words with the target phrase.
 * Recognition is not a complete accent measure (blueprint 8.3) – shown as an estimate.
 */
object PronunciationEvaluator {

    private fun words(s: String) = Regex("[a-z0-9']+").findAll(s.lowercase()).map { it.value }.toList()

    /** Levenshtein-based similarity 0..1. */
    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        return 1.0 - d[a.length][b.length].toDouble() / maxOf(a.length, b.length)
    }

    fun evaluate(target: String, transcript: String): EvaluateResponse {
        val t = words(target)
        val h = words(transcript)
        val display = Regex("[A-Za-z0-9']+").findAll(target).map { it.value }.toList()
        if (t.isEmpty()) return EvaluateResponse(0, emptyList(), "No target phrase.")
        // Needleman–Wunsch style alignment: match (exact=2, close=1), gaps cost 0.
        val n = t.size; val m = h.size
        val score = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) for (j in 1..m) {
            val sim = similarity(t[i - 1], h[j - 1])
            val pair = if (sim == 1.0) 2 else if (sim >= 0.6) 1 else Int.MIN_VALUE / 4
            score[i][j] = maxOf(score[i - 1][j], score[i][j - 1], score[i - 1][j - 1] + pair)
        }
        val status = Array(n) { "missing" }
        var i = n; var j = m
        while (i > 0 && j > 0) {
            val sim = similarity(t[i - 1], h[j - 1])
            val pair = if (sim == 1.0) 2 else if (sim >= 0.6) 1 else Int.MIN_VALUE / 4
            when {
                score[i][j] == score[i - 1][j - 1] + pair -> { status[i - 1] = if (pair == 2) "ok" else "unclear"; i--; j-- }
                score[i][j] == score[i - 1][j] -> i--
                else -> j--
            }
        }
        val points = status.sumOf { if (it == "ok") 1.0 else if (it == "unclear") 0.5 else 0.0 }
        val extra = maxOf(0, h.size - t.size)
        val pct = ((100 * points / n).toInt() - minOf(15, extra * 3)).coerceIn(0, 100)
        val weak = status.indices.filter { status[it] != "ok" }.map { display.getOrElse(it) { t[it] } }
        val feedback = when {
            pct >= 90 -> "Very clear – every word was recognised."
            weak.isNotEmpty() -> "Practise these words slowly: ${weak.take(5).joinToString(", ")}."
            else -> "Good. Try to speak a little more steadily."
        }
        return EvaluateResponse(pct, t.indices.map { WordFeedback(display.getOrElse(it) { t[it] }, status[it]) }, feedback)
    }
}
