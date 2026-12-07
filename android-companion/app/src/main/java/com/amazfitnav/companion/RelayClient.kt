package com.amazfitnav.companion

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class RelayClient(
    private val relayBaseUrl: String,
    private val pairingCode: String,
    private val accessToken: String,
) {
    fun end() {
        val endpoint = URL("${relayBaseUrl.trimEnd('/')}/v1/session/${pairingCode.uppercase()}/state")
        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            connectTimeout = 5_000
            readTimeout = 5_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try { connection.responseCode } finally { connection.disconnect() }
    }

    fun publish(state: NavigationState): NavigationState {
        val endpoint = URL(
            "${relayBaseUrl.trimEnd('/')}/v1/session/${pairingCode.uppercase()}/state"
        )
        val body = JSONObject()
            .put("revision", state.revision)
            .put("stepId", state.stepId)
            .put("mode", state.mode)
            .put("instruction", state.instruction)
            .put("maneuver", state.maneuver)
            .put("distanceToTurnMeters", state.distanceToTurnMeters)
            .put("remainingDistanceMeters", state.remainingDistanceMeters)
            .put("remainingSeconds", state.remainingSeconds)
            .put("headingDegrees", state.headingDegrees)
            .put("speedKph", state.speedKph)
            .put("latitude", state.latitude)
            .put("longitude", state.longitude)
            .put("destinationPlaceId", state.destinationPlaceId)
            .put("destinationName", state.destinationName)
            .put("routePolyline", state.routePolyline)
            .toString()

        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        if (status !in 200..299) {
            val message = connection.errorStream?.bufferedReader()?.use { it.readText() }
            throw IllegalStateException("Relay returned $status: ${message.orEmpty()}")
        }
        connection.disconnect()
        return fetchNavigationState()
    }

    private fun fetchNavigationState(): NavigationState {
        val endpoint = URL("${relayBaseUrl.trimEnd('/')}/v1/session/${pairingCode.uppercase()}/state")
        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 10_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("Route status $status")
            val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (!data.optBoolean("active", true)) throw IllegalStateException("Session ended")
            return NavigationState(
                revision = data.getLong("revision"),
                stepId = data.getInt("stepId"),
                mode = data.getString("mode"),
                instruction = data.getString("instruction"),
                maneuver = data.optString("maneuver", "STRAIGHT"),
                distanceToTurnMeters = data.getDouble("distanceToTurnMeters"),
                remainingDistanceMeters = data.getDouble("remainingDistanceMeters"),
                remainingSeconds = data.getDouble("remainingSeconds"),
                headingDegrees = data.getDouble("headingDegrees"),
                speedKph = data.getDouble("speedKph"),
                latitude = data.getDouble("latitude"),
                longitude = data.getDouble("longitude"),
                destinationPlaceId = data.getString("destinationPlaceId"),
                destinationName = data.getString("destinationName"),
                routePolyline = data.optString("routePolyline", ""),
            )
        } finally {
            connection.disconnect()
        }
    }
}
