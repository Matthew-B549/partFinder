package com.partfinder.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.partfinder.app.domain.model.BomProject
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.LifecycleStatus

@Composable
fun ComponentThumbnail(
    imageUrl: String?,
    contentDescription: String,
    size: Dp = 56.dp,
    expandable: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val cleanUrl = imageUrl?.trim()?.takeIf { it.isNotBlank() }?.let { url ->
        if (url.startsWith("//")) "https:$url" else url
    }
    var showEnlarged by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .size(size)
            .then(
                if (expandable && cleanUrl != null) {
                    Modifier.clickable { showEnlarged = true }
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(10.dp),
        color = if (cleanUrl != null) Color.White else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        if (cleanUrl == null) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.Default.Memory,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(size * 0.48f),
                )
            }
        } else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(cleanUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .padding(4.dp),
                loading = {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            tint = Color.LightGray,
                            modifier = Modifier.size(size * 0.42f),
                        )
                    }
                },
                error = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = contentDescription,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(size * 0.48f),
                        )
                    }
                },
            )
        }
    }

    if (showEnlarged && cleanUrl != null) {
        EnlargedImageDialog(
            imageUrl = cleanUrl,
            title = contentDescription,
            onDismiss = { showEnlarged = false },
        )
    }
}

@Composable
private fun EnlargedImageDialog(
    imageUrl: String,
    title: String,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.88f))
                .clickable(onClick = onDismiss)
                .padding(20.dp),
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close photo",
                        tint = Color.White,
                    )
                }
            }

            // Zoomable photo container (supports double-tap-and-drag one-handed zoom, pinch zoom, pan, and double-tap toggle)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .pointerInput(Unit) {
                        var lastTapTimeMs = 0L
                        var lastTapPos = Offset.Zero

                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val now = System.currentTimeMillis()
                            val isSecondTap =
                                (now - lastTapTimeMs) <= viewConfiguration.doubleTapTimeoutMillis &&
                                    (firstDown.position - lastTapPos).getDistance() <= viewConfiguration.touchSlop * 5f

                            if (isSecondTap) {
                                // Double-tap-and-drag (one-handed zoom): hold second tap and drag down/up to zoom
                                var dragged = false
                                var prevY = firstDown.position.y
                                var totalDragY = 0f

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == firstDown.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val dy = change.position.y - prevY
                                    prevY = change.position.y
                                    totalDragY += dy

                                    if (!dragged && abs(totalDragY) > viewConfiguration.touchSlop) {
                                        dragged = true
                                    }
                                    if (dragged) {
                                        val zoomFactor = (1f + dy / 240f).coerceIn(0.85f, 1.15f)
                                        val nextScale = (scale * zoomFactor).coerceIn(1f, 5f)
                                        scale = nextScale
                                        if (nextScale <= 1.01f) {
                                            offset = Offset.Zero
                                        }
                                        change.consume()
                                    }
                                }

                                if (!dragged) {
                                    // Plain double-tap: toggle between 1x and 2.5x
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                                lastTapTimeMs = 0L
                            } else {
                                // Normal touch: pinch-to-zoom, pan when zoomed, or record single tap
                                var moved = false
                                val downTime = now
                                val downPos = firstDown.position

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedChanges = event.changes.filter { it.pressed }
                                    if (pressedChanges.isEmpty()) break

                                    if (pressedChanges.size >= 2) {
                                        moved = true
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                        scale = nextScale
                                        offset = if (nextScale > 1f) offset + pan else Offset.Zero
                                        pressedChanges.forEach { if (it.positionChanged()) it.consume() }
                                    } else {
                                        val single = pressedChanges.first()
                                        val pan = event.calculatePan()
                                        if ((single.position - downPos).getDistance() > viewConfiguration.touchSlop) {
                                            moved = true
                                        }
                                        if (moved && scale > 1f) {
                                            offset += pan
                                            single.consume()
                                        }
                                    }
                                }

                                if (!moved && (System.currentTimeMillis() - downTime) < viewConfiguration.longPressTimeoutMillis) {
                                    lastTapTimeMs = System.currentTimeMillis()
                                    lastTapPos = downPos
                                }
                            }
                        }
                    },
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
            ) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(imageUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        ),
                    loading = {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator()
                        }
                    },
                )
            }

            Text(
                text = "Double-tap & drag, or pinch to zoom • Tap outside to close",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            )
        }
    }
}

@Composable
fun FootprintBadge(footprint: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = footprint,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun LifecycleBadge(status: LifecycleStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        LifecycleStatus.ACTIVE -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        LifecycleStatus.NRND -> Color(0xFFFFF3CD) to Color(0xFF664D03)
        LifecycleStatus.OBSOLETE -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        LifecycleStatus.PRELIMINARY, LifecycleStatus.UNKNOWN ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg,
    ) {
        Text(
            text = status.displayName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToBomDialog(
    component: Component,
    projects: List<BomProject>,
    onDismiss: () -> Unit,
    onAddToExistingProject: (projectId: Long, quantity: Int, designator: String) -> Unit,
    onCreateProjectAndAdd: (projectName: String, quantity: Int, designator: String) -> Unit,
) {
    var selectedProjectId by remember(projects) { mutableStateOf(projects.firstOrNull()?.id) }
    var createNewMode by remember(projects) { mutableStateOf(projects.isEmpty()) }
    var newProjectName by remember { mutableStateOf("") }
    var quantityText by remember { mutableStateOf("10") }
    var designator by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }

    val selectedProjectName = projects.firstOrNull { it.id == selectedProjectId }?.name ?: "Select project"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to BOM") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${component.mpn} (${component.packageFootprint})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )

                if (projects.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { createNewMode = false }) {
                            Text(
                                text = "Existing Project",
                                fontWeight = if (!createNewMode) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                        TextButton(onClick = { createNewMode = true }) {
                            Text(
                                text = "+ New Project",
                                fontWeight = if (createNewMode) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }

                if (createNewMode) {
                    OutlinedTextField(
                        value = newProjectName,
                        onValueChange = { newProjectName = it },
                        label = { Text("Project Name") },
                        placeholder = { Text("e.g., Sensor Board Rev B") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded },
                    ) {
                        OutlinedTextField(
                            value = selectedProjectName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Project") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth(),
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                        ) {
                            projects.forEach { project ->
                                DropdownMenuItem(
                                    text = { Text("${project.name} (${project.items.size} parts)") },
                                    onClick = {
                                        selectedProjectId = project.id
                                        expanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { input -> quantityText = input.filter { it.isDigit() } },
                    label = { Text("Target Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = designator,
                    onValueChange = { designator = it },
                    label = { Text("Designator (optional)") },
                    placeholder = { Text("e.g., R1-R4, U2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            val qty = quantityText.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val canConfirm = if (createNewMode) newProjectName.isNotBlank() else selectedProjectId != null
            TextButton(
                enabled = canConfirm,
                onClick = {
                    if (createNewMode) {
                        onCreateProjectAndAdd(newProjectName.trim(), qty, designator.trim())
                    } else {
                        selectedProjectId?.let { onAddToExistingProject(it, qty, designator.trim()) }
                    }
                    onDismiss()
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
