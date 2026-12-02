package com.readpilot.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var engine: ReadPilotEngine
    private var rootOverlay: LinearLayout? = null
    private var panelContainer: LinearLayout? = null
    private var replyInput: EditText? = null
    private var statusLabel: TextView? = null
    private var listenButton: Button? = null
    private var listenDraftButton: Button? = null
    private var latestClipboardText: String = ""

    companion object {
        const val CHANNEL_ID = "readpilot_bubble_channel"
        const val NOTIFICATION_ID = 1001
        var isRunning = false
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        engine = ReadPilotEngine(this) { isSpeaking ->
            listenButton?.text = if (isSpeaking) "⏹" else "🔊"
            listenDraftButton?.text = if (isSpeaking) "⏹ Stop Draft" else "🔊 Listen Draft"
        }
        startForegroundNotification()
        buildFloatingBubble()
    }

    private fun startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ReadPilot Floating Bubble",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("ReadPilot Bubble Active")
            .setContentText("Copy text in any app, then tap the bubble to listen, translate, or draft.")
            .setSmallIcon(R.drawable.readpilot_logo)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    private fun buildFloatingBubble() {
        val metrics = resources.displayMetrics
        val density = metrics.density
        fun dp(value: Int): Int = (value * density).toInt()
        val maxBubbleX = (metrics.widthPixels - dp(80)).coerceAtLeast(0)
        val maxBubbleY = (metrics.heightPixels - dp(120)).coerceAtLeast(0)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(200)
            alpha = 0.96f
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

        val dismissBubbleBtn = Button(this).apply {
            text = "Hide"
            minWidth = 0
            minimumWidth = 0
            textSize = 11f
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setOnClickListener {
                stopSelf()
            }
        }

        val closeBtn = Button(this).apply {
            text = "✕"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(8), dp(2), dp(8), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(4) }
            setOnClickListener {
                panel.visibility = View.GONE
                setWindowFocusable(params, false)
            }
        }
        headerRow.addView(titleView)
        headerRow.addView(dismissBubbleBtn)
        headerRow.addView(closeBtn)

        val personaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }

        val personaSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@FloatingBubbleService,
                android.R.layout.simple_spinner_dropdown_item,
                engine.personas.map { it.second }
            )
            val savedPersonaIdx = engine.personas.indexOfFirst { it.first == engine.getPersonaId() }
            if (savedPersonaIdx >= 0) setSelection(savedPersonaIdx, false)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    val personaId = engine.personas.getOrNull(position)?.first ?: return
                    engine.setPersonaId(personaId)
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }
        personaRow.addView(personaSpinner)

        val selectorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }

        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@FloatingBubbleService,
                android.R.layout.simple_spinner_dropdown_item,
                engine.tones.map { it.second }
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val languageSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@FloatingBubbleService,
                android.R.layout.simple_spinner_dropdown_item,
                engine.languages.map { it.second }
            )
            val savedLangIndex = engine.languages.indexOfFirst { it.first == engine.getTargetLanguageId() }
            if (savedLangIndex >= 0) {
                setSelection(savedLangIndex, false)
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    val langId = engine.languages.getOrNull(position)?.first ?: return
                    engine.setTargetLanguageId(langId)
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        selectorRow.addView(spinner)
        selectorRow.addView(languageSpinner)

        val intentRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                dp(292),
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }

        val moodInput = EditText(this).apply {
            hint = "Mood (e.g. calm)"
            setTextColor(Color.parseColor("#111113"))
            setHintTextColor(Color.parseColor("#71717A"))
            textSize = 12f
            singleLine = true
            setBackgroundColor(Color.WHITE)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val goalInput = EditText(this).apply {
            hint = "Goal (e.g. set call)"
            setTextColor(Color.parseColor("#111113"))
            setHintTextColor(Color.parseColor("#71717A"))
            textSize = 12f
            singleLine = true
            setBackgroundColor(Color.WHITE)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
        }

        intentRow.addView(moodInput)
        intentRow.addView(goalInput)

        val draftBox = EditText(this).apply {
            hint = "Copy text in any app, then tap Draft..."
            setTextColor(Color.parseColor("#111113"))
            setHintTextColor(Color.parseColor("#71717A"))
            textSize = 14f
            minLines = 3
            maxLines = 6
            setBackgroundColor(Color.WHITE)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(292), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
        replyInput = draftBox

        val status = TextView(this).apply {
            text = "Copy text in any app, then tap 🔊 or ✨ Reply"
            setTextColor(Color.parseColor("#52525B"))
            textSize = 11f
            setPadding(0, dp(6), 0, dp(6))
        }
        statusLabel = status

        val listenDraftBtn = Button(this).apply {
            text = "🔊 Listen Draft"
            minWidth = 0
            minimumWidth = 0
            textSize = 11f
            setPadding(dp(10), dp(5), dp(10), dp(5))
            setOnClickListener {
                val outText = draftBox.text.toString().trim()
                if (outText.isEmpty()) {
                    status.text = "No draft or translation to play yet."
                    return@setOnClickListener
                }
                val selectedLang = engine.languages.getOrNull(languageSpinner.selectedItemPosition)?.first
                    ?: engine.getTargetLanguageId()
                engine.toggleSpeak(outText, selectedLang) { msg -> status.text = msg }
            }
        }
        listenDraftButton = listenDraftBtn

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }

        val copyBtn = Button(this).apply {
            text = "Copy"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener {
                val text = draftBox.text.toString().trim()
                if (text.isNotEmpty()) {
                    engine.copyToClipboard(text)
                    status.text = "Copied reply to clipboard"
                }
            }
        }

        val translateBtn = Button(this).apply {
            text = "Translate"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setBackgroundColor(Color.parseColor("#27272A"))
            setTextColor(Color.parseColor("#FAF9F6"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
            setOnClickListener {
                val targetLang = engine.languages[languageSpinner.selectedItemPosition]
                val sourceForTranslation = draftBox.text.toString().trim().ifEmpty {
                    engine.readClipboard().ifEmpty { latestClipboardText }
                }
                engine.translateText(
                    textToTranslate = sourceForTranslation,
                    targetLanguageId = targetLang.first,
                    onLoading = { status.text = "Translating to ${targetLang.second}..." },
                    onResult = { translated, msg ->
                        if (translated != null) draftBox.setText(translated)
                        status.text = msg
                    }
                )
            }
        }

        val draftBtn = Button(this).apply {
            text = "✨ Draft"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setBackgroundColor(Color.parseColor("#E15A32"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
            setOnClickListener {
                val clip = engine.readClipboard().ifEmpty { latestClipboardText }
                if (clip.isBlank()) {
                    status.text = "Clipboard is empty — copy a message first."
                    return@setOnClickListener
                }
                latestClipboardText = clip
                val toneId = engine.tones[spinner.selectedItemPosition].first
                val persona = engine.personas.getOrNull(personaSpinner.selectedItemPosition)?.first
                    ?: engine.getPersonaId()
                engine.draftReply(
                    sourceText = clip,
                    toneId = toneId,
                    personaId = persona,
                    mood = moodInput.text.toString().trim(),
                    goal = goalInput.text.toString().trim(),
                    onLoading = { status.text = "Drafting from copied text (${clip.length} chars)..." },
                    onResult = { reply, msg ->
                        if (reply != null) draftBox.setText(reply)
                        status.text = msg
                    }
                )
            }
        }

        actionRow.addView(copyBtn)
        actionRow.addView(translateBtn)
        actionRow.addView(draftBtn)

        panel.addView(headerRow)
        panel.addView(personaRow)
        panel.addView(selectorRow)
        panel.addView(intentRow)
        panel.addView(draftBox)
        panel.addView(status)
        panel.addView(listenDraftBtn)
        panel.addView(actionRow)
        panelContainer = panel

        // Floating Pill (compact, translucent, draggable)
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = 0.92f
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111113"))
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1), Color.parseColor("#27272A"))
            }
        }

        val btnListen = Button(this).apply {
            text = "🔊"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setTextColor(Color.parseColor("#FAF9F6"))
            setBackgroundColor(Color.parseColor("#27272A"))
            setOnClickListener {
                setWindowFocusable(params, true)
                pill.postDelayed({
                    val clip = engine.readClipboard().ifEmpty { replyInput?.text?.toString().orEmpty() }
                    setWindowFocusable(params, panel.visibility == View.VISIBLE)
                    if (clip.isBlank()) {
                        Toast.makeText(this@FloatingBubbleService, "Copy text first, then tap 🔊", Toast.LENGTH_SHORT).show()
                    } else {
                        latestClipboardText = clip
                        engine.toggleSpeak(clip) { msg -> statusLabel?.text = msg }
                    }
                }, 60)
            }
        }
        listenButton = btnListen

        val btnReply = Button(this).apply {
            text = "✨ Reply"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#E15A32"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
            setOnClickListener {
                val willOpen = panel.visibility != View.VISIBLE
                panel.visibility = if (willOpen) View.VISIBLE else View.GONE
                setWindowFocusable(params, willOpen)
                if (willOpen) {
                    pill.postDelayed({
                        val clip = engine.readClipboard()
                        if (clip.isNotBlank()) {
                            latestClipboardText = clip
                            status.text = "Loaded ${clip.length} copied chars · Ready"
                        }
                    }, 60)
                }
            }
        }

        val btnDismiss = Button(this).apply {
            text = "✕"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setTextColor(Color.parseColor("#A1A1AA"))
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(2) }
            setOnClickListener {
                stopSelf()
            }
        }

        pill.addView(btnListen)
        pill.addView(btnReply)
        pill.addView(btnDismiss)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var dragged = false

        pill.setOnTouchListener { _, event ->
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
                    params.x = (initialX - dx).coerceIn(0, maxBubbleX)
                    params.y = (initialY + dy).coerceIn(0, maxBubbleY)
                    windowManager.updateViewLayout(container, params)
                    dragged
                }
                MotionEvent.ACTION_UP -> dragged
                else -> false
            }
        }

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

    override fun onDestroy() {
        isRunning = false
        engine.shutdown()
        rootOverlay?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }
}
