package com.example.swipeclean

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private val KeepGreen = Color(0xFF2ECC71)
private val DeleteRed = Color(0xFFE74C3C)

// ───────────────────────── Permission ─────────────────────────

@Composable
fun PermissionScreen(onGrant: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("SwipeClean", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.size(12.dp))
        Text(
            "Swipe left to delete, right to keep.\nTo show your photos and videos, the app needs access to them.",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(24.dp))
        Button(onClick = onGrant) { Text("Grant access") }
        TextButton(onClick = onOpenSettings) { Text("Open app settings") }
    }
}

// ───────────────────────── Swipe screen ─────────────────────────

@Composable
fun SwipeScreen(
    state: UiState,
    onKeep: () -> Unit,
    onDelete: () -> Unit,
    onUndo: () -> Unit,
    onReview: () -> Unit,
) {
    val context = LocalContext.current
    // Set by the bottom buttons so the card animates off-screen just like a real swipe.
    // true = delete, false = keep.
    var forced by remember { mutableStateOf<Boolean?>(null) }
    val total = state.queue.size

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (total == 0) "Nothing to review" else "${minOf(state.index + 1, total)} / $total",
                style = MaterialTheme.typography.titleMedium,
            )
            FilledTonalButton(onClick = onReview, enabled = state.trash.isNotEmpty()) {
                Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("${state.trash.size} · ${Formatter.formatShortFileSize(context, state.trashBytes)}")
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val current = state.current
            if (current == null) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("All caught up 🎉", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.size(8.dp))
                    if (state.trash.isNotEmpty()) {
                        Button(onClick = onReview) { Text("Review ${state.trash.size} items to delete") }
                    }
                }
            } else {
                state.next?.let { MediaCardContent(it, playable = false, modifier = Modifier.scale(0.94f)) }
                key(current.id) {
                    SwipeableCard(
                        file = current,
                        forced = forced,
                        onSwiped = { delete ->
                            forced = null
                            if (delete) onDelete() else onKeep()
                        },
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val busy = forced != null || state.current == null
            FilledIconButton(
                onClick = { forced = true },
                enabled = !busy,
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = DeleteRed),
            ) { Icon(Icons.Default.Close, "Delete", Modifier.size(32.dp)) }

            OutlinedIconButton(
                onClick = onUndo,
                enabled = forced == null && (state.index > 0),
                modifier = Modifier.size(48.dp),
            ) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo") }

            FilledIconButton(
                onClick = { forced = false },
                enabled = !busy,
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = KeepGreen),
            ) { Icon(Icons.Default.Check, "Keep", Modifier.size(32.dp)) }
        }
    }
}

@Composable
private fun SwipeableCard(file: MediaFile, forced: Boolean?, onSwiped: (delete: Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val screenWidthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val threshold = screenWidthPx * 0.28f

    suspend fun fling(delete: Boolean) {
        offsetX.animateTo(if (delete) -screenWidthPx * 1.4f else screenWidthPx * 1.4f, tween(220))
        onSwiped(delete)
    }

    LaunchedEffect(forced) { forced?.let { fling(it) } }

    val progress = (offsetX.value / threshold).coerceIn(-1f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .offset { IntOffset(offsetX.value.roundToInt(), 0) }
            .graphicsLayer { rotationZ = offsetX.value / 60f }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            when {
                                offsetX.value < -threshold -> fling(true)
                                offsetX.value > threshold -> fling(false)
                                else -> offsetX.animateTo(0f, spring())
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offsetX.animateTo(0f, spring()) } },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        scope.launch { offsetX.snapTo(offsetX.value + dx) }
                    },
                )
            }
    ) {
        MediaCardContent(file, playable = true)
        if (progress > 0f) StampLabel("KEEP", KeepGreen, progress, Alignment.TopStart)
        if (progress < 0f) StampLabel("DELETE", DeleteRed, -progress, Alignment.TopEnd)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.StampLabel(
    text: String,
    color: Color,
    alpha: Float,
    align: Alignment,
) {
    Text(
        text,
        color = color,
        fontSize = 34.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
            .align(align)
            .padding(28.dp)
            .alpha(alpha)
            .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

// ───────────────────────── Card content ─────────────────────────

@Composable
private fun MediaCardContent(file: MediaFile, playable: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var playing by remember(file.id) { mutableStateOf(false) }

    Card(modifier.fillMaxSize().padding(8.dp), shape = RoundedCornerShape(24.dp)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (playing) {
                VideoPlayer(file.uri, Modifier.fillMaxSize())
                IconButton(onClick = { playing = false }, Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Default.Close, "Stop video", tint = Color.White)
                }
            } else {
                AsyncImage(
                    model = file.uri,
                    contentDescription = file.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (file.isVideo && playable) Modifier.clickable { playing = true } else Modifier),
                )
                if (file.isVideo) {
                    Icon(
                        Icons.Default.PlayCircle,
                        contentDescription = "Play",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.align(Alignment.Center).size(72.dp),
                    )
                }
            }

            // Info bar
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                    .padding(16.dp)
            ) {
                Text(file.name, color = Color.White, maxLines = 1, fontWeight = FontWeight.SemiBold)
                val bits = buildList {
                    add(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.dateMs)))
                    add(Formatter.formatShortFileSize(context, file.sizeBytes))
                    if (file.isVideo) add(formatDuration(file.durationMs))
                }
                Text(bits.joinToString(" · "), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun VideoPlayer(uri: Uri, modifier: Modifier) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
        modifier = modifier,
    )
}

private fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

// ───────────────────────── Review screen ─────────────────────────

@Composable
fun ReviewScreen(
    state: UiState,
    onBack: () -> Unit,
    onRestore: (MediaFile) -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Review deletions", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            "Tap the restore icon on anything you want to keep. Deleted items go to your gallery's trash and can be recovered for about 30 days.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(state.trash, key = { it.id }) { file ->
                Box(Modifier.aspectRatio(1f)) {
                    AsyncImage(
                        model = file.uri,
                        contentDescription = file.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().background(Color.DarkGray, RoundedCornerShape(10.dp)),
                    )
                    if (file.isVideo) {
                        Icon(
                            Icons.Default.PlayCircle, null, tint = Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).size(22.dp),
                        )
                    }
                    IconButton(
                        onClick = { onRestore(file) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .size(30.dp)
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                    ) { Icon(Icons.Default.Restore, "Keep this", tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
        }
        Button(
            onClick = onConfirmDelete,
            enabled = state.trash.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed),
        ) {
            Text("Move ${state.trash.size} items to trash (${Formatter.formatShortFileSize(context, state.trashBytes)})")
        }
    }
}
