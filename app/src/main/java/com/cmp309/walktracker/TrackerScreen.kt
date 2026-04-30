package com.cmp309.walktracker

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.location.*
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * A dialog that appears when the user stops tracking a walk.
 * It allows the user to review their generated walk name and change it, edit any notes about stops they took,
 * and finalise the save process to Firebase.
 */
@Composable
fun ReviewWalkDialog(
    stops: List<RouteStop>,
    isSaving: Boolean,
    suggestedName: String,
    onSave: (String, List<RouteStop>) -> Unit,
    onCancel: () -> Unit
) {
    // Initialize the text field with the Geocoder's suggested address
    var walkName by remember(suggestedName) { mutableStateOf(suggestedName) }
    val editedStops = remember { mutableStateListOf(*stops.toTypedArray()) }

    Dialog(
        onDismissRequest = { if (!isSaving) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(stringResource(R.string.review_walk_title), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = walkName,
                    onValueChange = { walkName = it },
                    label = { Text(stringResource(R.string.review_walk_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Only render the stops list if the user actually added them
                if (editedStops.isNotEmpty()) {
                    Text(stringResource(R.string.review_edit_stops), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(editedStops) { index, stop ->
                            OutlinedTextField(
                                value = stop.note,
                                onValueChange = { newNote ->
                                    editedStops[index] = stop.copy(note = newNote)
                                },
                                label = { Text(stringResource(R.string.stop_number, index + 1)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onCancel, enabled = !isSaving) {
                        Text(stringResource(R.string.review_discard_walk), color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = { onSave(walkName, editedStops) }, enabled = !isSaving
                    ) {
                        Text(stringResource(R.string.review_save_walk))
                    }
                }
            }
        }
    }
}

/**
 * The primary active tracking screen of the application.
 * Manages Google Maps rendering, location tracking requests, step sensor listeners,
 * and user interactions during a walk.
 */
@SuppressLint("MissingPermission")
@Composable
fun TrackerScreen(viewModel: TrackerViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colorScheme = MaterialTheme.colorScheme

    // Hardware and Sensor Management
    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    val sensorManager = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val stepSensor = remember { sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) }
    val cameraPositionState = rememberCameraPositionState()

    var hasLocationPermission by remember { mutableStateOf(false) }
    var showStopDialog by remember { mutableStateOf(false) }
    var stopNote by remember { mutableStateOf("") }

    // Launcher to request required runtime permissions
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { permissions ->
            hasLocationPermission = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        }
    )

    // Configure GPS updates every 3 seconds
    val locationRequest = remember {
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000).build()
    }

    // Callback fired by the FusedLocationProvider whenever a new GPS ping is received
    val locationCallback = remember {
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    val currentLatLng = LatLng(location.latitude, location.longitude)
                    viewModel.addLocationPoint(currentLatLng)
                    cameraPositionState.move(CameraUpdateFactory.newLatLng(currentLatLng))
                }
            }
        }
    }

    // On initial composition, prompt the user for necessary permissions
    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.ACTIVITY_RECOGNITION
            )
        )
    }

    // Fetch the last known location instantly to center the map before tracking begins
    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                location?.let {
                    val userLocation = LatLng(it.latitude, it.longitude)
                    cameraPositionState.move(CameraUpdateFactory.newLatLngZoom(userLocation, 15f))
                }
            }
        }
    }

    // Manage Location Updates: Start or stop the GPS stream based on the ViewModel's state
    LaunchedEffect(viewModel.isTracking, hasLocationPermission) {
        if (viewModel.isTracking && hasLocationPermission) {
            try {
                fusedLocationClient.requestLocationUpdates(
                    locationRequest,
                    locationCallback,
                    Looper.getMainLooper()
                )
            } catch (e: SecurityException) {
                // Failsafe in case permissions were revoked mid-session
            }
        } else {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        }
    }

    // Lifecycle-aware sensor registration to prevent battery drain
    DisposableEffect(lifecycleOwner, viewModel.isTracking) {
        val stepListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                // The step detector fires a '1.0' every time a physical step is taken
                if (event?.sensor?.type == Sensor.TYPE_STEP_DETECTOR) {
                    viewModel.addStep()
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        // Unregister the sensor if the app goes to the background and the app is not actively tracking a walk
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (viewModel.isTracking && stepSensor != null) {
                        sensorManager.registerListener(
                            stepListener,
                            stepSensor,
                            SensorManager.SENSOR_DELAY_FASTEST
                        )
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (!viewModel.isTracking) {
                        sensorManager.unregisterListener(stepListener)
                    }
                }
                else -> {}
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sensorManager.unregisterListener(stepListener)
        }
    }


    // Use BoxWithConstraints to mathematically calculate map height,
    // ensuring the UI scrolls smoothly on smaller devices while stretching on larger ones.
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        // Reserve ~320dp for the stats card and buttons; give the rest to the map
        val mapHeight = (maxHeight - 320.dp).coerceAtLeast(350.dp)
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Map Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(mapHeight)
                    .background(colorScheme.surface)
            ) {
                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = cameraPositionState,
                    uiSettings = MapUiSettings(myLocationButtonEnabled = true),
                    properties = MapProperties(isMyLocationEnabled = hasLocationPermission)
                ) {
                    // Draw the line on map representing the user's route
                    if (viewModel.pathPoints.size > 1) {
                        Polyline(
                            points = viewModel.pathPoints.toList(),
                            color = colorScheme.secondary,
                            width = 15f
                        )
                    }

                    // Render all recorded stops as markers
                    viewModel.routeStops.forEach { stop ->
                        Marker(
                            state = MarkerState(position = LatLng(stop.lat, stop.lng)),
                            title = stringResource(R.string.marker_stop),
                            snippet = stop.note
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Statistics Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = viewModel.getFormattedTime(), fontSize = 48.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatItem(
                            label = stringResource(R.string.stat_distance),
                            value = stringResource(R.string.history_format_distance, viewModel.distanceInKm)
                        )
                        StatItem(
                            label = stringResource(R.string.stat_steps),
                            value = viewModel.steps.toString()
                        )
                        StatItem(
                            label = stringResource(R.string.stat_pace),
                            value = viewModel.getFormattedPace()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Controls buttons (Start, Pause, Stop, Mark Stop)
            if (!viewModel.isTracking) {
                Button(
                    onClick = {
                        viewModel.startTracking()
                        val intent = Intent(context, TrackingService::class.java).apply {
                            action = "ACTION_START"
                        }
                        context.startForegroundService(intent)
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Text(stringResource(R.string.start_walking), fontSize = 18.sp)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(
                        onClick = { showStopDialog = true },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.secondary)
                    ) {
                        Text(stringResource(R.string.mark_stop), fontSize = 18.sp)
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(
                            onClick = { viewModel.pauseTracking() },
                            modifier = Modifier.weight(1f).height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colorScheme.tertiary)
                        ) {
                            Text(stringResource(R.string.pause))
                        }

                        Button(
                            onClick = { viewModel.stopTracking(context) },
                            modifier = Modifier.weight(1f).height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error)
                        ) {
                            Text(stringResource(R.string.stop))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    //Overlay dialogs
    //Add note about stop dialog
    if (showStopDialog) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text(stringResource(R.string.dialog_add_note_title)) },
            text = {
                OutlinedTextField(
                    value = stopNote,
                    onValueChange = { stopNote = it },
                    label = { Text(stringResource(R.string.dialog_add_note_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    maxLines = 3
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addStop(stopNote)
                        stopNote = ""
                        showStopDialog = false
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        stopNote = ""
                        showStopDialog = false
                    }
                ) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Walk discarded alert (0 distance)
    if (viewModel.showEmptyWalkAlert) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissEmptyWalkAlert() },
            title = {
                Text(
                    text = stringResource(R.string.alert_empty_walk_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = { Text(stringResource(R.string.alert_empty_walk_text)) },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissEmptyWalkAlert() }
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            }
        )
    }

    // Final review dialog
    if (viewModel.isReviewing) {
        ReviewWalkDialog(
            stops = viewModel.routeStops,
            isSaving = viewModel.isSaving,
            suggestedName = viewModel.suggestedWalkName,
            onSave = { walkName, updatedStops ->
                viewModel.saveWalkToFirebase(walkName, updatedStops)
                // Shut down the foreground service
                val intent = Intent(context, TrackingService::class.java).apply {
                    action = "ACTION_STOP"
                }
                context.startService(intent)
            },
            onCancel = {
                viewModel.discardWalk()
                // Shut down the foreground service
                val intent = Intent(context, TrackingService::class.java).apply {
                    action = "ACTION_STOP"
                }
                context.startService(intent)
            }
        )
    }
}

//Reusable layout component for displaying statistics

@Composable
fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}