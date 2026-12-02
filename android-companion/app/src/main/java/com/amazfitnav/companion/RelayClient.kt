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

    fun publish(state: NavigationState) {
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
    }
}
