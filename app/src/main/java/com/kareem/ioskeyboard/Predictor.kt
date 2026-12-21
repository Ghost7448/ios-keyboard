package com.kareem.ioskeyboard

import android.content.Context

/**
 * Small offline predictor: a frequency ordered word list per language, prefix
 * suggestions and one-edit autocorrection. No network, no analytics.
 */
class Predictor(private val context: Context) {

    private val order = HashMap<String, List<String>>()
    private val rank = HashMap<String, HashMap<String, Int>>()
    private val learned = HashSet<String>()
    private val prefixBuckets = HashMap<String, HashMap<String, List<String>>>()

    private val latin = ('a'..'z').toList()
    private val arabic = "ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي".toList()

    fun load() {
        for (lang in arrayOf("en", "ar")) {
            val asset = if (lang == "en") "en_words.txt" else "ar_words.txt"
            val list = context.assets.open(asset).bufferedReader().use { r ->
                r.readLines().map { it.trim() }.filter { it.isNotEmpty() }
            }
            order[lang] = list
            val r = HashMap<String, Int>(list.size * 2)
            val buckets = HashMap<String, MutableList<String>>()
            for (i in list.indices) {
                val word = list[i]
                r[word] = i
                if (word.length >= 2) {
                    buckets.getOrPut(word.substring(0, 2)) { ArrayList() }.add(word)
                }
            }
            rank[lang] = r
            prefixBuckets[lang] = buckets.mapValues { it.value.toList() }.toMutableMap()
        }
    }

    fun learn(word: String) {
        val w = word.lowercase()
        if (w.length > 1) learned.add(w)
    }

    fun isWord(word: String, lang: String): Boolean {
        val w = word.lowercase()
        return learned.contains(w) || rank[lang]?.containsKey(w) == true
    }

    /** Up to [limit] words starting with [prefix], most frequent first. */
    fun suggest(prefix: String, lang: String, limit: Int = 3): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val p = prefix.lowercase()
        val list = if (p.length >= 2) {
            prefixBuckets[lang]?.get(p.substring(0, 2)) ?: emptyList()
        } else {
            order[lang] ?: return emptyList()
        }
        val out = ArrayList<String>(limit)
        for (w in list) {
            if (w.length <= p.length) continue
            if (!w.startsWith(p)) continue
            out.add(w)
            if (out.size >= limit) break
        }
        return out
    }

    /** The best one-edit correction for [word], or null when the word is fine or unknown. */
    fun correct(word: String, lang: String): String? {
        val w = word.lowercase()
        if (w.length < 3) return null
        val ranks = rank[lang] ?: return null
        if (ranks.containsKey(w) || learned.contains(w)) return null
        val alphabet = if (lang == "ar") arabic else latin
        var best: String? = null
        var bestRank = Int.MAX_VALUE
        for (candidate in edits1(w, alphabet)) {
            val r = ranks[candidate] ?: continue
            if (r < bestRank) {
                bestRank = r
                best = candidate
            }
        }
        return best
    }

    private fun edits1(word: String, alphabet: List<Char>): Set<String> {
        val out = HashSet<String>()
        val n = word.length
        for (i in 0..n) {
            val a = word.substring(0, i)
            val b = word.substring(i)
            if (b.length > 1) {
                out.add(a + b.substring(1))
                out.add(a + b[1] + b[0] + b.substring(2))
            }
            if (b.isNotEmpty()) {
                val rest = b.substring(1)
                for (c in alphabet) out.add(a + c + rest)
            }
            for (c in alphabet) out.add(a + c + b)
        }
        return out
    }
}
