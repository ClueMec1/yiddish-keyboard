package com.neuman.yiddishkb

import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import kotlinx.coroutines.*

class YiddishKeyboardService : InputMethodService() {

    private var isYiddish = true
    private val currentWord = StringBuilder()
    private var previousWord = ""
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private lateinit var suggestionBar: LinearLayout
    private lateinit var keyRowsContainer: LinearLayout
    private lateinit var spaceButton: Button
    private lateinit var micButton: Button

    private lateinit var suggestionEngine: SuggestionEngine
    private lateinit var voiceEngine: VoiceBankEngine

    private val yiddishRows = listOf(
        listOf("פ", "ם", "ן", "ו", "ט", "א", "ר", "ק", "אַ", "אָ"),
        listOf("ש", "ד", "ג", "כ", "ע", "י", "ח", "ל", "ך", "ף"),
        listOf("ז", "ס", "ב", "ה", "נ", "מ", "צ", "ת", "ץ", "׳")
    )

    private val englishRows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m", ",", ".")
    )

    override fun onCreate() {
        super.onCreate()
        suggestionEngine = SuggestionEngine(applicationContext)
        voiceEngine = VoiceBankEngine(applicationContext)
    }

    override fun onCreateInputView(): View {
        val root = layoutInflater.inflate(R.layout.keyboard_view, null)
        suggestionBar = root.findViewById(R.id.suggestion_bar)
        keyRowsContainer = root.findViewById(R.id.key_rows_container)
        spaceButton = root.findViewById(R.id.btn_space)
        micButton = root.findViewById(R.id.btn_mic)

        renderKeyboard()
        refreshSuggestions()

        root.findViewById<Button>(R.id.btn_lang_switch).setOnClickListener {
            isYiddish = !isYiddish
            currentWord.clear()
            spaceButton.text = if (isYiddish) "ייִדיש" else "English"
            renderKeyboard()
            refreshSuggestions()
        }

        spaceButton.setOnClickListener { commitSeparator(" ") }

        root.findViewById<Button>(R.id.btn_backspace).setOnClickListener {
            currentInputConnection?.deleteSurroundingText(1, 0)
            if (currentWord.isNotEmpty()) {
                currentWord.deleteCharAt(currentWord.length - 1)
            }
            refreshSuggestions()
        }

        root.findViewById<Button>(R.id.btn_enter).setOnClickListener {
            commitSeparator("
")
        }

        micButton.setOnClickListener {
            micButton.text = "Listening..."
            scope.launch(Dispatchers.IO) {
                val fingerprint = voiceEngine.recordFingerprint(1500)
                val matched = fingerprint?.let { voiceEngine.recognizeWord(it) }
                withContext(Dispatchers.Main) {
                    micButton.text = "🎤 Speak"
                    if (!matched.isNullOrEmpty()) {
                        currentInputConnection?.commitText("$matched ", 1)
                        previousWord = matched
                        currentWord.clear()
                        refreshSuggestions()
                    }
                }
            }
        }

        return root
    }

    private fun renderKeyboard() {
        keyRowsContainer.removeAllViews()
        val rows = if (isYiddish) yiddishRows else englishRows

        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpToPx(48)
                ).apply { topMargin = dpToPx(4) }
            }

            for (char in row) {
                val keyBtn = Button(this).apply {
                    text = char
                    textSize = 18f
                    setTextColor(Color.WHITE)
                    setBackgroundColor(Color.parseColor("#1E1E24"))
                    setPadding(0, 0, 0, 0)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginEnd = dpToPx(3)
                    }
                    setOnClickListener {
                        currentInputConnection?.commitText(char, 1)
                        currentWord.append(char)
                        refreshSuggestions()
                    }
                }
                rowLayout.addView(keyBtn)
            }
            keyRowsContainer.addView(rowLayout)
        }
    }

    private fun commitSeparator(sep: String) {
        currentInputConnection?.commitText(sep, 1)
        val finished = currentWord.toString().trim()
        if (finished.isNotEmpty()) {
            suggestionEngine.learnWord(finished, previousWord, isYiddish)
            previousWord = finished
        }
        currentWord.clear()
        refreshSuggestions()
    }

    private fun refreshSuggestions() {
        val suggestions = suggestionEngine.getSuggestions(currentWord.toString(), previousWord, isYiddish)
        suggestionBar.removeAllViews()
        for (word in suggestions) {
            val chip = Button(this).apply {
                text = word
                textSize = 14f
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#25252D"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dpToPx(36)
                ).apply { marginEnd = dpToPx(6) }
                setOnClickListener {
                    currentInputConnection?.deleteSurroundingText(currentWord.length, 0)
                    currentInputConnection?.commitText("$word ", 1)
                    suggestionEngine.learnWord(word, previousWord, isYiddish)
                    previousWord = word
                    currentWord.clear()
                    refreshSuggestions()
                }
            }
            suggestionBar.addView(chip)
        }
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
