package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.domain.model.PlacedSticker
import com.mewori.app.domain.model.StickerAsset
import com.mewori.app.domain.model.StickerCatalog
import com.mewori.app.domain.model.StickerPackId
import com.mewori.app.ui.theme.MeworiThemeTokens
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerPickerSheet(
    recentStickerIds: List<String> = emptyList(),
    onSelectSticker: (StickerAsset) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val isDarkTheme = MeworiThemeTokens.isDarkTheme
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var selectedPack by remember { mutableStateOf<StickerPackId?>(null) }
    var isDismissing by remember { mutableStateOf(false) }
    val packs = remember { StickerCatalog.availablePacks }
    val recentStickers = remember(recentStickerIds) {
        recentStickerIds.mapNotNull { StickerCatalog.findById(it) }.distinctBy { it.id }
    }
    val visibleStickers = remember(selectedPack) { StickerCatalog.stickersForPack(selectedPack) }

    val handlePickSticker: (StickerAsset) -> Unit = { asset ->
        if (!isDismissing) {
            isDismissing = true
            onSelectSticker(asset)
            scope.launch {
                sheetState.hide()
            }.invokeOnCompletion {
                onDismiss()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(id = R.string.sticker_picker_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )

            if (recentStickers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(id = R.string.sticker_recent_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.inkSecondary,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(
                            items = recentStickers,
                            key = { "recent_${it.id}" },
                        ) { asset ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = colors.paperElevated,
                                border = BorderStroke(1.dp, colors.paperLine),
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { handlePickSticker(asset) },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Image(
                                        painter = painterResource(id = asset.resolveDrawableRes(isDarkTheme)),
                                        contentDescription = stringResource(id = asset.labelRes),
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                item(key = "pack_all") {
                    FilterChip(
                        selected = selectedPack == null,
                        onClick = { selectedPack = null },
                        label = { Text(text = stringResource(id = R.string.sticker_pack_all)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.sakuraSoft,
                            selectedLabelColor = colors.sakuraDeep,
                        ),
                    )
                }
                items(packs, key = { it.name }) { pack ->
                    FilterChip(
                        selected = selectedPack == pack,
                        onClick = { selectedPack = pack },
                        label = { Text(text = stringResource(id = pack.labelRes)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.sakuraSoft,
                            selectedLabelColor = colors.sakuraDeep,
                        ),
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(
                    items = visibleStickers,
                    key = { it.id },
                ) { asset ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = colors.paperElevated,
                        border = BorderStroke(1.dp, colors.paperLine),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { handlePickSticker(asset) },
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Image(
                                painter = painterResource(id = asset.resolveDrawableRes(isDarkTheme)),
                                contentDescription = stringResource(id = asset.labelRes),
                                modifier = Modifier.size(58.dp),
                            )
                            Text(
                                text = stringResource(id = asset.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StickerCanvasLayer(
    stickers: List<PlacedSticker>,
    isEditable: Boolean,
    onStickerTransformed: (PlacedSticker) -> Unit,
    onDeleteSticker: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onSelectionChanged: (Boolean) -> Unit = {},
    externalSelectedStickerId: Long? = null,
    onSelectedStickerIdChange: ((Long?) -> Unit)? = null,
    showControlBarInline: Boolean = true,
) {
    if (stickers.isEmpty()) {
        LaunchedEffect(Unit) {
            onSelectionChanged(false)
            onSelectedStickerIdChange?.invoke(null)
        }
        return
    }

    var internalSelectedStickerId by remember { mutableStateOf<Long?>(null) }
    val selectedStickerId = if (onSelectedStickerIdChange != null) {
        externalSelectedStickerId
    } else {
        internalSelectedStickerId
    }
    fun setSelectedStickerId(id: Long?) {
        if (onSelectedStickerIdChange != null) {
            onSelectedStickerIdChange(id)
        } else {
            internalSelectedStickerId = id
        }
    }

    val hasActiveSelection = isEditable && stickers.any { it.id == selectedStickerId }
    LaunchedEffect(hasActiveSelection) {
        onSelectionChanged(hasActiveSelection)
    }
    val colors = MeworiThemeTokens.colors
    val isDarkTheme = MeworiThemeTokens.isDarkTheme

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (hasActiveSelection) {
                    Modifier.pointerInput(selectedStickerId) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var moved = false
                            var anyConsumed = down.isConsumed
                            val slop = viewConfiguration.touchSlop
                            var acc = Offset.Zero
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.any { it.isConsumed }) {
                                    anyConsumed = true
                                }
                                acc += event.calculatePan()
                                if (acc.getDistance() > slop) moved = true
                            } while (event.changes.any { it.pressed })
                            if (!moved && !down.isConsumed && !anyConsumed) {
                                setSelectedStickerId(null)
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        val density = LocalDensity.current
        val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val baseSizeDp = 88.dp
        val halfBasePx = with(density) { (baseSizeDp / 2).toPx() }

        stickers.forEach { placed ->
            val asset = StickerCatalog.findById(placed.stickerId) ?: return@forEach
            val isSelected = isEditable && selectedStickerId == placed.id

            var normX by remember(placed.id) { mutableFloatStateOf(placed.normalizedX) }
            var normY by remember(placed.id) { mutableFloatStateOf(placed.normalizedY) }
            var scale by remember(placed.id) { mutableFloatStateOf(placed.scale) }
            var rotation by remember(placed.id) { mutableFloatStateOf(placed.rotationDegrees) }
            var isInteracting by remember(placed.id) { mutableStateOf(false) }

            LaunchedEffect(placed.normalizedX, placed.normalizedY, placed.scale, placed.rotationDegrees) {
                if (!isInteracting) {
                    normX = placed.normalizedX
                    normY = placed.normalizedY
                    scale = placed.scale
                    rotation = placed.rotationDegrees
                }
            }

            val latestPlaced by rememberUpdatedState(placed)
            val latestSelectedId by rememberUpdatedState(selectedStickerId)
            val latestOnStickerTransformed by rememberUpdatedState(onStickerTransformed)

            val baseTranslationX = normX * containerW - halfBasePx
            val baseTranslationY = normY * containerH - halfBasePx

            Box(
                modifier = Modifier
                    .size(baseSizeDp)
                    .graphicsLayer {
                        translationX = baseTranslationX
                        translationY = baseTranslationY
                        scaleX = scale
                        scaleY = scale
                        rotationZ = rotation
                    }
                    .then(
                        if (isSelected) {
                            Modifier.border(
                                width = 1.5.dp,
                                color = colors.sakuraDeep,
                                shape = MaterialTheme.shapes.small,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (isEditable) {
                            Modifier.pointerInput(placed.id, containerW, containerH) {
                                val touchSlop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    isInteracting = true
                                    var hasTransformed = false
                                    var wasCanceled = false
                                    var accumulatedPan = Offset.Zero
                                    var lastEvent: androidx.compose.ui.input.pointer.PointerEvent? = null
                                    try {
                                        do {
                                            val event = awaitPointerEvent()
                                            lastEvent = event
                                            val canceled = event.changes.any { it.isConsumed }
                                            if (canceled) {
                                                wasCanceled = true
                                                break
                                            }

                                            val zoomChange = event.calculateZoom()
                                            val rotationChange = event.calculateRotation()
                                            val panChange = event.calculatePan()

                                            if (!hasTransformed) {
                                                accumulatedPan += panChange
                                                val passedSlop = (accumulatedPan.getDistance() * scale) > touchSlop ||
                                                    abs(zoomChange - 1f) > 0.01f ||
                                                    abs(rotationChange) > 0.5f ||
                                                    event.changes.count { it.pressed } > 1
                                                if (passedSlop) {
                                                    hasTransformed = true
                                                    setSelectedStickerId(placed.id)
                                                }
                                            }

                                            if (hasTransformed) {
                                                val rad = Math.toRadians(rotation.toDouble())
                                                val cosR = cos(rad).toFloat()
                                                val sinR = sin(rad).toFloat()
                                                val parentPanX = (panChange.x * cosR - panChange.y * sinR) * scale
                                                val parentPanY = (panChange.x * sinR + panChange.y * cosR) * scale
                                                normX = (normX + parentPanX / containerW).coerceIn(0.05f, 0.95f)
                                                normY = (normY + parentPanY / containerH).coerceIn(0.05f, 0.95f)
                                                scale = (scale * zoomChange).coerceIn(0.45f, 2.5f)
                                                rotation = normalizeAngle(rotation + rotationChange)

                                                event.changes.forEach { change ->
                                                    if (change.positionChanged()) {
                                                        change.consume()
                                                    }
                                                }
                                            }
                                        } while (event.changes.any { it.pressed })

                                        if (!hasTransformed && !wasCanceled && !down.isConsumed) {
                                            down.consume()
                                            lastEvent.changes.forEach { it.consume() }
                                            setSelectedStickerId(
                                                if (latestSelectedId == placed.id) null else placed.id,
                                            )
                                        }
                                    } finally {
                                        if (hasTransformed) {
                                            latestOnStickerTransformed(
                                                latestPlaced.copy(
                                                    normalizedX = normX,
                                                    normalizedY = normY,
                                                    scale = scale,
                                                    rotationDegrees = rotation,
                                                ),
                                            )
                                        }
                                        isInteracting = false
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = asset.resolveDrawableRes(isDarkTheme)),
                    contentDescription = stringResource(id = asset.labelRes),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .graphicsLayer {
                            scaleX = if (placed.flipX) -1f else 1f
                        },
                )

                if (isSelected) {
                    val inverseScale = (1f / scale.coerceAtLeast(0.45f)).coerceIn(0.4f, 2.25f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .graphicsLayer {
                                scaleX = inverseScale
                                scaleY = inverseScale
                            }
                            .size(34.dp)
                            .clickable {
                                setSelectedStickerId(null)
                                onDeleteSticker(placed.id)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.alarmCoral),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(id = R.string.cd_delete_sticker),
                                tint = colors.paperElevated,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        val activeSticker = if (isEditable) {
            stickers.firstOrNull { it.id == selectedStickerId }
        } else {
            null
        }

        if (showControlBarInline && activeSticker != null) {
            StickerControlBar(
                sticker = activeSticker,
                onUpdate = onStickerTransformed,
                onDelete = {
                    setSelectedStickerId(null)
                    onDeleteSticker(activeSticker.id)
                },
                onDone = { setSelectedStickerId(null) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickerControlBar(
    sticker: PlacedSticker,
    onUpdate: (PlacedSticker) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onPreview: ((PlacedSticker) -> Unit)? = null,
) {
    val colors = MeworiThemeTokens.colors
    var sliderScale by remember(sticker.id) { mutableFloatStateOf(sticker.scale.coerceIn(0.45f, 2.5f)) }
    var sliderRotation by remember(sticker.id) { mutableFloatStateOf(normalizeAngle(sticker.rotationDegrees)) }
    var isSlidingScale by remember(sticker.id) { mutableStateOf(false) }
    var isSlidingRotation by remember(sticker.id) { mutableStateOf(false) }
    var lastScaleUpdateMs by remember(sticker.id) { mutableLongStateOf(0L) }
    var lastRotationUpdateMs by remember(sticker.id) { mutableLongStateOf(0L) }
    var deletedOrReset by remember(sticker.id) { mutableStateOf(false) }
    val latestSticker by rememberUpdatedState(sticker)
    val latestOnUpdate by rememberUpdatedState(onUpdate)

    DisposableEffect(sticker.id) {
        onDispose {
            if (!deletedOrReset && (isSlidingScale || isSlidingRotation)) {
                latestOnUpdate(
                    latestSticker.copy(
                        scale = sliderScale,
                        rotationDegrees = sliderRotation,
                    ),
                )
            }
        }
    }

    LaunchedEffect(sticker.scale) {
        if (!isSlidingScale) {
            sliderScale = sticker.scale.coerceIn(0.45f, 2.5f)
        }
    }
    LaunchedEffect(sticker.rotationDegrees) {
        if (!isSlidingRotation) {
            sliderRotation = normalizeAngle(sticker.rotationDegrees)
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.paperElevated,
        border = BorderStroke(1.dp, colors.paperLine),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = {
                        onUpdate(
                            sticker.copy(
                                rotationDegrees = normalizeAngle(sticker.rotationDegrees - 15f),
                            ),
                        )
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.RotateLeft,
                        contentDescription = stringResource(id = R.string.cd_sticker_rotate_left),
                        tint = colors.inkPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = {
                        onUpdate(
                            sticker.copy(
                                rotationDegrees = normalizeAngle(sticker.rotationDegrees + 15f),
                            ),
                        )
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                        contentDescription = stringResource(id = R.string.cd_sticker_rotate_right),
                        tint = colors.inkPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (sticker.flipX) colors.sakuraSoft else colors.paperElevated,
                        )
                        .clickable { onUpdate(sticker.copy(flipX = !sticker.flipX)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flip,
                        contentDescription = stringResource(id = R.string.cd_sticker_flip),
                        tint = if (sticker.flipX) colors.sakuraDeep else colors.inkPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = {
                        onUpdate(
                            sticker.copy(
                                scale = 1.0f,
                                rotationDegrees = 0f,
                                flipX = false,
                            ),
                        )
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(id = R.string.cd_sticker_reset),
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = {
                        deletedOrReset = true
                        onDelete()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(id = R.string.cd_delete_sticker),
                        tint = colors.alarmCoral,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.sakuraDeep)
                        .clickable(onClick = onDone),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(id = R.string.action_ok),
                        tint = colors.paperElevated,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = {
                        onUpdate(sticker.copy(scale = (sticker.scale - 0.15f).coerceIn(0.45f, 2.5f)))
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = stringResource(id = R.string.cd_sticker_scale_down),
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Slider(
                    value = sliderScale,
                    onValueChange = { next ->
                        isSlidingScale = true
                        val clamped = next.coerceIn(0.45f, 2.5f)
                        sliderScale = clamped
                        if (onPreview != null) {
                            onPreview(sticker.copy(scale = clamped))
                        } else {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastScaleUpdateMs >= 80L) {
                                lastScaleUpdateMs = now
                                onUpdate(sticker.copy(scale = clamped))
                            }
                        }
                    },
                    onValueChangeFinished = {
                        isSlidingScale = false
                        onUpdate(sticker.copy(scale = sliderScale))
                    },
                    valueRange = 0.45f..2.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.sakuraDeep,
                        activeTrackColor = colors.sakuraDeep,
                        inactiveTrackColor = colors.paperLine,
                    ),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        onUpdate(sticker.copy(scale = (sticker.scale + 0.15f).coerceIn(0.45f, 2.5f)))
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(id = R.string.cd_sticker_scale_up),
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${sliderRotation.roundToInt()}°",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(start = 6.dp),
                )
                Slider(
                    value = sliderRotation,
                    onValueChange = { next ->
                        isSlidingRotation = true
                        val normalized = normalizeAngle(next)
                        sliderRotation = normalized
                        if (onPreview != null) {
                            onPreview(sticker.copy(rotationDegrees = normalized))
                        } else {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastRotationUpdateMs >= 80L) {
                                lastRotationUpdateMs = now
                                onUpdate(sticker.copy(rotationDegrees = normalized))
                            }
                        }
                    },
                    onValueChangeFinished = {
                        isSlidingRotation = false
                        onUpdate(sticker.copy(rotationDegrees = sliderRotation))
                    },
                    valueRange = -180f..180f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.sakuraDeep,
                        activeTrackColor = colors.sakuraPink,
                        inactiveTrackColor = colors.paperLine,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun normalizeAngle(angle: Float): Float {
    var result = angle % 360f
    if (result > 180f) result -= 360f
    if (result < -180f) result += 360f
    return result
}
