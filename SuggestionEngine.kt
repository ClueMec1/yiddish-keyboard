package com.neuman.yiddishkb

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

class SuggestionEngine(context: Context) {
    private val gson = Gson()
    private val yiFile = File(context.filesDir, "yi_ngrams.json")
    private val enFile = File(context.filesDir, "en_ngrams.json")

    private var yiFreq = mutableMapOf(
        "וואָס" to 50, "מאַכסטו" to 45, "אַ" to 60, "דאַנק" to 48, "שלום" to 40,
        "עליכם" to 39, "גוט" to 42, "מאָרגן" to 35, "יאָ" to 55, "ניין" to 50,
        "איך" to 58, "דו" to 52, "מיר" to 44, "זייער" to 38, "גוטע" to 36
    )
    private var enFreq = mutableMapOf(
        "the" to 60, "you" to 55, "how" to 50, "are" to 48, "thanks" to 45,
        "good" to 44, "yes" to 42, "no" to 40, "what" to 38, "please" to 36
    )

    private var yiBigrams = mutableMapOf("וואָס" to mutableMapOf("מאַכסטו" to 30, "הערט" to 20))
    private var enBigrams = mutableMapOf("how" to mutableMapOf("are" to 30, "is" to 20))

    init {
        loadFromDisk()
    }

    fun getSuggestions(prefix: String, previousWord: String, isYiddish: Boolean): List<String> {
        val freqMap = if (isYiddish) yiFreq else enFreq
        val bigramMap = if (isYiddish) yiBigrams else enBigrams

        if (prefix.isEmpty() && previousWord.isNotEmpty()) {
            val nextCandidates = bigramMap[previousWord.lowercase()]
            if (!nextCandidates.isNullOrEmpty()) {
                return nextCandidates.entries.sortedByDescending { it.value }.take(4).map { it.key }
            }
        }

        if (prefix.isEmpty()) {
            return freqMap.entries.sortedByDescending { it.value }.take(4).map { it.key }
        }

        val cleanPrefix = prefix.lowercase()
        return freqMap.entries
            .filter { it.key.lowercase().startsWith(cleanPrefix) }
            .sortedByDescending { it.value }
            .take(4)
            .map { it.key }
    }

    fun learnWord(word: String, previousWord: String, isYiddish: Boolean) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        val freqMap = if (isYiddish) yiFreq else enFreq
        val bigramMap = if (isYiddish) yiBigrams else enBigrams

        freqMap[clean] = (freqMap[clean] ?: 0) + 1
        if (previousWord.isNotEmpty()) {
            val prevKey = previousWord.lowercase()
            val inner = bigramMap.getOrPut(prevKey) { mutableMapOf() }
            inner[clean] = (inner[clean] ?: 0) + 1
        }
        saveToDisk()
    }

    private fun saveToDisk() {
        yiFile.writeText(gson.toJson(Pair(yiFreq, yiBigrams)))
        enFile.writeText(gson.toJson(Pair(enFreq, enBigrams)))
    }

    private fun loadFromDisk() {
        try {
            if (yiFile.exists()) {
                val type = object : TypeToken<Pair<MutableMap<String, Int>, MutableMap<String, MutableMap<String, Int>>>>() {}.type
                val loaded: Pair<MutableMap<String, Int>, MutableMap<String, MutableMap<String, Int>>> = gson.fromJson(yiFile.readText(), type)
                yiFreq = loaded.first
                yiBigrams = loaded.second
            }
            if (enFile.exists()) {
                val type = object : TypeToken<Pair<MutableMap<String, Int>, MutableMap<String, MutableMap<String, Int>>>>() {}.type
                val loaded: Pair<MutableMap<String, Int>, MutableMap<String, MutableMap<String, Int>>> = gson.fromJson(enFile.readText(), type)
                enFreq = loaded.first
                enBigrams = loaded.second
            }
        } catch (_: Exception) { }
    }
}
