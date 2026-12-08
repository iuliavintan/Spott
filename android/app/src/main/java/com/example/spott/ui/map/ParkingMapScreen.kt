package com.example.spott.ui.map

import com.example.spott.car.SavedCarState
import com.example.spott.ui.theme.SpottStatus
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spott.map.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParkingMapScreen(
    state: MapUiState,
    configured: Boolean,
    picking: Boolean,
    onSearch: () -> Unit,
    onSavedDrafts: () -> Unit,
    onNew: () -> Unit,
    onUse: (SelectedLocation) -> Unit,
    onSelectPoint: (GeoPoint) -> Unit,
    onSelectDraft: (String) -> Unit,
    onRename: (String) -> Unit,
    onClear: () -> Unit,
    onCenter: (GeoPoint) -> Unit,
    onCameraMoved: (GeoPoint) -> Unit,
    onRetry: () -> Unit,
    onDetails: (String) -> Unit,
    onEdit: (String) -> Unit,
    onBack: () -> Unit,
    car: SavedCarState = SavedCarState(),
    onBeginCar: (Boolean) -> Unit = {},
    onConfirmCar: (GeoPoint) -> Unit = {},
    onCancelCar: () -> Unit = {},
    onCarDetails: () -> Unit = {},
    onClearCar: () -> Unit = {},
    onRetryCar: () -> Unit = {}
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = car.choosing || car.showingDetails) { if (!car.busy) onCancelCar() }
    var loaded by remember { mutableStateOf(false) }
    var slowLoad by remember { mutableStateOf(false) }
    var mapRetry by remember { mutableIntStateOf(0) }
    val selected = state.selection
    val draft = state.selectedDraft
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compactHeight = windowHeight < 480.dp
    val peek = minOf(if (selected != null || draft != null || car.choosing || car.showingDetails) 288.dp else 168.dp,
        windowHeight * 0.38f)
    val scaffold = rememberBottomSheetScaffoldState()
    val sheetOffset = runCatching { scaffold.bottomSheetState.requireOffset() }.getOrNull()
    val visibleSheetHeight = sheetOffset?.let { offset ->
        (windowHeight - with(LocalDensity.current) { offset.toDp() }).coerceIn(peek, windowHeight)
    } ?: peek
    LaunchedEffect(car.choosing, car.showingDetails, selected != null) {
        scaffold.bottomSheetState.partialExpand()
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
        title = { Text("Clear parked car?") }, text = { Text("Remove this private position from this device?") },
        confirmButton = { TextButton(onClick = { confirmClear = false; onClearCar() }) { Text("Clear location") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Keep location") } })
    LaunchedEffect(configured, loaded, mapRetry) {
        if (configured && !loaded) { delay(12_000); slowLoad = true }
    }
    BottomSheetScaffold(
        scaffoldState = scaffold,
        sheetPeekHeight = peek,
        sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        sheetContainerColor = MaterialTheme.colorScheme.surface,
        sheetContent = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState())
                .navigationBarsPadding().imePadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    !picking && car.showingDetails && car.location != null -> {
                        val parked = car.location
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text("My parked car", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = onCancelCar, enabled = !car.busy) { Icon(Icons.Rounded.Close, "Close car details") }
                        }
                        SpottStatus("Private on this device", Icons.Rounded.Lock)
                        Text("${parked.point.latitude}, ${parked.point.longitude}", style = MaterialTheme.typography.bodyMedium)
                        Text("Confirmed ${com.example.spott.ui.drafts.formatDraftTimestamp(parked.confirmedAt)}", style = MaterialTheme.typography.bodyMedium)
                        if (parked.updatedAt != parked.confirmedAt) Text("Adjusted ${com.example.spott.ui.drafts.formatDraftTimestamp(parked.updatedAt)}", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { onBeginCar(true) }, enabled = !car.busy, modifier = Modifier.fillMaxWidth()) { Text("Adjust location") }
                        TextButton(onClick = { confirmClear = true }, enabled = !car.busy, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Clear location") }
                    }
                    !picking && car.choosing -> {
                        Text(if (car.adjusting) "Adjust your parked car" else "Where did you park?", style = MaterialTheme.typography.titleLarge)
                        if (selected == null) {
                            Text("Use your device location, or search and touch and hold the map.", style = MaterialTheme.typography.bodyMedium)
                            DeviceLocationButton(onLocation = onSelectPoint, label = "Use current location", expanded = true)
                            OutlinedButton(onClick = onSearch, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Search, null); Spacer(Modifier.width(8.dp)); Text("Search for an address") }
                        } else {
                            SpottStatus("Review before saving", Icons.Rounded.DirectionsCar)
                            Text(selected.address.ifBlank { "Selected map position" }, style = MaterialTheme.typography.titleMedium)
                            Text("${selected.point.latitude}, ${selected.point.longitude}", style = MaterialTheme.typography.bodyMedium)
                            Text("Drag the car pin or touch and hold to adjust. Only you can see this location.", style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { onConfirmCar(selected.point) }, enabled = !car.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                                Text(if (car.busy) "Saving..." else if (car.adjusting) "Confirm adjustment" else "Confirm parked here")
                            }
                        }
                        TextButton(onClick = onCancelCar, enabled = !car.busy) { Text("Cancel") }
                    }
                    selected != null -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(selected.address.ifBlank { "Selected location" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "Clear selection") }
                        }
                        Text("${selected.point.latitude}, ${selected.point.longitude}", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { onUse(selected) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(if (picking) "Use this location" else "Save parking draft")
                        }
                        if (!picking) FilledTonalButton(onClick = { onBeginCar(false) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.DirectionsCar, null); Spacer(Modifier.width(8.dp)); Text("Parked here")
                        }
                        OutlinedTextField(value = selected.address, onValueChange = onRename, modifier = Modifier.fillMaxWidth(),
                            label = { Text("Location description") }, supportingText = {
                                if (state.resolvingAddress) Text("Finding address…")
                            })
                        Text("Drag the pin or touch and hold another point to adjust.", style = MaterialTheme.typography.bodySmall)
                    }
                    draft != null -> {
                        Text("Unpublished draft", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(draft.location, style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { onDetails(draft.id) }) { Text("View details") }
                            OutlinedButton(onClick = { onEdit(draft.id) }) { Text("Edit draft") }
                        }
                        Text(draft.notes.ifBlank { "No notes added" }, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text("Updated ${com.example.spott.ui.drafts.formatDraftTimestamp(draft.updatedAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                    else -> {
                        if (!picking) {
                            Button(onClick = { onBeginCar(false) }, enabled = !car.loading && !car.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                                Icon(Icons.Rounded.DirectionsCar, null); Spacer(Modifier.width(12.dp)); Text("Parked here")
                            }
                        }
                        Text(if (picking) "Choose a location" else "A little less circling.", style = MaterialTheme.typography.titleLarge)
                        Text(if (configured) "Search or touch and hold the map to choose a place."
                            else "Open saved drafts or add a location manually.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!picking && car.error != null) {
                    Text(car.error, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetryCar) { Text("Retry saved car") }
                }
                if (state.loading || (!picking && car.loading)) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.storageError) TextButton(onClick = onRetry) { Text("Could not load drafts. Try again") }
            }
        }
    ) {
        Box(Modifier.fillMaxSize()) {
            if (configured) {
                key(mapRetry) {
                    NativeParkingMap(state, isSystemInDarkTheme(), visibleSheetHeight, onSelectPoint, onSelectDraft, onCameraMoved, onCarDetails) { loaded = true }
                }
            } else {
                Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Rounded.Map, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Map unavailable", style = MaterialTheme.typography.headlineSmall)
                    Text("Your saved drafts are still here. You can view them or add a new one.")
                    Button(onClick = onSavedDrafts) { Text("Open saved drafts") }
                }
            }
            Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp).widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (compactHeight) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (picking) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                        Surface(onClick = onSearch, shape = MaterialTheme.shapes.medium, shadowElevation = 2.dp, modifier = Modifier.weight(1f)) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Search, null)
                                Text("Search places", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        DeviceLocationButton(onLocation = if (car.choosing) onSelectPoint else onCenter)
                        if (!picking) {
                            if (car.location != null) FilledTonalIconButton(onClick = onCarDetails) { Icon(Icons.Rounded.DirectionsCar, "My parked car") }
                            FilledTonalButton(onClick = onSavedDrafts) { Text("Saved drafts") }
                            FilledTonalButton(onClick = onNew) { Text("New draft") }
                        }
                    }
                } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    if (picking) FilledTonalButton(onClick = onBack) { Text("Back") }
                    else Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                        Text("spott", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary)
                    }
                    if (!picking) FilledTonalButton(onClick = onSavedDrafts) { Icon(Icons.Rounded.Bookmarks, null); Spacer(Modifier.width(8.dp)); Text("Saved drafts") }
                }
                Surface(onClick = onSearch, shape = RoundedCornerShape(24.dp), shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Search places", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                }
                if (slowLoad && !loaded) Surface(shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Map is taking longer to load. Check your connection or open saved drafts.")
                        TextButton(onClick = { slowLoad = false; mapRetry++ }) { Text("Retry map") }
                    }
                }
            }
            if (!compactHeight) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = peek + 56.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (configured) {
                        DeviceLocationButton(onLocation = if (car.choosing) onSelectPoint else onCenter)
                        SmallFloatingActionButton(modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), onClick = { onCenter(selected?.point ?: draft?.mapPointOrNull() ?: GeoPoint.Timisoara) }, containerColor = MaterialTheme.colorScheme.surface) {
                            Icon(Icons.Rounded.CenterFocusStrong, "Recenter map")
                        }
                    }
                }
                if (!picking && car.location != null && !car.choosing) SmallFloatingActionButton(modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), onClick = onCarDetails, containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Rounded.DirectionsCar, "My parked car")
                }
                if (!picking && !car.choosing) ExtendedFloatingActionButton(onClick = onNew, containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(12.dp))
                    Text("New draft")
                }
            }
        }
    }
}
