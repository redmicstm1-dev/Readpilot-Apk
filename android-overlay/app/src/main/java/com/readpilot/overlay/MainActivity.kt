package com.readpilot.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var statusHint: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("readpilot_prefs", Context.MODE_PRIVATE)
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
            text = "ReadPilot Floating Bubble"
            textSize = 24f
            setTextColor(Color.parseColor("#111113"))
            setPadding(0, 0, 0, dp(8))
        }

        val subtitle = TextView(this).apply {
            text = "1. Save an optional ReadPilot Pro or Gemini/Groq BYOK key.\n" +
                "2. Tap 'Enable Floating Bubble' to turn on ReadPilot in Accessibility Settings.\n" +
                "3. Drag the floating bubble anywhere, highlight text in any app, then tap Listen or Reply."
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

        val enableBtn = Button(this).apply {
            text = "Enable Floating Bubble (Accessibility)"
            setBackgroundColor(Color.parseColor("#E15A32"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        statusHint = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#52525B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }
        updateStatusText()

        root.addView(title)
        root.addView(subtitle)
        root.addView(keyLabel)
        root.addView(keyInput)
        root.addView(saveBtn)
        root.addView(enableBtn)
        root.addView(statusHint)
        scrollView.addView(root)
        setContentView(scrollView)
    }

    override fun onResume() {
        super.onResume()
        updateStatusText()
    }

    private fun updateStatusText() {
        statusHint.text = if (isAccessibilityServiceEnabled()) {
            "Status: Accessibility service is enabled."
        } else {
            "Status: Turn on ReadPilot Floating Bubble under Accessibility > Installed apps."
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expectedComponent = "$packageName/${ReadPilotAccessibilityService::class.java.name}"
        return enabledServices.split(':').any { it.equals(expectedComponent, ignoreCase = true) }
    }
}