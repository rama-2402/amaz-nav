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
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.widget.PlaceAutocomplete
import com.google.android.libraries.places.widget.PlaceAutocompleteActivity
import java.security.SecureRandom

class MainActivity : AppCompatActivity() {
    private lateinit var relayUrl: EditText
    private lateinit var pairingCode: EditText
    private lateinit var accessToken: EditText
    private lateinit var placesKey: EditText
    private lateinit var destinationLabel: TextView
    private lateinit var mode: RadioGroup
    private var destinationPlaceId = ""
    private var destinationName = ""

    private val autocompleteLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (data != null && result.resultCode == PlaceAutocompleteActivity.RESULT_OK) {
            val prediction = PlaceAutocomplete.getPredictionFromIntent(data)
            if (prediction != null) {
                destinationPlaceId = prediction.placeId
                destinationName = prediction.getFullText(null).toString()
                destinationLabel.text = destinationName
            }
        } else if (data != null && result.resultCode != RESULT_CANCELED) {
            val status = PlaceAutocomplete.getResultStatusFromIntent(data)
            Toast.makeText(this, status?.statusMessage ?: "Place search failed", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Bip Max Nav"
        initializePlaces()
        setContentView(buildUi())
        requestRuntimePermissions()
    }

    private fun initializePlaces() {
        val key = getSharedPreferences("settings", MODE_PRIVATE)
            .getString("places_key", BuildConfig.PLACES_API_KEY).orEmpty().trim()
        if (key.isNotEmpty() && key != "DEFAULT_API_KEY" && !Places.isInitialized()) {
            Places.initializeWithNewPlacesApiEnabled(applicationContext, key)
        }
    }

    private fun buildUi(): ScrollView {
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
            text = "Live Google routes on your watch"
            textSize = 16f
            setTextColor(Color.rgb(86, 227, 159))
        })

        root.addView(label("Google Places key"))
        val savedPlacesKey = getSharedPreferences("settings", MODE_PRIVATE)
            .getString("places_key", BuildConfig.PLACES_API_KEY).orEmpty()
        placesKey = field("Paste your Android Places API key").apply {
            setText(if (savedPlacesKey == "DEFAULT_API_KEY") "" else savedPlacesKey)
        }
        root.addView(placesKey, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        root.addView(label("Destination"))
        destinationLabel = TextView(this).apply {
            text = "No destination selected"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(Color.rgb(16, 26, 36))
        }
        root.addView(destinationLabel, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))
        root.addView(Button(this).apply {
            text = "SEARCH WITH GOOGLE PLACES"
            setOnClickListener { openPlaceSearch() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, dp(50))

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
        val savedRelayUrl = getSharedPreferences("settings", MODE_PRIVATE)
            .getString("relay_url", BuildConfig.DEFAULT_RELAY_URL)
        relayUrl = field("https://your-relay.example.com").apply { setText(savedRelayUrl) }
        root.addView(relayUrl, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        root.addView(label("Relay access token"))
        val savedAccessToken = getSharedPreferences("settings", MODE_PRIVATE).getString("access_token", "")
        accessToken = field("Long private token from relay setup").apply { setText(savedAccessToken) }
        root.addView(accessToken, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        root.addView(label("Pairing code (same code in Zepp settings)"))
        pairingCode = field("Six characters").apply { setText(loadOrCreatePairingCode()) }
        root.addView(pairingCode, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        root.addView(Button(this).apply {
            text = "START NAVIGATION"
            setTextColor(Color.rgb(7, 16, 25))
            setBackgroundColor(Color.rgb(86, 227, 159))
            setOnClickListener { startNavigation() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)).apply { topMargin = dp(20) })

        root.addView(Button(this).apply {
            text = "STOP"
            setOnClickListener {
                startService(Intent(this@MainActivity, NavigationSyncService::class.java).setAction(NavigationSyncService.ACTION_STOP))
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(8) })

        root.addView(TextView(this).apply {
            text = "Caution: motorcycle and bicycle routes are beta and may omit restrictions or suitable paths. Obey road signs and do not operate the watch while moving."
            textSize = 13f
            setTextColor(Color.rgb(255, 179, 92))
            setPadding(0, dp(16), 0, 0)
        })
        return ScrollView(this).apply { addView(root) }
    }

    private fun openPlaceSearch() {
        val key = placesKey.text.toString().trim()
        if (key.isBlank()) {
            Toast.makeText(this, "Enter your Google Places key first", Toast.LENGTH_LONG).show()
            return
        }
        getSharedPreferences("settings", MODE_PRIVATE).edit().putString("places_key", key).apply()
        initializePlaces()
        autocompleteLauncher.launch(
            PlaceAutocomplete.IntentBuilder()
                .setCountries(listOf("IN"))
                .setRegionCode("IN")
                .build(this),
        )
    }

    private fun startNavigation() {
        val url = relayUrl.text.toString().trim()
        val code = pairingCode.text.toString().trim().uppercase()
        val token = accessToken.text.toString().trim()
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestRuntimePermissions()
            Toast.makeText(this, "Precise location is required", Toast.LENGTH_LONG).show()
            return
        }
        if (!code.matches(Regex("[A-Z0-9]{6}"))) {
            Toast.makeText(this, "Pairing code must contain six letters or numbers", Toast.LENGTH_LONG).show()
            return
        }
        if (!url.startsWith("https://") && !url.startsWith("http://192.168.") && !url.startsWith("http://10.")) {
            Toast.makeText(this, "Use an HTTPS relay URL (local LAN HTTP is allowed for testing)", Toast.LENGTH_LONG).show()
            return
        }
        if (destinationPlaceId.isBlank()) {
            Toast.makeText(this, "Choose a destination first", Toast.LENGTH_LONG).show()
            return
        }
        if (token.length < 24) {
            Toast.makeText(this, "Relay access token must be at least 24 characters", Toast.LENGTH_LONG).show()
            return
        }
        val selectedMode = if (mode.checkedRadioButtonId == 102) "BICYCLE" else "MOTORCYCLE"
        getSharedPreferences("settings", MODE_PRIVATE).edit()
            .putString("relay_url", url)
            .putString("access_token", token)
            .apply()
        val intent = Intent(this, NavigationSyncService::class.java).apply {
            putExtra(NavigationSyncService.EXTRA_RELAY_URL, url)
            putExtra(NavigationSyncService.EXTRA_PAIRING_CODE, code)
            putExtra(NavigationSyncService.EXTRA_ACCESS_TOKEN, token)
            putExtra(NavigationSyncService.EXTRA_MODE, selectedMode)
            putExtra(NavigationSyncService.EXTRA_DESTINATION_PLACE_ID, destinationPlaceId)
            putExtra(NavigationSyncService.EXTRA_DESTINATION_NAME, destinationName)
        }
        ContextCompat.startForegroundService(this, intent)
        Toast.makeText(this, "Navigation started — you may lock the phone", Toast.LENGTH_SHORT).show()
    }

    private fun requestRuntimePermissions() {
        val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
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
