package com.amazfitnav.companion

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.security.SecureRandom

class MainActivity : AppCompatActivity() {
    private lateinit var relayUrl: EditText
    private lateinit var pairingCode: EditText
    private lateinit var destination: EditText
    private lateinit var mode: RadioGroup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Bip Max Nav"
        setContentView(buildUi())
        requestRuntimePermissions()
    }

    private fun buildUi(): LinearLayout {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(28), dp(24), dp(24))
            setBackgroundColor(Color.rgb(7, 16, 25))
        }
        fun label(text: String) = TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(Color.rgb(174, 193, 210))
            setPadding(0, dp(14), 0, dp(6))
        }
        fun field(hint: String) = EditText(this).apply {
            this.hint = hint
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(112, 135, 154))
            setBackgroundColor(Color.rgb(16, 26, 36))
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        root.addView(TextView(this).apply {
            text = "Bip Max Nav"
            textSize = 30f
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "Motorcycle and cycling watch navigation prototype"
            textSize = 16f
            setTextColor(Color.rgb(86, 227, 159))
        })

        root.addView(label("Destination"))
        destination = field("Search destination (prototype text input)")
        root.addView(destination, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        root.addView(label("Travel mode"))
        mode = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            addView(RadioButton(this@MainActivity).apply {
                id = 101
                text = "Motorcycle"
                setTextColor(Color.WHITE)
                isChecked = true
            })
            addView(RadioButton(this@MainActivity).apply {
                id = 102
                text = "Cycling"
                setTextColor(Color.WHITE)
            })
        }
        root.addView(mode)

        root.addView(label("Relay URL"))
        relayUrl = field("http://192.168.x.x:8787").apply { setText(BuildConfig.DEFAULT_RELAY_URL) }
        root.addView(relayUrl, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        root.addView(label("Pairing code (enter the same code in Zepp settings)"))
        pairingCode = field("Six characters").apply {
            setText(loadOrCreatePairingCode())
        }
        root.addView(pairingCode, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        root.addView(Button(this).apply {
            text = "START SIMULATED NAVIGATION"
            setTextColor(Color.rgb(7, 16, 25))
            setBackgroundColor(Color.rgb(86, 227, 159))
            setOnClickListener { startSimulation() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)).apply {
            topMargin = dp(24)
        })

        root.addView(Button(this).apply {
            text = "STOP"
            setOnClickListener {
                startService(Intent(this@MainActivity, NavigationSyncService::class.java).setAction(NavigationSyncService.ACTION_STOP))
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply {
            topMargin = dp(10)
        })

        root.addView(TextView(this).apply {
            text = "This milestone validates locked-screen syncing and the watch map-transfer pipeline. Google Places and live Navigation SDK guidance activate after API credentials are configured."
            textSize = 14f
            setTextColor(Color.rgb(112, 135, 154))
            setPadding(0, dp(20), 0, 0)
        })
        return root
    }

    private fun startSimulation() {
        val url = relayUrl.text.toString().trim()
        val code = pairingCode.text.toString().trim().uppercase()
        if (!code.matches(Regex("[A-Z0-9]{6}"))) {
            Toast.makeText(this, "Pairing code must contain six letters or numbers", Toast.LENGTH_LONG).show()
            return
        }
        if (url.isBlank()) {
            Toast.makeText(this, "Enter the relay URL", Toast.LENGTH_LONG).show()
            return
        }
        val selectedMode = if (mode.checkedRadioButtonId == 102) "BICYCLE" else "MOTORCYCLE"
        val intent = Intent(this, NavigationSyncService::class.java).apply {
            putExtra(NavigationSyncService.EXTRA_RELAY_URL, url)
            putExtra(NavigationSyncService.EXTRA_PAIRING_CODE, code)
            putExtra(NavigationSyncService.EXTRA_MODE, selectedMode)
            putExtra(NavigationSyncService.EXTRA_DESTINATION, destination.text.toString().ifBlank { "Tambaram" })
        }
        ContextCompat.startForegroundService(this, intent)
        Toast.makeText(this, "Navigation sync started", Toast.LENGTH_SHORT).show()
    }

    private fun requestRuntimePermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (android.os.Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        val missing = permissions.filter { ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), 10)
    }

    private fun loadOrCreatePairingCode(): String {
        val preferences = getSharedPreferences("pairing", MODE_PRIVATE)
        preferences.getString("code", null)?.let { return it }
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        val code = (1..6).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        preferences.edit().putString("code", code).apply()
        return code
    }
}
