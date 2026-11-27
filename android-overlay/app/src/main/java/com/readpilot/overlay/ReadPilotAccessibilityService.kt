package com.readpilot.overlay

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

class ReadPilotAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private var rootOverlay: LinearLayout? = null
    private var panelContainer: LinearLayout? = null
    private var replyInput: EditText? = null
    private var statusLabel: TextView? = null
    private var toneSpinner: Spinner? = null
    private var listenButton: Button? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var capturedSelection: String = ""

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val tones = listOf(
        "warm" to "Warm & Human",
        "concise" to "Sharp & Brief",
        "followup" to "Nudge / Follow-Up",
        "assertive" to "Firm Boundary"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        tts = TextToSpeech(this, this)
        if (rootOverlay == null) {
            buildFloatingOverlay()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val langResult = tts?.setLanguage(Locale.getDefault())
            ttsReady = langResult != TextToSpeech.LANG_MISSING_DATA &&
                langResult != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(1.05f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post { listenButton?.text = "⏹ Stop" }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post { listenButton?.text = "🔊 Listen" }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { listenButton?.text = "🔊 Listen" }
                }
            })
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() == packageName) return

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            val sourceText = event.source?.text?.toString()
                ?: event.text?.joinToString(" ")?.takeIf { it.isNotBlank() }

            if (!sourceText.isNullOrBlank()) {
                val start = event.fromIndex.coerceIn(0, sourceText.length)
                val end = event.toIndex.coerceIn(0, sourceText.length)
                if (end > start) {
                    val slice = sourceText.substring(start, end).trim()
                    if (slice.length > 2) {
                        updateCapturedSelection(slice)
                        return
                    }
                }
            }
        }

        val rootNode = rootInActiveWindow ?: return
        val selectedSlice = findSelectedTextInTree(rootNode)
        if (!selectedSlice.isNullOrBlank() && selectedSlice.length > 2) {
            updateCapturedSelection(selectedSlice)
        }
    }

    private fun findSelectedTextInTree(node: AccessibilityNodeInfo?): String? {
        if (node == null) return null
        val text = node.text?.toString()
        if (!text.isNullOrBlank()) {
            val start = node.textSelectionStart
            val end = node.textSelectionEnd
            if (start >= 0 && end > start && end <= text.length) {
                return text.substring(start, end).trim()
            }
        }
        for (i in 0 until node.childCount) {
            val match = findSelectedTextInTree(node.getChild(i))
            if (!match.isNullOrBlank()) return match
        }
        return null
    }

    private fun updateCapturedSelection(text: String) {
        if (text == capturedSelection) return
        capturedSelection = text
        mainHandler.post {
            statusLabel?.text = "Selected ${text.length} chars · Ready"
        }
    }

    private fun buildFloatingOverlay() {
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(180)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FAF9F6"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#D4D4D8"))
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleView = TextView(this).apply {
            text = "ReadPilot Copilot"
            setTextColor(Color.parseColor("#111113"))
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = Button(this).apply {
            text = "✕"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setOnClickListener {
                panel.visibility = View.GONE
                setWindowFocusable(params, false)
            }
        }

        headerRow.addView(titleView)
        headerRow.addView(closeBtn)

        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@ReadPilotAccessibilityService,
                android.R.layout.simple_spinner_dropdown_item,
                tones.map { it.second }
            )
        }
        toneSpinner = spinner

        val draftBox = EditText(this).apply {
            hint = "Highlight text in any app, then tap Draft..."
            setTextColor(Color.parseColor("#111113"))
            setHintTextColor(Color.parseColor("#71717A"))
            textSize = 14f
            minLines = 3
            maxLines = 6
            setBackgroundColor(Color.WHITE)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        replyInput = draftBox

        val status = TextView(this).apply {
            text = "Highlight text in any app to listen or reply"
            setTextColor(Color.parseColor("#52525B"))
            textSize = 11f
            setPadding(0, dp(6), 0, dp(8))
        }
        statusLabel = status

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val copyBtn = Button(this).apply {
            text = "Copy"
            setOnClickListener {
                val text = draftBox.text.toString().trim()
                if (text.isNotEmpty()) {
                    copyToClipboard(text)
                    status.text = "Copied to clipboard"
                }
            }
        }

        val pasteBtn = Button(this).apply {
            text = "Paste"
            setOnClickListener {
                val text = draftBox.text.toString().trim()
                if (text.isNotEmpty()) {
                    copyToClipboard(text)
                    val inserted = pasteIntoFocusedInput(text)
                    status.text = if (inserted) "Inserted into reply box" else "Copied — tap reply box & paste"
                }
            }
        }

        val draftBtn = Button(this).apply {
            text = "Draft"
            setBackgroundColor(Color.parseColor("#E15A32"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val toneId = tones[spinner.selectedItemPosition].first
                requestHumanReply(toneId)
            }
        }

        actionRow.addView(copyBtn)
        actionRow.addView(pasteBtn)
        actionRow.addView(draftBtn)

        panel.addView(headerRow)
        panel.addView(spinner)
        panel.addView(draftBox, LinearLayout.LayoutParams(dp(292), LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(status)
        panel.addView(actionRow)
        panelContainer = panel

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111113"))
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1), Color.parseColor("#27272A"))
            }
        }

        val btnListen = Button(this).apply {
            text = "🔊"
            contentDescription = "Listen Aloud"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setTextColor(Color.parseColor("#FAF9F6"))
            setBackgroundColor(Color.parseColor("#27272A"))
            setOnClickListener { toggleSpeak() }
        }
        listenButton = btnListen

        val btnReply = Button(this).apply {
            text = "✨ Reply"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#E15A32"))
            setOnClickListener {
                val willOpen = panel.visibility != View.VISIBLE
                panel.visibility = if (willOpen) View.VISIBLE else View.GONE
                setWindowFocusable(params, willOpen)
                if (willOpen && capturedSelection.isNotBlank() && draftBox.text.isBlank()) {
                    val toneId = tones[spinner.selectedItemPosition].first
                    requestHumanReply(toneId)
                }
            }
        }

        pill.addView(btnListen)
        pill.addView(btnReply)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var dragged = false

        val dragListener = View.OnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    dragged = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        dragged = true
                    }
                    params.x = (initialX - dx).coerceAtLeast(0)
                    params.y = (initialY + dy).coerceAtLeast(0)
                    windowManager.updateViewLayout(container, params)
                    dragged
                }
                MotionEvent.ACTION_UP -> dragged
                else -> false
            }
        }
        pill.setOnTouchListener(dragListener)

        val panelLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) }

        container.addView(panel, panelLp)
        container.addView(pill)
        rootOverlay = container

        windowManager.addView(container, params)
    }

    private fun setWindowFocusable(params: WindowManager.LayoutParams, focusable: Boolean) {
        params.flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        rootOverlay?.let { windowManager.updateViewLayout(it, params) }
    }

    private fun toggleSpeak() {
        val textToSpeak = replyInput?.text?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
            ?: capturedSelection

        if (textToSpeak.isBlank()) {
            Toast.makeText(this, "Highlight text first", Toast.LENGTH_SHORT).show()
            return
        }
        if (!ttsReady) {
            Toast.makeText(this, "Preparing voice engine...", Toast.LENGTH_SHORT).show()
            return
        }
        if (tts?.isSpeaking == true) {
            tts?.stop()
            listenButton?.text = "🔊"
            return
        }
        listenButton?.text = "⏹"
        tts?.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, "readpilot_speech_id")
    }

    private fun requestHumanReply(toneId: String) {
        val threadText = capturedSelection.trim()
        if (threadText.isEmpty()) {
            statusLabel?.text = "Highlight a message on screen first."
            return
        }

        statusLabel?.text = "Drafting human reply..."
        val prefs = getSharedPreferences("readpilot_prefs", Context.MODE_PRIVATE)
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
                    put("threadText", threadText)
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
                        replyInput?.setText(json.getString("reply"))
                        val source = json.optString("source", "ReadPilot")
                        val latency = json.optInt("latencyMs", 0)
                        statusLabel?.text = "$source (${latency}ms)"
                    } else {
                        Log.w("ReadPilotService", "Reply API returned $code: $rawResponse")
                        statusLabel?.text = json.optString("error", "Unable to draft reply.")
                    }
                }
            } catch (e: Exception) {
                Log.w("ReadPilotService", "Network request failed", e)
                mainHandler.post {
                    statusLabel?.text = "Network error — check connection and retry."
                }
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ReadPilot Reply", text))
    }

    private fun pasteIntoFocusedInput(text: String): Boolean {
        val focused = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                return true
            }
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    override fun onInterrupt() {
        tts?.stop()
    }

    override fun onDestroy() {
        tts?.shutdown()
        rootOverlay?.let {
            try {
                windowManager.removeView(it)
            } catch (e: Exception) {
                Log.w("ReadPilotService", "Error removing overlay", e)
            }
        }
        ioExecutor.shutdownNow()
        super.onDestroy()
    }
}