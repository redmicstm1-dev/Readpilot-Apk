package com.readpilot.overlay

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class ProcessTextOverlayActivity : AppCompatActivity() {

    private lateinit var engine: ReadPilotEngine
    private lateinit var listenBtn: Button
    private lateinit var statusText: TextView
    private lateinit var replyBox: EditText
    private var incomingText: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        incomingText = extractIncomingText(intent)
        if (incomingText.isBlank()) {
            Toast.makeText(this, "No text selected", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        engine = ReadPilotEngine(this) { isSpeaking ->
            listenBtn.text = if (isSpeaking) "⏹ Stop" else "🔊 Listen"
        }

        buildBottomSheetUi()
    }

    private fun extractIncomingText(intent: Intent?): String {
        if (intent == null) return ""
        return when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> {
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
            }
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            }
            else -> ""
        }
    }

    private fun buildBottomSheetUi() {
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        // Tap outside the card to dismiss cleanly
        val backdrop = FrameLayout(this).apply {
            setOnClickListener { finish() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            setPadding(dp(18), dp(18), dp(18), dp(22))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FAF9F6"))
                cornerRadii = floatArrayOf(
                    dp(22).toFloat(), dp(22).toFloat(),
                    dp(22).toFloat(), dp(22).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setStroke(dp(1), Color.parseColor("#E4E4E7"))
            }
        }

        // Top Bar: Title + Close
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(this).apply {
            text = "ReadPilot Copilot"
            textSize = 16f
            setTextColor(Color.parseColor("#111113"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = Button(this).apply {
            text = "✕"
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { finish() }
        }
        topRow.addView(title)
        topRow.addView(closeBtn)

        // Highlighted Text Preview Pill
        val previewBox = TextView(this).apply {
            text = "“$incomingText”"
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            textSize = 13f
            setTextColor(Color.parseColor("#3F3F46"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F4F4F5"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        // Listen & Tone Row
        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }

        listenBtn = Button(this).apply {
            text = "🔊 Listen"
            setBackgroundColor(Color.parseColor("#111113"))
            setTextColor(Color.parseColor("#FAF9F6"))
            setOnClickListener {
                val textToRead = replyBox.text.toString().trim().ifEmpty { incomingText }
                engine.toggleSpeak(textToRead) { msg -> statusText.text = msg }
            }
        }

        val toneSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@ProcessTextOverlayActivity,
                android.R.layout.simple_spinner_dropdown_item,
                engine.tones.map { it.second }
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
            }
        }

        controlRow.addView(listenBtn)
        controlRow.addView(toneSpinner)

        // Reply Box
        replyBox = EditText(this).apply {
            hint = "Tap 'Draft Reply' to generate a human response..."
            textSize = 14f
            minLines = 3
            maxLines = 6
            setTextColor(Color.parseColor("#111113"))
            setHintTextColor(Color.parseColor("#71717A"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#D4D4D8"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }

        // Status Line
        statusText = TextView(this).apply {
            text = "Captured ${incomingText.length} chars · Ready"
            textSize = 12f
            setTextColor(Color.parseColor("#52525B"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        // Bottom Action Buttons
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }

        val copyCloseBtn = Button(this).apply {
            text = "Copy & Close"
            setOnClickListener {
                val draft = replyBox.text.toString().trim()
                if (draft.isNotEmpty()) {
                    engine.copyToClipboard(draft)
                    Toast.makeText(this@ProcessTextOverlayActivity, "Copied reply", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    statusText.text = "Draft a reply first before copying."
                }
            }
        }

        val draftBtn = Button(this).apply {
            text = "✨ Draft Reply"
            setBackgroundColor(Color.parseColor("#E15A32"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }
            setOnClickListener {
                val toneId = engine.tones[toneSpinner.selectedItemPosition].first
                engine.draftReply(
                    sourceText = incomingText,
                    toneId = toneId,
                    onLoading = { statusText.text = "Drafting human reply..." },
                    onResult = { reply, msg ->
                        if (reply != null) replyBox.setText(reply)
                        statusText.text = msg
                    }
                )
            }
        }

        actionRow.addView(copyCloseBtn)
        actionRow.addView(draftBtn)

        card.addView(topRow)
        card.addView(previewBox)
        card.addView(controlRow)
        card.addView(replyBox)
        card.addView(statusText)
        card.addView(actionRow)

        val cardParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )
        backdrop.addView(card, cardParams)
        setContentView(backdrop)
    }

    override fun onDestroy() {
        engine.shutdown()
        super.onDestroy()
    }
}