package com.cmp309.walktracker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.*
import java.util.Locale

/**
 * Screen for reviewing a previously recorded walk from the history screen
 * have a draggable bottom sheet containing statistics and recorded stops(complex UI interaction for requirements)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutePreviewScreen(walk: WalkRecord, onBack: () -> Unit) {
    val cameraPositionState = rememberCameraPositionState()

    val scaffoldState = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(
            initialValue = SheetValue.PartiallyExpanded
        )
    )

    val hours = walk.durationSeconds / 3600
    val minutes = (walk.durationSeconds % 3600) / 60
    val seconds = walk.durationSeconds % 60
    val durationStr = String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)

    //Make camera to zoom out just enough to entire walk fits on the screen
    LaunchedEffect(walk) {
        if (walk.routePoints.isNotEmpty()) {
            val boundsBuilder = LatLngBounds.Builder()
            walk.routePoints.forEach { boundsBuilder.include(it) }
            // Include markers
            walk.stops.forEach { boundsBuilder.include(LatLng(it.lat, it.lng)) }

            try {
                cameraPositionState.move(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 150))
            } catch (e: Exception) {
            }
        }
    }

    // A Scaffold that layers a draggable drawer over main background content
    BottomSheetScaffold(
        scaffoldState = scaffoldState,
        sheetPeekHeight = 120.dp,
        sheetContainerColor = MaterialTheme.colorScheme.surface,
        sheetContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .fillMaxHeight(0.8f)
            ) {
                Text(
                    text = walk.name,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatItem(
                        label = stringResource(R.string.stat_distance),
                        value = stringResource(R.string.history_format_distance, walk.distanceKm)
                    )
                    StatItem(label = stringResource(R.string.stat_time_caps), value = durationStr)
                    StatItem(label = stringResource(R.string.stat_pace), value = walk.pace)
                    StatItem(label = stringResource(R.string.stat_steps), value = walk.steps.toString())
                }

                Spacer(modifier = Modifier.height(32.dp))

                if (walk.stops.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.route_notes_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(walk.stops) { index, stop ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(top = 2.dp, end = 12.dp)
                                    )
                                    Column {
                                        Text(
                                            text = stringResource(R.string.stop_number, index + 1),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stop.note,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.route_no_stops),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 24.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            GoogleMap(
                contentPadding = innerPadding,
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                // Disable user interaction controls
                uiSettings = MapUiSettings(myLocationButtonEnabled = false, zoomControlsEnabled = false)
            ) {
                // Draw the solid blue polyline representing the walked route
                if (walk.routePoints.size > 1) {
                    Polyline(points = walk.routePoints, color = colorScheme.secondary, width = 15f)
                }

                walk.stops.forEach { stop ->
                    Marker(
                        state = MarkerState(position = LatLng(stop.lat, stop.lng)),
                        title = stringResource(R.string.marker_stop),
                        snippet = stop.note
                    )
                }
            }

            SmallFloatingActionButton(
                onClick = onBack,
                modifier = Modifier
                    .padding(16.dp)
                    .padding(top = 24.dp)
                    .align(Alignment.TopStart),
                containerColor = MaterialTheme.colorScheme.surface,
                shape = CircleShape
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
        }
    }
}