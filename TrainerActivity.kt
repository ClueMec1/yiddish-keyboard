package com.neuman.yiddishkb

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

class TrainerActivity : AppCompatActivity() {
    private lateinit var voiceEngine: VoiceBankEngine
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_trainer)

        voiceEngine = VoiceBankEngine(applicationContext)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
        }

        val etWord = findViewById<EditText>(R.id.et_target_word)
        val btnRecord = findViewById<Button>(R.id.btn_record_sample)
        val tvCount = findViewById<TextView>(R.id.tv_sample_count)
        val btnSettings = findViewById<Button>(R.id.btn_open_settings)

        btnRecord.setOnClickListener {
            val word = etWord.text.toString().trim()
            if (word.isEmpty()) {
                tvCount.text = "Please type a word first!"
                return@setOnClickListener
            }

            btnRecord.isEnabled = false
            btnRecord.text = "🔴 Recording... Speak now!"

            scope.launch(Dispatchers.IO) {
                val fp = voiceEngine.recordFingerprint(1500)
                val count = if (fp != null) voiceEngine.saveSampleForWord(word, fp) else -1
                withContext(Dispatchers.Main) {
                    btnRecord.isEnabled = true
                    btnRecord.text = "🎙️ Tap to Record Sample (1.5s)"
                    tvCount.text = if (count > 0) {
                        "Saved Samples for '$word': $count / 20"
                    } else {
                        "Mic error—make sure Microphone permission is allowed."
                    }
                }
            }
        }

        btnSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
