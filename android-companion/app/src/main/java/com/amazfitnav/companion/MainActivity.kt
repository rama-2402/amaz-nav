package com.amazfitnav.companion

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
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
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.widget.PlaceAutocomplete
import com.google.android.libraries.places.widget.PlaceAutocompleteActivity
import java.security.SecureRandom
import java.util.Locale
import kotlin.math.ceil

class MainActivity : AppCompatActivity() {
    private lateinit var relayUrl: EditText
    private lateinit var pairingCode: EditText
    private lateinit var accessToken: EditText
    private lateinit var placesKey: EditText
    private lateinit var destinationLabel: TextView
    private lateinit var mode: RadioGroup
    private lateinit var mapView: MapView
    private lateinit var instructionText: TextView
    private lateinit var journeyText: TextView
    private lateinit var mapStatus: TextView
    private var googleMap: GoogleMap? = null
    private var locationMarker: Marker? = null
    private var destinationMarker: Marker? = null
    private var routeLine: Polyline? = null
    private var lastPolyline = ""
    private var lastDestinationPlaceId = ""
    private var followLocation = true
    private var markerAnimation: ValueAnimator? = null
    private val navigationListener: (NavigationState?, String) -> Unit = { state, status ->
        showNavigation(state, status)
    }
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
        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync { readyMap ->
            googleMap = readyMap
            readyMap.uiSettings.isCompassEnabled = true
            readyMap.uiSettings.isZoomControlsEnabled = true
            readyMap.setOnCameraMoveStartedListener { reason ->
                if (reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) followLocation = false
            }
            NavigationUpdates.latest?.let { showNavigation(it, NavigationUpdates.status) }
            if (NavigationUpdates.latest == null) showLastKnownLocation()
        }
        requestRuntimePermissions()
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
        NavigationUpdates.observe(navigationListener)
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        if (NavigationUpdates.latest == null) showLastKnownLocation()
    }

    override fun onPause() {
        markerAnimation?.cancel()
        mapView.onPause()
        super.onPause()
    }

    override fun onStop() {
        NavigationUpdates.remove(navigationListener)
        mapView.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        mapView.onDestroy()
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView.onLowMemory()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        mapView.onSaveInstanceState(outState)
        super.onSaveInstanceState(outState)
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
            text = "Live Google route on phone and watch"
            textSize = 16f
            setTextColor(Color.rgb(86, 227, 159))
        })

        destinationLabel = TextView(this).apply {
            text = "No destination selected"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(Color.rgb(16, 26, 36))
        }
        root.addView(destinationLabel, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(54),
        ).apply { topMargin = dp(12) })
        root.addView(Button(this).apply {
            text = "SEARCH DESTINATION"
            setOnClickListener { openPlaceSearch() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, dp(50))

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

        val rideActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rideActions.addView(Button(this).apply {
            text = "START NAVIGATION"
            setTextColor(Color.rgb(7, 16, 25))
            setBackgroundColor(Color.rgb(86, 227, 159))
            setOnClickListener { startNavigation() }
        }, LinearLayout.LayoutParams(0, dp(54), 2f))
        rideActions.addView(Button(this).apply {
            text = "STOP"
            setOnClickListener {
                startService(Intent(this@MainActivity, NavigationSyncService::class.java).setAction(NavigationSyncService.ACTION_STOP))
            }
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        root.addView(rideActions)

        val mapContainer = FrameLayout(this)
        mapView = MapView(this).apply {
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> view.parent.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.parent.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
        mapContainer.addView(mapView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
        ))
        mapContainer.addView(Button(this).apply {
            text = "RECENTER"
            textSize = 12f
            setOnClickListener {
                followLocation = true
                NavigationUpdates.latest?.let { state ->
                    googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(
                        LatLng(state.latitude, state.longitude), 17f,
                    ))
                } ?: showLastKnownLocation()
            }
        }, FrameLayout.LayoutParams(dp(120), dp(48), Gravity.TOP or Gravity.END))
        root.addView(mapContainer, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(350),
        ).apply { topMargin = dp(18) })

        instructionText = TextView(this).apply {
            text = "Choose a destination to see directions"
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(5))
        }
        root.addView(instructionText)
        journeyText = TextView(this).apply {
            text = "-- km  •  -- min  •  0 km/h"
            textSize = 16f
            setTextColor(Color.rgb(86, 227, 159))
            setPadding(dp(12), 0, dp(12), dp(5))
        }
        root.addView(journeyText)
        mapStatus = TextView(this).apply {
            text = if (BuildConfig.MAPS_API_KEY == "DEFAULT_API_KEY")
                "Google Maps key needed for map tiles" else "Waiting for GPS…"
            textSize = 14f
            setTextColor(Color.rgb(174, 193, 210))
            setPadding(dp(12), 0, dp(12), dp(10))
        }
        root.addView(mapStatus)

        val settingsSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(Button(this).apply {
            text = "CONNECTION SETTINGS"
            setOnClickListener {
                settingsSection.visibility = if (settingsSection.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        })
        root.addView(settingsSection)
        settingsSection.addView(label("Google Places key"))
        val savedPlacesKey = getSharedPreferences("settings", MODE_PRIVATE)
            .getString("places_key", BuildConfig.PLACES_API_KEY).orEmpty()
        placesKey = field("Paste your Android Places API key").apply {
            setText(if (savedPlacesKey == "DEFAULT_API_KEY") "" else savedPlacesKey)
        }
        settingsSection.addView(placesKey, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        settingsSection.addView(label("Relay URL"))
        val savedRelayUrl = getSharedPreferences("settings", MODE_PRIVATE)
            .getString("relay_url", BuildConfig.DEFAULT_RELAY_URL)
        relayUrl = field("https://your-relay.example.com").apply { setText(savedRelayUrl) }
        settingsSection.addView(relayUrl, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        settingsSection.addView(label("Relay access token"))
        val savedAccessToken = getSharedPreferences("settings", MODE_PRIVATE).getString("access_token", "")
        accessToken = field("Long private token from relay setup").apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(savedAccessToken)
        }
        settingsSection.addView(accessToken, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))

        settingsSection.addView(label("Pairing code (same code in Zepp settings)"))
        pairingCode = field("Six characters").apply { setText(loadOrCreatePairingCode()) }
        settingsSection.addView(pairingCode, ViewGroup.LayoutParams.MATCH_PARENT, dp(54))
        settingsSection.visibility = if (savedRelayUrl.isNullOrBlank() || savedAccessToken.isNullOrBlank() ||
            savedPlacesKey.isBlank() || savedPlacesKey == "DEFAULT_API_KEY") View.VISIBLE else View.GONE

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

    private fun showNavigation(state: NavigationState?, status: String) {
        mapStatus.text = if (BuildConfig.MAPS_API_KEY == "DEFAULT_API_KEY")
            "Google Maps key needed for map tiles • $status" else status
        if (state == null) {
            instructionText.text = "Choose a destination to see directions"
            journeyText.text = "-- km  •  -- min  •  0 km/h"
            routeLine?.remove()
            routeLine = null
            destinationMarker?.remove()
            destinationMarker = null
            lastPolyline = ""
            lastDestinationPlaceId = ""
            return
        }

        if (state.destinationPlaceId != lastDestinationPlaceId) {
            routeLine?.remove()
            routeLine = null
            destinationMarker?.remove()
            destinationMarker = null
            lastPolyline = ""
            lastDestinationPlaceId = state.destinationPlaceId
        }
        destinationLabel.text = state.destinationName
        instructionText.text = if (state.routePolyline.isBlank()) "Calculating route…"
            else "${formatDistance(state.distanceToTurnMeters)} • ${state.instruction}"
        val minutes = maxOf(1, ceil(state.remainingSeconds / 60.0).toInt())
        journeyText.text = "${formatDistance(state.remainingDistanceMeters)} left  •  $minutes min  •  ${state.speedKph.toInt()} km/h"

        val map = googleMap ?: return
        val point = LatLng(state.latitude, state.longitude)
        showPosition(map, point, state.headingDegrees.toFloat())
        if (state.routePolyline.isNotBlank() && state.routePolyline != lastPolyline) {
            val routePoints = PolylineCodec.decode(state.routePolyline)
            if (routePoints.size > 1) {
                routeLine?.remove()
                routeLine = map.addPolyline(PolylineOptions().addAll(routePoints)
                    .color(Color.rgb(23, 105, 224)).width(resources.displayMetrics.density * 7f)
                    .zIndex(2f))
                destinationMarker?.remove()
                destinationMarker = map.addMarker(MarkerOptions().position(routePoints.last())
                    .title(state.destinationName))
                lastPolyline = state.routePolyline
            }
        }
    }

    private fun showPosition(map: GoogleMap, point: LatLng, heading: Float) {
        val existing = locationMarker
        if (existing == null) {
            locationMarker = map.addMarker(MarkerOptions().position(point)
                .icon(positionArrowIcon()).anchor(0.5f, 0.5f).flat(true).rotation(heading)
                .title("Your location"))
            if (followLocation) map.moveCamera(CameraUpdateFactory.newLatLngZoom(point, 17f))
            return
        }
        markerAnimation?.cancel()
        val from = existing.position
        markerAnimation = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 800L
            addUpdateListener { animation ->
                val part = animation.animatedFraction.toDouble()
                existing.position = LatLng(
                    from.latitude + (point.latitude - from.latitude) * part,
                    from.longitude + (point.longitude - from.longitude) * part,
                )
            }
            start()
        }
        existing.rotation = heading
        if (followLocation) map.animateCamera(CameraUpdateFactory.newLatLng(point), 800, null)
    }

    private fun showLastKnownLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        LocationServices.getFusedLocationProviderClient(this).lastLocation.addOnSuccessListener { location ->
            if (location != null && NavigationUpdates.latest == null) {
                googleMap?.let { showPosition(it, LatLng(location.latitude, location.longitude),
                    if (location.hasBearing()) location.bearing else 0f) }
            }
        }
    }

    private fun positionArrowIcon() = BitmapDescriptorFactory.fromBitmap(
        Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            val arrow = Path().apply {
                moveTo(40f, 5f)
                lineTo(70f, 71f)
                lineTo(40f, 54f)
                lineTo(10f, 71f)
                close()
            }
            canvas.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 9f
                strokeJoin = Paint.Join.ROUND
            })
            canvas.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(23, 105, 224)
                style = Paint.Style.FILL
            })
        },
    )

    private fun formatDistance(meters: Double): String = if (meters < 1000.0)
        "${meters.toInt()} m" else String.format(Locale.US, "%.1f km", meters / 1000.0)

    private fun requestRuntimePermissions() {
        val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (android.os.Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        val missing = permissions.filter { ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), 10)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 10 && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            showLastKnownLocation()
        }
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
