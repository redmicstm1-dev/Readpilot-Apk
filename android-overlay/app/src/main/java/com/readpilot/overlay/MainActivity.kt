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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var bubbleBtn: Button
    private lateinit var statusHint: TextView
    private lateinit var planStatusText: TextView
    private lateinit var byokHintText: TextView
    private lateinit var keyInput: EditText
    private lateinit var saveBtn: Button
    private lateinit var storefrontBtn: Button
    private lateinit var planActionBtn: Button
    private lateinit var releaseStatusText: TextView
    private lateinit var checkReleaseBtn: Button

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val storefrontUrl = "https://readpilot-pi.vercel.app"
    private var latestApkDownloadUrl =
        "https://github.com/redmicstm1-dev/Readpilot-Apk/releases/latest/download/readpilot-android.apk"

    private val paceOptions = listOf(
        0.84f to "Calm (0.84x)",
        0.90f to "Normal (0.90x)",
        1.00f to "Brisk (1.00x)"
    )

    private val personaOptions = listOf(
        "builder" to "Builder / Operator",
        "founder" to "Founder / Lead",
        "friend" to "Close Peer / Friend",
        "support" to "Client / Partner"
    )

    private val languageOptions = listOf(
        "pcm" to "Nigerian Pidgin",
        "en" to "English",
        "ig" to "Igbo",
        "ha" to "Hausa",
        "yo" to "Yoruba",
        "es" to "Spanish",
        "fr" to "French",
        "pt" to "Portuguese",
        "ar" to "Arabic",
        "de" to "German",
        "zh" to "Chinese (Simplified)",
        "zh-TW" to "Chinese (Traditional)",
        "ja" to "Japanese",
        "ko" to "Korean",
        "hi" to "Hindi",
        "sw" to "Swahili",
        "ru" to "Russian",
        "it" to "Italian",
        "nl" to "Dutch",
        "tr" to "Turkish",
        "vi" to "Vietnamese",
        "th" to "Thai",
        "id" to "Indonesian",
        "ms" to "Malay",
        "bn" to "Bengali",
        "ta" to "Tamil",
        "te" to "Telugu",
        "mr" to "Marathi",
        "ur" to "Urdu",
        "fa" to "Persian",
        "pl" to "Polish",
        "uk" to "Ukrainian",
        "ro" to "Romanian",
        "el" to "Greek",
        "he" to "Hebrew",
        "am" to "Amharic"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences("readpilot_prefs", Context.MODE_PRIVATE)
        handleIncomingDeepLink(intent)

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#FAF9F6"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(28))
        }

        // Brand Header Row: Logo + Title
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }

        val logoBadge = ImageView(this).apply {
            setImageResource(R.drawable.readpilot_logo)
            contentDescription = "ReadPilot Logo"
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#000000"))
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginEnd = dp(12)
            }
        }

        val title = TextView(this).apply {
            text = "ReadPilot"
            textSize = 26f
            setTextColor(Color.parseColor("#111113"))
        }

        headerRow.addView(logoBadge)
        headerRow.addView(title)

        val subtitle = TextView(this).apply {
            text = "Zero background tracking. ReadPilot only processes text you explicitly highlight or copy.\n\n" +
                "• Highlight Menu (Works Everywhere): Highlight text in any app and tap 'ReadPilot' next to Copy.\n" +
                "• Floating Bubble (Optional): Enable the edge bubble below for one-tap listening, 36-language translation & replies."
            textSize = 14f
            setTextColor(Color.parseColor("#52525B"))
            setPadding(0, 0, 0, dp(20))
        }

        // Paid Plan + Web SaaS Storefront + BYOK Card
        val byokCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#E4E4E7"))
            }
        }

        planStatusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#111113"))
        }

        byokHintText = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#52525B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }

        val planButtonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        storefrontBtn = Button(this).apply {
            text = "Web Storefront"
            setBackgroundColor(Color.parseColor("#E15A32"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { openWebStorefront() }
        }

        planActionBtn = Button(this).apply {
            text = "Activate Paid"
            setBackgroundColor(Color.parseColor("#27272A"))
            setTextColor(Color.parseColor("#FAF9F6"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener { handlePlanActivationOrSwitch() }
        }

        planButtonsRow.addView(storefrontBtn)
        planButtonsRow.addView(planActionBtn)

        val keyLabel = TextView(this).apply {
            text = "BYOK API Key (Paid Plan)"
            textSize = 13f
            setTextColor(Color.parseColor("#111113"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12); bottomMargin = dp(6) }
        }

        keyInput = EditText(this).apply {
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

        saveBtn = Button(this).apply {
            text = "Save BYOK Key"
            setBackgroundColor(Color.parseColor("#111113"))
            setTextColor(Color.parseColor("#FAF9F6"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            setOnClickListener { handleSaveKey() }
        }

        byokCard.addView(planStatusText)
        byokCard.addView(byokHintText)
        byokCard.addView(planButtonsRow)
        byokCard.addView(keyLabel)
        byokCard.addView(keyInput)
        byokCard.addView(saveBtn)

        // Voice Pace, Draft Guide & Translation Default Card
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
            text = "Voice Pace, Draft Guide & Translation"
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
                    refreshUiState()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        val personaLabel = TextView(this).apply {
            text = "Default Draft Guide (Personification)"
            textSize = 12f
            setTextColor(Color.parseColor("#52525B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val savedPersona = prefs.getString("persona_id", "builder") ?: "builder"
        val personaSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                personaOptions.map { it.second }
            )
            val matchedPersonaIndex = personaOptions.indexOfFirst { it.first == savedPersona }
            if (matchedPersonaIndex >= 0) {
                setSelection(matchedPersonaIndex, false)
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    val personaId = personaOptions.getOrNull(position)?.first ?: return
                    prefs.edit().putString("persona_id", personaId).apply()
                    refreshUiState()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        val langLabel = TextView(this).apply {
            text = "Default Translate Language (36 Supported)"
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
                    refreshUiState()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }

        voicePrefsCard.addView(voicePrefsTitle)
        voicePrefsCard.addView(paceLabel)
        voicePrefsCard.addView(paceSpinner)
        voicePrefsCard.addView(personaLabel)
        voicePrefsCard.addView(personaSpinner)
        voicePrefsCard.addView(langLabel)
        voicePrefsCard.addView(languageSpinner)

        // Release Watcher Card
        val releaseCard = LinearLayout(this).apply {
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

        releaseStatusText = TextView(this).apply {
            text = "APK Releases: Tap to check latest GitHub build"
            textSize = 12f
            setTextColor(Color.parseColor("#52525B"))
        }

        checkReleaseBtn = Button(this).apply {
            text = "Check Latest APK Build"
            setBackgroundColor(Color.parseColor("#27272A"))
            setTextColor(Color.parseColor("#FAF9F6"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            setOnClickListener { checkLatestApkRelease() }
        }

        releaseCard.addView(releaseStatusText)
        releaseCard.addView(checkReleaseBtn)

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

        root.addView(headerRow)
        root.addView(subtitle)
        root.addView(byokCard)
        root.addView(voicePrefsCard)
        root.addView(releaseCard)
        root.addView(bubbleBtn)
        root.addView(statusHint)
        scrollView.addView(root)
        setContentView(scrollView)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingDeepLink(intent)
        refreshUiState()
    }

    override fun onResume() {
        super.onResume()
        refreshUiState()
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun handleIncomingDeepLink(intent: Intent?) {
        val uri = intent?.data ?: return
        val host = uri.host.orEmpty()
        val path = uri.path.orEmpty()
        val status = uri.getQueryParameter("status").orEmpty()
        if (host == "paid" || host == "plan-unlocked" || path.contains("paid") || status == "paid") {
            prefs.edit().putBoolean("is_paid_plan", true).apply()
            Toast.makeText(this, "Paid Plan active — BYOK unlocked", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openWebStorefront() {
        val isPaid = prefs.getBoolean("is_paid_plan", false)
        val targetUrl = if (isPaid) {
            "$storefrontUrl/?source=android&plan=paid"
        } else {
            "$storefrontUrl/?source=android"
        }
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
    }

    private fun checkLatestApkRelease() {
        releaseStatusText.text = "Checking latest GitHub release..."
        ioExecutor.execute {
            try {
                val url = URL("$storefrontUrl/api/app-release")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 12_000
                }
                val code = conn.responseCode
                val raw = if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    ""
                }
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                val version = json.optString("version", "latest")
                val title = json.optString("title", "ReadPilot Android Build")
                val downloadUrl = json.optString("downloadUrl", latestApkDownloadUrl)
                    .ifBlank { latestApkDownloadUrl }
                latestApkDownloadUrl = downloadUrl

                runOnUiThread {
                    releaseStatusText.text = "Latest build: $version ($title) — ready to download."
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                }
            } catch (_: Exception) {
                runOnUiThread {
                    releaseStatusText.text = "Could not check release metadata — opening latest APK link."
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestApkDownloadUrl)))
                }
            }
        }
    }

    private fun handlePlanActivationOrSwitch() {
        val currentlyPaid = prefs.getBoolean("is_paid_plan", false)
        if (currentlyPaid) {
            prefs.edit().putBoolean("is_paid_plan", false).apply()
            Toast.makeText(this, "Switched to Free Plan (BYOK paused)", Toast.LENGTH_SHORT).show()
            refreshUiState()
            return
        }

        val candidateKey = keyInput.text.toString().trim()
        val looksLikePaidKey = candidateKey.startsWith("RP-PRO-", ignoreCase = true) ||
            candidateKey.startsWith("AIza") ||
            candidateKey.startsWith("gsk_")

        if (looksLikePaidKey) {
            prefs.edit()
                .putBoolean("is_paid_plan", true)
                .putString("user_api_key", candidateKey)
                .apply()
            Toast.makeText(this, "Paid Plan active — BYOK linked", Toast.LENGTH_SHORT).show()
            refreshUiState()
        } else {
            Toast.makeText(
                this,
                "Upgrade via the ReadPilot Web Storefront to link BYOK keys.",
                Toast.LENGTH_LONG
            ).show()
            openWebStorefront()
        }
    }

    private fun handleSaveKey() {
        val isPaid = prefs.getBoolean("is_paid_plan", false)
        if (!isPaid) {
            Toast.makeText(
                this,
                "BYOK is a Paid Plan feature. Open the Web Storefront to upgrade.",
                Toast.LENGTH_LONG
            ).show()
            openWebStorefront()
            return
        }

        val cleanKey = keyInput.text.toString().trim()
        prefs.edit().putString("user_api_key", cleanKey).apply()
        Toast.makeText(
            this,
            if (cleanKey.isEmpty()) "Cleared BYOK key" else "Saved BYOK key locally",
            Toast.LENGTH_SHORT
        ).show()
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
        val isPaid = prefs.getBoolean("is_paid_plan", false)
        val savedKey = prefs.getString("user_api_key", "").orEmpty().trim()
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        planStatusText.text = if (isPaid) {
            "Plan: Paid Plan · BYOK Enabled"
        } else {
            "Plan: Free Plan · BYOK Locked (Paid Feature)"
        }

        byokHintText.text = if (isPaid) {
            if (savedKey.isNotEmpty()) {
                "BYOK key active for ReadPilot Web SaaS ($storefrontUrl)."
            } else {
                "Paid Plan active. Enter your BYOK key below to use custom credentials."
            }
        } else {
            "Upgrade on the ReadPilot Web Storefront ($storefrontUrl) to link your own API key."
        }

        keyInput.isEnabled = isPaid
        saveBtn.isEnabled = isPaid
        planActionBtn.text = if (isPaid) "Use Free" else "Activate Paid"
        keyInput.background = GradientDrawable().apply {
            setColor(if (isPaid) Color.WHITE else Color.parseColor("#F4F4F5"))
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), Color.parseColor("#D4D4D8"))
        }

        val hasOverlayPerm = Settings.canDrawOverlays(this)
        bubbleBtn.text = when {
            !hasOverlayPerm -> "Grant Overlay Permission for Floating Bubble"
            FloatingBubbleService.isRunning -> "Turn Off Floating Bubble"
            else -> "Turn On Floating Bubble"
        }

        val currentRate = prefs.getFloat("speech_rate", 0.90f)
        val currentPersonaId = prefs.getString("persona_id", "builder") ?: "builder"
        val currentPersonaLabel = personaOptions.firstOrNull { it.first == currentPersonaId }?.second
            ?: "Builder / Operator"
        val currentLangId = prefs.getString("target_language", "pcm") ?: "pcm"
        val currentLangLabel = languageOptions.firstOrNull { it.first == currentLangId }?.second
            ?: "Nigerian Pidgin"

        statusHint.text = "Highlight Menu ('ReadPilot' next to Copy): Active everywhere\n" +
            (if (FloatingBubbleService.isRunning) {
                "Floating Edge Bubble: Active\n"
            } else {
                "Floating Edge Bubble: Off (Optional)\n"
            }) +
            "Guide: $currentPersonaLabel · Pace: ${String.format(Locale.US, "%.2fx", currentRate)}\n" +
            "Translate: $currentLangLabel · ${if (isPaid) "Paid" else "Free"}"
    }
}
