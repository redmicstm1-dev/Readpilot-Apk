package com.readpilot.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class ReadPilotEngine(
    private val context: Context,
    private val onSpeechStateChanged: (isSpeaking: Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var ttsReady = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    val tones = listOf(
        "warm" to "Warm & Human",
        "concise" to "Sharp & Brief",
        "followup" to "Nudge / Follow-Up",
        "assertive" to "Firm Boundary"
    )

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val langResult = tts?.setLanguage(Locale.getDefault())
            ttsReady = langResult != TextToSpeech.LANG_MISSING_DATA &&
                langResult != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(1.05f)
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

    fun toggleSpeak(text: String, onStatus: (String) -> Unit) {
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
            return
        }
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
        onLoading: () -> Unit,
        onResult: (replyText: String?, statusMessage: String) -> Unit
    ) {
        val cleanText = sourceText.trim()
        if (cleanText.isEmpty()) {
            onResult(null, "Highlight or copy text first.")
            return
        }

        onLoading()
        val prefs = context.getSharedPreferences("readpilot_prefs", Context.MODE_PRIVATE)
        val savedKey = prefs.getString("user_api_key", null)?.trim().takeUnless { it.isNullOrEmpty() }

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
                    put("toneId", toneId)
                    if (savedKey != null) put("userApiKey", savedKey)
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
                        onResult(reply, "$source · ${latency}ms")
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

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ReadPilot", text))
    }

    fun readClipboard(): String {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        ioExecutor.shutdownNow()
    }
}