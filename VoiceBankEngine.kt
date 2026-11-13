package com.neuman.yiddishkb

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

class VoiceBankEngine(context: Context) {
    private val gson = Gson()
    private val dbFile = File(context.filesDir, "voice_fingerprints.json")
    private val voiceDatabase = mutableMapOf<String, MutableList<FloatArray>>()

    init {
        loadDatabase()
    }

    fun getSampleCount(word: String): Int = voiceDatabase[word.trim()]?.size ?: 0

    @SuppressLint("MissingPermission")
    fun recordFingerprint(durationMs: Int = 1500): FloatArray? {
        val sampleRate = 16000
        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val totalSamples = (sampleRate * durationMs) / 1000
        val audioBuffer = ShortArray(totalSamples)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) return null

        recorder.startRecording()
        var readTotal = 0
        while (readTotal < totalSamples) {
            val read = recorder.read(audioBuffer, readTotal, totalSamples - readTotal)
            if (read > 0) readTotal += read else break
        }
        recorder.stop()
        recorder.release()

        return extractCompactFingerprint(audioBuffer)
    }

    fun saveSampleForWord(word: String, fingerprint: FloatArray): Int {
        val clean = word.trim()
        if (clean.isEmpty()) return 0
        val list = voiceDatabase.getOrPut(clean) { mutableListOf() }
        if (list.size >= 20) list.removeAt(0)
        list.add(fingerprint)
        saveDatabase()
        return list.size
    }

    fun recognizeWord(liveFingerprint: FloatArray): String? {
        if (voiceDatabase.isEmpty()) return null
        var bestWord: String? = null
        var bestDistance = Float.MAX_VALUE

        for ((word, samples) in voiceDatabase) {
            for (saved in samples) {
                val dist = dynamicTimeWarpingDistance(liveFingerprint, saved)
                if (dist < bestDistance) {
                    bestDistance = dist
                    bestWord = word
                }
            }
        }
        return if (bestDistance < 0.38f) bestWord else null
    }

    private fun extractCompactFingerprint(samples: ShortArray): FloatArray {
        val frameSize = 400
        val numFrames = samples.size / frameSize
        val rawFeatures = FloatArray(numFrames)
        var maxVal = 0.001f

        for (i in 0 until numFrames) {
            var sumSq = 0.0
            var zeroCrossings = 0
            val offset = i * frameSize
            for (j in 0 until frameSize) {
                val v = samples[offset + j] / 32768f
                sumSq += v * v
                if (j > 0 && ((samples[offset + j] >= 0) != (samples[offset + j - 1] >= 0))) {
                    zeroCrossings++
                }
            }
            val rms = sqrt(sumSq / frameSize).toFloat()
            val zcr = zeroCrossings.toFloat() / frameSize
            val combined = (rms * 0.75f) + (zcr * 0.25f)
            rawFeatures[i] = combined
            if (combined > maxVal) maxVal = combined
        }

        val threshold = maxVal * 0.15f
        val start = rawFeatures.indexOfFirst { it > threshold }.coerceAtLeast(0)
        val end = rawFeatures.indexOfLast { it > threshold }.coerceAtLeast(start)
        val trimmed = rawFeatures.sliceArray(start..end)
        return FloatArray(trimmed.size) { idx -> trimmed[idx] / maxVal }
    }

    private fun dynamicTimeWarpingDistance(seqA: FloatArray, seqB: FloatArray): Float {
        if (seqA.isEmpty() || seqB.isEmpty()) return Float.MAX_VALUE
        val n = seqA.size
        val m = seqB.size
        val dtw = Array(n + 1) { FloatArray(m + 1) { Float.MAX_VALUE } }
        dtw[0][0] = 0f

        for (i in 1..n) {
            for (j in 1..m) {
                val cost = abs(seqA[i - 1] - seqB[j - 1])
                dtw[i][j] = cost + min(dtw[i - 1][j], min(dtw[i][j - 1], dtw[i - 1][j - 1]))
            }
        }
        return dtw[n][m] / (n + m)
    }

    private fun saveDatabase() {
        dbFile.writeText(gson.toJson(voiceDatabase))
    }

    private fun loadDatabase() {
        try {
            if (dbFile.exists()) {
                val type = object : TypeToken<MutableMap<String, MutableList<FloatArray>>>() {}.type
                val loaded: MutableMap<String, MutableList<FloatArray>> = gson.fromJson(dbFile.readText(), type)
                voiceDatabase.putAll(loaded)
            }
        } catch (_: Exception) { }
    }
}
