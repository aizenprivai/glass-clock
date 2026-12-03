package com.aizen.glassweather.ui.cities

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Locator
import com.aizen.glassweather.data.Place
import com.aizen.glassweather.data.Repository
import com.aizen.glassweather.data.SettingsStore
import com.aizen.glassweather.data.Units
import com.aizen.glassweather.data.Wmo
import com.aizen.glassweather.ui.components.WeatherIcon
import com.aizen.glassweather.ui.components.glass
import com.aizen.glassweather.ui.theme.Amber
import com.aizen.glassweather.ui.theme.TextDim
import com.aizen.glassweather.ui.theme.TextFaint
import kotlinx.coroutines.launch

private val RowH = 76.dp
private val RowGap = 10.dp
private val RowShape = RoundedCornerShape(22.dp)

/**
 * City list: search field on top (Open-Meteo geocoding); below it, "current location" with its
 * switch and the saved cities with their cached weather. Hold a city's handle to drag it to a new
 * place, swipe it away to remove it (with Undo). Tapping a city opens its page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CitiesScreen(search: Boolean, onBack: () -> Unit, onPick: (placeId: String) -> Unit, vm: CitiesViewModel = viewModel()) {
    val context = LocalContext.current
    val saved by vm.saved.collectAsStateWithLifecycle()
    val s by vm.search.collectAsStateWithLifecycle()
    val settings by SettingsStore.get(context).collectAsStateWithLifecycle()
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) SettingsStore.update(context) { it.copy(useLocation = true) }
    }
    val current = remember { Repository.get(context).lastCurrent() }
    CitiesContent(
        search, onBack, onPick, saved, s, settings.useLocation, current,
        onToggleLocation = { on ->
            if (on && !Locator.hasPermission(context)) askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            else SettingsStore.update(context) { it.copy(useLocation = on) }
        },
        units = settings.units, actions = vm,
    )
}

/** Stateless body of [CitiesScreen] (also what the render tests draw). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CitiesContent(
    search: Boolean, onBack: () -> Unit, onPick: (placeId: String) -> Unit,
    saved: List<Place>, s: CitiesViewModel.Search, useLocation: Boolean, current: Place?,
    onToggleLocation: (Boolean) -> Unit, units: Units, actions: CityActions,
) {
    val vm = actions
    val context = LocalContext.current
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (search) runCatching { focus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF16202E), Color(0xFF26364C), Color(0xFF1A2433)))),
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White) }
                Text(stringResource(R.string.cities_title), style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            TextField(
                value = s.query,
                onValueChange = vm::onQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus).clip(RoundedCornerShape(18.dp)),
                placeholder = { Text(stringResource(R.string.search_hint), color = TextFaint) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TextDim) },
                trailingIcon = {
                    when {
                        s.busy -> CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        s.query.isNotEmpty() -> IconButton(onClick = { vm.onQuery("") }) { Icon(Icons.Rounded.Close, null, tint = TextDim) }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0x26FFFFFF), unfocusedContainerColor = Color(0x1AFFFFFF),
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Amber,
                ),
            )
            Spacer(Modifier.height(14.dp))
            AnimatedContent(s.query.trim().length >= 2, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "mode") { searching ->
                if (searching) {
                    Results(s, saved, onAdd = { p ->
                        vm.add(p)
                        focusManager.clearFocus()
                        vm.onQuery("")
                        onPick(p.id)
                    })
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                        .windowInsetsPadding(WindowInsets.navigationBars)) {
                        CurrentRow(
                            on = useLocation,
                            onToggle = onToggleLocation,
                            onClick = { if (useLocation) onPick(Place.CURRENT) },
                            place = current,
                            vm = vm, units = units,
                        )
                        Spacer(Modifier.height(RowGap))
                        SavedList(saved, vm, units, onPick, onRemoved = { p, undo ->
                            scope.launch {
                                snack.currentSnackbarData?.dismiss()
                                val r = snack.showSnackbar(
                                    context.getString(R.string.city_removed, p.name), context.getString(R.string.undo),
                                    duration = SnackbarDuration.Short,
                                )
                                if (r == SnackbarResult.ActionPerformed) undo()
                            }
                        })
                        if (saved.size > 1) {
                            Text(stringResource(R.string.reorder_hint), style = MaterialTheme.typography.bodySmall, color = TextFaint,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Composable
private fun Results(s: CitiesViewModel.Search, saved: List<Place>, onAdd: (Place) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        when {
            s.failed -> Text(stringResource(R.string.search_error), color = TextDim, modifier = Modifier.padding(8.dp))
            !s.busy && s.results.isEmpty() -> Text(stringResource(R.string.no_results), color = TextDim, modifier = Modifier.padding(8.dp))
        }
        s.results.forEach { p ->
            val added = saved.any { it.id == p.id }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onAdd(p) }.padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    if (p.region.isNotBlank()) Text(p.region, style = MaterialTheme.typography.bodySmall, color = TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (added) {
                    Icon(Icons.Rounded.Check, null, tint = Amber, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.city_added), style = MaterialTheme.typography.labelMedium, color = Amber)
                } else {
                    Icon(Icons.Rounded.Add, stringResource(R.string.add_city), tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun CurrentRow(on: Boolean, onToggle: (Boolean) -> Unit, onClick: () -> Unit, place: Place?, vm: CityActions, units: Units) {
    val f = remember(place) { place?.let { vm.weather(it) } }
    Row(
        Modifier.fillMaxWidth().height(RowH).glass(RowShape).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.LocationOn, null, tint = Amber, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.current_location), style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(
                if (on && place != null && place.name.isNotBlank()) place.name else stringResource(R.string.current_location_sub),
                style = MaterialTheme.typography.bodySmall, color = TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (on && f != null) {
            Text(units.temp(f.current.temperature), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Spacer(Modifier.width(12.dp))
        }
        Switch(on, onToggle, colors = SwitchDefaults.colors(checkedTrackColor = Amber, checkedThumbColor = Color(0xFF1C1E24)))
    }
}

/** Saved cities: swipe to remove, long-press the handle and drag to reorder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedList(saved: List<Place>, vm: CityActions, units: Units, onPick: (String) -> Unit, onRemoved: (Place, () -> Unit) -> Unit) {
    val stepPx = with(LocalDensity.current) { (RowH + RowGap).toPx() }
    // Local order while dragging; committed to the repository on release.
    var order by remember(saved) { mutableStateOf(saved) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    Column(verticalArrangement = Arrangement.spacedBy(RowGap)) {
        order.forEach { p ->
            key(p.id) {
                val dragging = dragId == p.id
                val lift by animateDpAsState(if (dragging) 8.dp else 0.dp, label = "lift")
                val scale by animateFloatAsState(if (dragging) 1.03f else 1f, label = "scale")
                val dismiss = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                    if (v != SwipeToDismissBoxValue.Settled) {
                        onRemoved(p, vm.remove(p))
                        true
                    } else false
                })
                SwipeToDismissBox(
                    dismiss,
                    modifier = Modifier.zIndex(if (dragging) 1f else 0f).graphicsLayer {
                        translationY = if (dragging) dragDy else 0f
                        scaleX = scale; scaleY = scale
                        shadowElevation = lift.toPx()
                        shape = RowShape
                        clip = false
                    },
                    backgroundContent = {
                        // Only while swiping: the glass rows are translucent.
                        if (dismiss.dismissDirection != SwipeToDismissBoxValue.Settled) Row(
                            Modifier.fillMaxSize().clip(RowShape).background(Color(0xCCD9534F)).padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (dismiss.dismissDirection == SwipeToDismissBoxValue.EndToStart) Arrangement.End else Arrangement.Start,
                        ) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = Color.White) }
                    },
                ) {
                    CityRow(p, vm, units, onClick = { onPick(p.id) }, handle = Modifier.pointerInput(p.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragId = p.id; dragDy = 0f },
                            onDrag = { change, amount ->
                                change.consume()
                                dragDy += amount.y
                                val i = order.indexOfFirst { it.id == p.id }
                                // Swap with the neighbour once past half a row.
                                if (dragDy > stepPx / 2 && i < order.lastIndex) {
                                    order = order.toMutableList().apply { add(i + 1, removeAt(i)) }
                                    dragDy -= stepPx
                                } else if (dragDy < -stepPx / 2 && i > 0) {
                                    order = order.toMutableList().apply { add(i - 1, removeAt(i)) }
                                    dragDy += stepPx
                                }
                            },
                            onDragEnd = { dragId = null; dragDy = 0f; if (order != saved) vm.reorder(order) },
                            onDragCancel = { dragId = null; dragDy = 0f; order = saved },
                        )
                    })
                }
            }
        }
    }
}

@Composable
private fun CityRow(p: Place, vm: CityActions, units: Units, onClick: () -> Unit, handle: Modifier) {
    val f = remember(p.id) { vm.weather(p) }
    Row(
        Modifier.fillMaxWidth().height(RowH).glass(RowShape).background(Color(0x14000000)).clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = f?.let { stringResource(Wmo.label(it.current.code)) } ?: p.region
            Text(sub, style = MaterialTheme.typography.bodySmall, color = TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (f != null) {
            WeatherIcon(f.current.code, f.current.isDay, 30.dp)
            Spacer(Modifier.width(10.dp))
            Text(units.temp(f.current.temperature), style = MaterialTheme.typography.headlineSmall, color = Color.White)
        }
        Box(handle.size(48.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size(20.dp, 14.dp)) {
                for (k in 0..2) {
                    val y = size.height * k / 2f
                    drawLine(TextDim, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y),
                        2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
    }
}
