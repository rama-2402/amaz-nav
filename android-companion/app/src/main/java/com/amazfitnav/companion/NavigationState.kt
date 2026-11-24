package com.amazfitnav.companion

data class NavigationState(
    val revision: Long,
    val stepId: Int,
    val mode: String,
    val instruction: String,
    val maneuver: String,
    val distanceToTurnMeters: Double,
    val remainingDistanceMeters: Double,
    val remainingSeconds: Double,
    val headingDegrees: Double,
    val speedKph: Double,
    val latitude: Double,
    val longitude: Double,
    val destinationPlaceId: String,
    val destinationName: String,
    val routePolyline: String = "",
)
