package com.readpilot.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

data class LanguageOption(
    val id: String,
    val label: String,
    val ttsTag: String
)

class ReadPilotEngine(
    private val context: Context,
    private val onSpeechStateChanged: (isSpeaking: Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("readpilot_prefs", Context.MODE_PRIVATE)

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsReady = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    val personas = listOf(
        "builder" to "Builder / Operator",
        "founder" to "Founder / Lead",
        "friend" to "Close Peer / Friend",
        "support" to "Client / Partner"
    )

    val tones = listOf(
        "warm" to "Warm & Human",
        "concise" to "Sharp & Brief",
        "followup" to "Nudge / Follow-Up",
        "assertive" to "Firm Boundary",
        "custom" to "Custom Direction"
    )

    val languageOptions = listOf(
        LanguageOption("pcm", "Nigerian Pidgin", "en-NG"),
        LanguageOption("en", "English", "en-NG"),
        LanguageOption("ig", "Igbo", "ig-NG"),
        LanguageOption("ha", "Hausa", "ha-NG"),
        LanguageOption("yo", "Yoruba", "yo-NG"),
        LanguageOption("es", "Spanish", "es-ES"),
        LanguageOption("fr", "French", "fr-FR"),
        LanguageOption("pt", "Portuguese", "pt-PT"),
        LanguageOption("ar", "Arabic", "ar-SA"),
        LanguageOption("de", "German", "de-DE"),
        LanguageOption("zh", "Chinese (Simplified)", "zh-CN"),
        LanguageOption("zh-TW", "Chinese (Traditional)", "zh-TW"),
        LanguageOption("ja", "Japanese", "ja-JP"),
        LanguageOption("ko", "Korean", "ko-KR"),
        LanguageOption("hi", "Hindi", "hi-IN"),
        LanguageOption("sw", "Swahili", "sw-KE"),
        LanguageOption("ru", "Russian", "ru-RU"),
        LanguageOption("it", "Italian", "it-IT"),
        LanguageOption("nl", "Dutch", "nl-NL"),
        LanguageOption("tr", "Turkish", "tr-TR"),
        LanguageOption("vi", "Vietnamese", "vi-VN"),
        LanguageOption("th", "Thai", "th-TH"),
        LanguageOption("id", "Indonesian", "id-ID"),
        LanguageOption("ms", "Malay", "ms-MY"),
        LanguageOption("bn", "Bengali", "bn-BD"),
        LanguageOption("ta", "Tamil", "ta-IN"),
        LanguageOption("te", "Telugu", "te-IN"),
        LanguageOption("mr", "Marathi", "mr-IN"),
        LanguageOption("ur", "Urdu", "ur-PK"),
        LanguageOption("fa", "Persian", "fa-IR"),
        LanguageOption("pl", "Polish", "pl-PL"),
        LanguageOption("uk", "Ukrainian", "uk-UA"),
        LanguageOption("ro", "Romanian", "ro-RO"),
        LanguageOption("el", "Greek", "el-GR"),
        LanguageOption("he", "Hebrew", "he-IL"),
        LanguageOption("am", "Amharic", "am-ET")
    )

    // Backwards-compatible pair list for spinners: Pair(id, label)
    val languages: List<Pair<String, String>> = languageOptions.map { it.id to it.label }

    val speechRates = listOf(
        0.84f to "Calm (0.84x)",
        0.90f to "Normal (0.90x)",
        1.00f to "Brisk (1.00x)"
    )

    fun isPaidPlan(): Boolean {
        return prefs.getBoolean("is_paid_plan", false)
    }

    fun setPaidPlan(enabled: Boolean) {
        prefs.edit().putBoolean("is_paid_plan", enabled).apply()
    }

    private fun getActiveByokKey(): String? {
        if (!isPaidPlan()) return null
        return prefs.getString("user_api_key", null)?.trim().takeUnless { it.isNullOrEmpty() }
    }

    fun getSpeechRate(): Float {
        return prefs.getFloat("speech_rate", 0.90f).coerceIn(0.65f, 1.30f)
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.65f, 1.30f)
        prefs.edit().putFloat("speech_rate", clamped).apply()
        if (ttsReady) {
            tts?.setSpeechRate(clamped)
        }
    }

    fun getPersonaId(): String {
        return prefs.getString("persona_id", "builder") ?: "builder"
    }

    fun setPersonaId(personaId: String) {
        prefs.edit().putString("persona_id", personaId).apply()
    }

    fun getTargetLanguageId(): String {
        return prefs.getString("target_language", "pcm") ?: "pcm"
    }

    fun setTargetLanguageId(languageId: String) {
        prefs.edit().putString("target_language", languageId).apply()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            configureVoiceForLanguage(null)

            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post { onSpeechStateChanged(true) }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post { onSpeechStateChanged(false) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { onSpeechStateChanged(false) }
                }
            })
        }
    }

    private fun configureVoiceForLanguage(languageId: String?) {
        val engine = tts ?: return
        val option = languageOptions.find { it.id.equals(languageId, ignoreCase = true) }
        val preferredLocales = buildList {
            if (option != null) {
                add(Locale.forLanguageTag(option.ttsTag))
                val baseTag = option.ttsTag.substringBefore("-")
                if (baseTag.isNotBlank()) add(Locale.forLanguageTag(baseTag))
            }
            add(Locale.forLanguageTag("en-NG"))
            add(Locale.getDefault())
            add(Locale.UK)
            add(Locale.US)
        }

        var chosenLocale: Locale? = null
        for (locale in preferredLocales) {
            val result = engine.setLanguage(locale)
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                chosenLocale = locale
                break
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && chosenLocale != null) {
            val selectedVoice = selectNaturalVoice(engine, chosenLocale)
            if (selectedVoice != null) {
                engine.voice = selectedVoice
            }
        }

        engine.setPitch(0.95f)
        engine.setSpeechRate(getSpeechRate())
    }

    private fun selectNaturalVoice(engine: TextToSpeech, targetLocale: Locale): Voice? {
        val availableVoices = try {
            engine.voices ?: return null
        } catch (_: Exception) {
            return null
        }

        val langPrefix = targetLocale.language.takeIf { it.isNotBlank() } ?: "en"
        val candidates = availableVoices.filter { voice ->
            voice.locale.language.equals(langPrefix, ignoreCase = true) &&
                !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }
        if (candidates.isEmpty()) return null

        return candidates.sortedWith(
            compareByDescending<Voice> { it.quality }
                .thenByDescending { it.locale.country.equals(targetLocale.country, ignoreCase = true) }
                .thenByDescending { it.locale.country.equals("NG", ignoreCase = true) }
                .thenByDescending { it.locale.country.equals("GB", ignoreCase = true) }
                .thenBy { if (it.isNetworkConnectionRequired) 1 else 0 }
        ).firstOrNull()
    }

    fun toggleSpeak(
        text: String,
        languageId: String? = null,
        onStatus: (String) -> Unit
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            onStatus("No text to read aloud.")
            return
        }
        if (!ttsReady) {
            onStatus("Preparing voice engine, tap Listen again...")
            return
        }
        if (tts?.isSpeaking == true) {
            tts?.stop()
            onSpeechStateChanged(false)
            onStatus("Playback stopped.")
            return
        }

        configureVoiceForLanguage(languageId)
        onSpeechStateChanged(true)
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "readpilot_utterance")
    }

    fun stopSpeaking() {
        if (tts?.isSpeaking == true) {
            tts?.stop()
            onSpeechStateChanged(false)
        }
    }

    fun draftReply(
        sourceText: String,
        toneId: String,
        personaId: String = getPersonaId(),
        mood: String = "",
        goal: String = "",
        customInstruction: String = "",
        onLoading: () -> Unit,
        onResult: (replyText: String?, statusMessage: String) -> Unit
    ) {
        val cleanText = sourceText.trim()
        if (cleanText.isEmpty()) {
            onResult(null, "Highlight or copy text first.")
            return
        }

        setPersonaId(personaId)
        onLoading()
        val paidActive = isPaidPlan()
        val byokKey = getActiveByokKey()

        ioExecutor.execute {
            try {
                val url = URL("https://readpilot-pi.vercel.app/api/reply")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20_000
                    readTimeout = 25_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }

                val bodyJson = JSONObject().apply {
                    put("threadText", cleanText)
                    put("mode", "reply")
                    put("toneId", toneId)
                    put("personaId", personaId)
                    if (mood.isNotBlank()) put("mood", mood.trim())
                    if (goal.isNotBlank()) put("goal", goal.trim())
                    if (customInstruction.isNotBlank()) put("customInstruction", customInstruction.trim())
                    put("language", "auto")
                    put("plan", if (paidActive) "paid" else "free")
                    if (byokKey != null) put("userApiKey", byokKey)
                }

                conn.outputStream.use { os ->
                    os.write(bodyJson.toString().toByteArray(Charsets.UTF_8))
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawResponse = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = if (rawResponse.isNotBlank()) JSONObject(rawResponse) else JSONObject()

                mainHandler.post {
                    if (code in 200..299 && json.has("reply")) {
                        val reply = json.getString("reply")
                        val source = json.optString("source", "ReadPilot")
                        val latency = json.optInt("latencyMs", 0)
                        val modeTag = if (byokKey != null) "BYOK" else source
                        onResult(reply, "$modeTag · ${latency}ms")
                    } else {
                        Log.w("ReadPilotEngine", "API error $code: $rawResponse")
                        onResult(null, json.optString("error", "Unable to draft reply."))
                    }
                }
            } catch (e: Exception) {
                Log.w("ReadPilotEngine", "Network failure", e)
                mainHandler.post {
                    onResult(null, "Network error — check connection and retry.")
                }
            }
        }
    }

    fun translateText(
        textToTranslate: String,
        targetLanguageId: String,
        onLoading: () -> Unit,
        onResult: (translatedText: String?, statusMessage: String) -> Unit
    ) {
        val cleanText = textToTranslate.trim()
        if (cleanText.isEmpty()) {
            onResult(null, "Nothing to translate yet.")
            return
        }

        val langOption = languageOptions.find { it.id.equals(targetLanguageId, ignoreCase = true) }
            ?: languageOptions.first()
        setTargetLanguageId(langOption.id)
        onLoading()
        val paidActive = isPaidPlan()
        val byokKey = getActiveByokKey()

        ioExecutor.execute {
            try {
                val url = URL("https://readpilot-pi.vercel.app/api/reply")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20_000
                    readTimeout = 25_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }

                val bodyJson = JSONObject().apply {
                    put("mode", "translate")
                    put("targetLanguage", langOption.id)
                    put("targetLanguageLabel", langOption.label)
                    put("plan", if (paidActive) "paid" else "free")
                    put("threadText", cleanText)
                    if (byokKey != null) put("userApiKey", byokKey)
                }

                conn.outputStream.use { os ->
                    os.write(bodyJson.toString().toByteArray(Charsets.UTF_8))
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawResponse = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = if (rawResponse.isNotBlank()) JSONObject(rawResponse) else JSONObject()

                mainHandler.post {
                    if (code in 200..299) {
                        val translated = when {
                            json.has("translatedText") -> json.getString("translatedText")
                            json.has("reply") -> json.getString("reply")
                            else -> null
                        }
                        if (!translated.isNullOrBlank()) {
                            onResult(translated.trim(), "Translated · ${langOption.label}")
                        } else {
                            onResult(fallbackPidginNormalize(cleanText, langOption.id), "Local format · ${langOption.label}")
                        }
                    } else {
                        Log.w("ReadPilotEngine", "Translate API error $code: $rawResponse")
                        onResult(fallbackPidginNormalize(cleanText, langOption.id), "Offline format · ${langOption.label}")
                    }
                }
            } catch (e: Exception) {
                Log.w("ReadPilotEngine", "Translate network failure", e)
                mainHandler.post {
                    onResult(fallbackPidginNormalize(cleanText, langOption.id), "Offline format · ${langOption.label}")
                }
            }
        }
    }

    private fun fallbackPidginNormalize(text: String, targetLanguageId: String): String {
        if (targetLanguageId != "pcm") return text
        return text
            .replace(Regex("\\bI understand\\b", RegexOption.IGNORE_CASE), "I hear you well")
            .replace(Regex("\\bPlease let me know\\b", RegexOption.IGNORE_CASE), "Abeg make you let me know")
            .replace(Regex("\\bNo problem\\b", RegexOption.IGNORE_CASE), "No wahala")
            .replace(Regex("\\bThank you\\b", RegexOption.IGNORE_CASE), "Tank you well well")
    }

    fun copyToClipboard(text: String) {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ReadPilot", text))
    }

    fun readClipboard(): String {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return clipboard.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString()?.trim().orEmpty()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        ioExecutor.shutdownNow()
    }
}