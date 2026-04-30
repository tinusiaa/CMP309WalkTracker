package com.cmp309.walktracker



import android.location.Location

import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableStateListOf

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.setValue

import androidx.lifecycle.ViewModel

import androidx.lifecycle.viewModelScope

import com.google.android.gms.maps.model.LatLng

import com.google.firebase.firestore.FirebaseFirestore

import com.google.firebase.auth.FirebaseAuth

import kotlinx.coroutines.delay

import kotlinx.coroutines.launch

import android.content.Context

import android.location.Geocoder

import kotlinx.coroutines.suspendCancellableCoroutine

import java.util.Calendar

import java.util.Locale

import kotlin.coroutines.resume




// Data class representing a stop of interest marked by the user
data class RouteStop(

    val lat: Double,

    val lng: Double,

    val note: String

)

//Logic for an active tracking session
class TrackerViewModel : ViewModel() {

    // Initialize Firestore
    private val db = FirebaseFirestore.getInstance()

    var isTracking by mutableStateOf(false)

        private set

    var isReviewing by mutableStateOf(false)

        private set

    var isSaving by mutableStateOf(false)

        private set

    var timeInSeconds by mutableStateOf(0)

        private set

    val pathPoints = mutableStateListOf<LatLng>()

    var distanceInKm by mutableStateOf(0f)

        private set

    val routeStops = mutableStateListOf<RouteStop>()

    var suggestedWalkName by mutableStateOf("")

        private set

    var steps by mutableStateOf(0)

        private set

    // Increments the step counter via the hardware sensor
    fun addStep() {

        if (isTracking) {

            steps++

        }

    }


    var showEmptyWalkAlert by mutableStateOf(false)

        private set

    // Closes the alert shown when a walk is canceled due to 0 distance
    fun dismissEmptyWalkAlert() {

        showEmptyWalkAlert = false

    }

    // If the user has moved further than 5 meters from the last recorded point, it updates the total distance and adds the point to the path
    fun addLocationPoint(latLng: LatLng) {
        if (pathPoints.isNotEmpty()) {
            val lastPoint = pathPoints.last()
            val results = FloatArray(1)
            Location.distanceBetween(
                lastPoint.latitude, lastPoint.longitude,
                latLng.latitude, latLng.longitude,
                results
            )

            val distanceInMeters = results[0]

            // 5-meter filter reduces array size
            if (distanceInMeters > 5f) {
                distanceInKm += distanceInMeters / 1000f
                pathPoints.add(latLng)
            }
        } else {
            // Always add the very first point
            pathPoints.add(latLng)
        }
    }

    //Start tracking and the background timer
    fun startTracking() {
        // Prevent starting multiple timers if the user double-taps "Start"
        if (isTracking) return

        isTracking = true

        viewModelScope.launch {
            while (isTracking) {
                delay(1000)
                if (isTracking) {
                    timeInSeconds++
                }
            }
        }
    }

    fun pauseTracking() {
        isTracking = false
    }


    //Add a stop marker at the current user location
    fun addStop(note: String) {
        val currentLocation = pathPoints.lastOrNull()
        if (currentLocation != null && note.isNotBlank()) {
            routeStops.add(
                RouteStop(
                    lat = currentLocation.latitude,
                    lng = currentLocation.longitude,
                    note = note.trim()
                )
            )
        }
    }


    //Stop tracking and if walk valid (> 0 km), initiates Geocoding. If invalid, discards and alerts the user
    fun stopTracking(context: Context) {
        isTracking = false
        if (pathPoints.isNotEmpty() && distanceInKm > 0) {
            viewModelScope.launch {
                val startPoint = pathPoints.first()
                suggestedWalkName = generateWalkName(context, startPoint)
                isReviewing = true
            }
        } else {
            showEmptyWalkAlert = true
            resetTrackingData()
        }
    }

    // Generate walk name using time and starting GPS coordinates
    private suspend fun generateWalkName(context: Context, startPoint: LatLng): String {
        val timeOfDay = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {

            in 5..11 -> context.getString(R.string.walk_time_morning)
            in 12..16 -> context.getString(R.string.walk_time_afternoon)
            in 17..20 -> context.getString(R.string.walk_time_evening)
            else -> context.getString(R.string.walk_time_night)

        }

        val fallbackName = "$timeOfDay Walk"

        if (!Geocoder.isPresent()) return fallbackName

        return suspendCancellableCoroutine { continuation ->

            try {
                val geocoder = Geocoder(context, Locale.getDefault())

                // Fetch exactly 1 result for starting coordinates
                geocoder.getFromLocation(startPoint.latitude, startPoint.longitude, 1) { addresses ->
                    val address = addresses.firstOrNull()

                    // Try to grab the city, or street, or area for name
                    val locationName = address?.locality ?: address?.thoroughfare ?: address?.subAdminArea

                    if (locationName != null) {
                        continuation.resume("$timeOfDay Walk in $locationName")
                    } else {
                        continuation.resume(fallbackName)
                    }
                }
            } catch (e: Exception) {
                // If there's no internet or the geocoder fails
                if (continuation.isActive) {
                    continuation.resume(fallbackName)
                }
            }
        }
    }

    fun discardWalk() {
        isReviewing = false
        resetTrackingData()
    }

    // Validate walk data and pushes it to Firebase
    //Use offline caching to instantly close the UI without waiting for server response
    fun saveWalkToFirebase(walkName: String, finalStops: List<RouteStop>) {
        if (isSaving) return
        isSaving = true

        val pointsToSave = pathPoints.map {
            mapOf("lat" to it.latitude, "lng" to it.longitude)
        }

        val stopsToSave = finalStops.map {

            mapOf("lat" to it.lat, "lng" to it.lng, "note" to it.note)

        }

        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: "unknown_user"

        val finalName = if (walkName.isNotBlank()) walkName else "My Walk"

        val walkData = mapOf(
            "userId" to userId,
            "name" to finalName,
            "timestamp" to System.currentTimeMillis(),
            "distanceKm" to distanceInKm,
            "durationSeconds" to timeInSeconds,
            "pace" to getFormattedPace(),
            "steps" to steps,
            "routePoints" to pointsToSave,
            "stops" to stopsToSave
        )

        db.collection("walks").add(walkData)
        isSaving = false
        isReviewing = false
        resetTrackingData()
    }

    //Reset the active session state
    private fun resetTrackingData() {
        timeInSeconds = 0
        pathPoints.clear()
        routeStops.clear()
        steps = 0
        distanceInKm = 0f
    }

    //Formats the tracking time into HH:MM:SS
    fun getFormattedTime(): String {
        val hours = timeInSeconds / 3600
        val minutes = (timeInSeconds % 3600) / 60
        val seconds = timeInSeconds % 60
        return String.format("%02d:%02d:%02d", hours, minutes, seconds)
    }

    //Calculates the pace in minutes per kilometer
    fun getFormattedPace(): String {
        if (distanceInKm <= 0 || timeInSeconds <= 0) return "0:00"
        val totalMinutes = timeInSeconds / 60f
        val paceDecimal = totalMinutes / distanceInKm
        val minutes = paceDecimal.toInt()
        val seconds = ((paceDecimal - minutes) * 60).toInt()
        return String.format("%d:%02d", minutes, seconds)
    }
}