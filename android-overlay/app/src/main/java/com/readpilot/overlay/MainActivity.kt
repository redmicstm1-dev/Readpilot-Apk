package com.readpilot.overlay

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var bubbleBtn: Button
    private lateinit var statusHint: TextView

    private val paceOptions = listOf(
        0.84f to "Calm (0.84x)",
        0.90f to "Normal (0.90x)",
        1.00f to "Brisk (1.00x)"
    )

    private val languageOptions = listOf(
        "pcm" to "Nigerian Pidgin",
        "en" to "English"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences("readpilot_prefs", Context.MODE_PRIVATE)
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#FAF9F6"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(28))
        }

        val title = TextView(this).apply {
            text = "ReadPilot"
            textSize = 26f
            setTextColor(Color.parseColor("#111113"))
            setPadding(0, 0, 0, dp(6))
        }

        val subtitle = TextView(this).apply {
            text = "Zero background tracking. ReadPilot only processes text you explicitly highlight or copy.\n\n" +
                "• Highlight Menu (Works Everywhere): Highlight text in any app and tap 'ReadPilot' next to Copy.\n" +
                "• Floating Bubble (Optional): Enable the edge bubble below for one-tap clipboard reading & replies."
            textSize = 14f
            setTextColor(Color.parseColor("#52525B"))
            setPadding(0, 0, 0, dp(20))
        }

        val keyLabel = TextView(this).apply {
            text = "Optional Pro / BYOK API Key"
            textSize = 13f
            setTextColor(Color.parseColor("#111113"))
            setPadding(0, 0, 0, dp(6))
        }

        val keyInput = EditText(this).apply {
            hint = "RP-PRO-..., AIza..., or gsk_..."
            setText(prefs.getString("user_api_key", ""))
            setTextColor(Color.parseColor("#111113"))
            setHintTextColor(Color.parseColor("#71717A"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#D4D4D8"))
            }
        }

        val saveBtn = Button(this).apply {
            text = "Save Key"
            setBackgroundColor(Color.parseColor("#111113"))
            setTextColor(Color.parseColor("#FAF9F6"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            setOnClickListener {
                prefs.edit().putString("user_api_key", keyInput.text.toString().trim()).apply()
                Toast.makeText(this@MainActivity, "Saved key locally", Toast.LENGTH_SHORT).show()
            }
        }

        val voicePrefsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#E4E4E7"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }

        val voicePrefsTitle = TextView(this).apply {
            text = "Voice Pace & Translation Default"
            textSize = 14f
            setTextColor(Color.parseColor("#111113"))
        }

        val paceLabel = TextView(this).apply {
            text = "Speaking Speed"
            textSize = 12f
            setTextColor(Color.parseColor("#52525B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val savedRate = prefs.getFloat("speech_rate", 0.90f)
        val paceSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                paceOptions.map { it.second }
            )
            val matchedRateIndex = paceOptions.indexOfFirst {
                kotlin.math.abs(it.first - savedRate) < 0.02f
            }
            if (matchedRateIndex >= 0) {
                setSelection(matchedRateIndex, false)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    val rate = paceOptions.getOrNull(position)?.first ?: return
                    prefs.edit().putFloat("speech_rate", rate.coerceIn(0.65f, 1.30f)).apply()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        val langLabel = TextView(this).apply {
            text = "Default Translate Language"
            textSize = 12f
            setTextColor(Color.parseColor("#52525B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val savedLang = prefs.getString("target_language", "pcm") ?: "pcm"
        val languageSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                languageOptions.map { it.second }
            )
            val matchedLangIndex = languageOptions.indexOfFirst { it.first == savedLang }
            if (matchedLangIndex >= 0) {
                setSelection(matchedLangIndex, false)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    val langId = languageOptions.getOrNull(position)?.first ?: return
                    prefs.edit().putString("target_language", langId).apply()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        voicePrefsCard.addView(voicePrefsTitle)
        voicePrefsCard.addView(paceLabel)
        voicePrefsCard.addView(paceSpinner)
        voicePrefsCard.addView(langLabel)
        voicePrefsCard.addView(languageSpinner)

        bubbleBtn = Button(this).apply {
            setBackgroundColor(Color.parseColor("#E15A32"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
            setOnClickListener { handleBubbleToggle() }
        }

        statusHint = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#52525B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }

        refreshUiState()

        root.addView(title)
        root.addView(subtitle)
        root.addView(keyLabel)
        root.addView(keyInput)
        root.addView(saveBtn)
        root.addView(voicePrefsCard)
        root.addView(bubbleBtn)
        root.addView(statusHint)
        scrollView.addView(root)
        setContentView(scrollView)
    }

    override fun onResume() {
        super.onResume()
        refreshUiState()
    }

    private fun handleBubbleToggle() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Allow 'Display over other apps' for ReadPilot, then tap again.",
                Toast.LENGTH_LONG
            ).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }

        val serviceIntent = Intent(this, FloatingBubbleService::class.java)
        if (FloatingBubbleService.isRunning) {
            stopService(serviceIntent)
            bubbleBtn.postDelayed({ refreshUiState() }, 150)
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            bubbleBtn.postDelayed({ refreshUiState() }, 150)
        }
    }

    private fun refreshUiState() {
        val hasOverlayPerm = Settings.canDrawOverlays(this)
        bubbleBtn.text = when {
            !hasOverlayPerm -> "Grant Overlay Permission for Floating Bubble"
            FloatingBubbleService.isRunning -> "Turn Off Floating Bubble"
            else -> "Turn On Floating Bubble"
        }

        val currentRate = prefs.getFloat("speech_rate", 0.90f)
        val currentLangId = prefs.getString("target_language", "pcm") ?: "pcm"
        val currentLangLabel = languageOptions.firstOrNull { it.first == currentLangId }?.second ?: "Nigerian Pidgin"

        statusHint.text = "Highlight Menu ('ReadPilot' next to Copy): Active everywhere\n" +
            (if (FloatingBubbleService.isRunning) {
                "Floating Edge Bubble: Active\n"
            } else {
                "Floating Edge Bubble: Off (Optional)\n"
            }) +
            "Voice Pace: ${String.format(java.util.Locale.US, "%.2fx", currentRate)} · Translate: $currentLangLabel"
    }
}