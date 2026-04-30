package com.cmp309.walktracker

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.android.gms.maps.model.LatLng

//Data model representing a single completed walk
data class WalkRecord(
    val id: String = "",
    val name: String = "",
    val timestamp: Long = 0L,
    val distanceKm: Float = 0f,
    val durationSeconds: Int = 0,
    val pace: String = "",
    val steps: Int = 0,
    val routePoints: List<LatLng> = emptyList(),
    val stops: List<RouteStop> = emptyList()
)

//ViewModel responsible for managing the user's historical walk data
class HistoryViewModel : ViewModel() {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    val walks = mutableStateListOf<WalkRecord>()

    // Manages the display of the loading spinner while waiting for network responses
    var isLoading by mutableStateOf(true)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    var selectedWalk by mutableStateOf<WalkRecord?>(null)

    init {
        fetchHistory()
    }

    //Download all historical walks for the currently logged-in user
    fun fetchHistory() {
        val userId = auth.currentUser?.uid ?: return

        isLoading = true
        errorMessage = null

        db.collection("walks")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { result ->
                val fetchedWalks = mutableListOf<WalkRecord>()

                for (document in result) {
                    val rawPoints = document.get("routePoints") as? List<Map<String, Any>> ?: emptyList()
                    val parsedPoints = rawPoints.mapNotNull {
                        val lat = (it["lat"] as? Number)?.toDouble()
                        val lng = (it["lng"] as? Number)?.toDouble()
                        if (lat != null && lng != null) LatLng(lat, lng) else null
                    }

                    val rawStops = document.get("stops") as? List<Map<String, Any>> ?: emptyList()
                    val parsedStops = rawStops.mapNotNull {
                        val lat = (it["lat"] as? Number)?.toDouble()
                        val lng = (it["lng"] as? Number)?.toDouble()
                        val note = it["note"] as? String ?: ""
                        if (lat != null && lng != null) RouteStop(lat, lng, note) else null
                    }

                    val walk = WalkRecord(
                        id = document.id,
                        name = document.getString("name") ?: "Unnamed Walk",
                        timestamp = document.getLong("timestamp") ?: 0L,
                        distanceKm = document.getDouble("distanceKm")?.toFloat() ?: 0f,
                        durationSeconds = document.getLong("durationSeconds")?.toInt() ?: 0,
                        pace = document.getString("pace") ?: "0:00",
                        steps = document.getLong("steps")?.toInt() ?: 0,
                        routePoints = parsedPoints,
                        stops = parsedStops
                    )
                    fetchedWalks.add(walk)
                }

                // Clear any old data
                walks.clear()

                // Sort locally so the most recent walks appear at the top of the UI list
                walks.addAll(fetchedWalks.sortedByDescending { it.timestamp })
                isLoading = false
            }
            .addOnFailureListener { e ->
                errorMessage = e.localizedMessage
                isLoading = false
            }
    }

    // Permanently deletes a specific walk record from the cloud database and the local UI
    fun deleteWalk(walk: WalkRecord) {
        if (walk.id.isBlank()) return

        // Send the delete command to Firestore
        db.collection("walks").document(walk.id)
            .delete()
            .addOnSuccessListener {
                // Once the server confirms deletion, instantly remove it from the local UI list
                walks.remove(walk)
            }
            .addOnFailureListener { e ->
                errorMessage = "Failed to delete: ${e.localizedMessage}"
            }
    }
}