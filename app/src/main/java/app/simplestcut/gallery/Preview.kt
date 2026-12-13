package app.simplestcut.gallery

import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** So lange müssen Finger und Liste ruhen, bis die Vorschau startet (beim normalen Scrollen passiert so nichts). */
private const val PREVIEW_DELAY_MS = 700L

/**
 * Bewegte Vorschau in der Galerie: Es läuft höchstens ein Video, und zwar das zuletzt berührte, sobald der Finger weg
 * ist und die Liste stillsteht. Ist es dann nicht mehr zu sehen (Schwung), läuft nichts.
 */
class PreviewState(private val grid: LazyGridState) {
    private var touched by mutableStateOf<Uri?>(null)
    private var fingerDown by mutableStateOf(false)

    /** Dieses Video spielt gerade in seiner Kachel. */
    var playing by mutableStateOf<Uri?>(null)
        private set

    /** Merkt sich die Kachel unter dem Finger. Beobachtet nur, Scrollen und Antippen laufen unverändert weiter. */
    fun Modifier.observeTouch(): Modifier = pointerInput(this@PreviewState) {
        awaitEachGesture {
            touched = itemAt(awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position)
            fingerDown = true
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.firstOrNull { it.pressed }?.let { c -> itemAt(c.position)?.let { touched = it } }
                } while (event.changes.any { it.pressed })
            } finally {
                fingerDown = false
            }
        }
    }

    suspend fun run() {
        snapshotFlow { Triple(touched, fingerDown, grid.isScrollInProgress) }.collectLatest { (uri, down, scrolling) ->
            if (scrolling || uri != playing) playing = null
            if (uri == null || down || scrolling || playing == uri) return@collectLatest
            delay(PREVIEW_DELAY_MS)
            if (mostlyVisible(uri)) playing = uri
        }
    }

    fun stop() {
        touched = null
        playing = null
    }

    private fun itemAt(p: Offset): Uri? = grid.layoutInfo.visibleItemsInfo.firstOrNull {
        p.y >= it.offset.y && p.y < it.offset.y + it.size.height && p.x >= it.offset.x && p.x < it.offset.x + it.size.width
    }?.key as? Uri

    private fun mostlyVisible(uri: Uri): Boolean {
        val info = grid.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == uri } ?: return false
        val top = maxOf(item.offset.y, info.viewportStartOffset)
        val bottom = minOf(item.offset.y + item.size.height, info.viewportEndOffset)
        return bottom - top >= item.size.height / 2
    }
}

@Composable
fun rememberPreviewState(grid: LazyGridState, enabled: Boolean): PreviewState {
    val state = remember(grid) { PreviewState(grid) }
    LaunchedEffect(state, enabled) { if (enabled) state.run() else state.stop() }
    // App verlassen: Player freigeben.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { state.stop() }
    return state
}

/** Spielt [uri] stumm in Endlosschleife und füllt die Kachel. Bis zum ersten Bild bleibt das Vorschaubild darunter sichtbar. */
@OptIn(UnstableApi::class)
@Composable
fun VideoPreview(uri: Uri, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var ready by remember(uri) { mutableStateOf(false) }
    var aspect by remember(uri) { mutableFloatStateOf(1f) }
    val player = remember(uri) {
        ExoPlayer.Builder(context)
            // Kleiner Puffer reicht für die Vorschau und startet schneller.
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(1_000, 3_000, 250, 500).build())
            .build()
            .apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(size: VideoSize) {
                        if (size.width > 0 && size.height > 0) aspect = size.width * size.pixelWidthHeightRatio / size.height
                    }

                    override fun onRenderedFirstFrame() {
                        ready = true
                    }
                })
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(uri))
                playWhenReady = true
                prepare()
            }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val side = maxWidth
        AndroidView(
            factory = { TextureView(it) },
            update = { player.setVideoTextureView(it) },
            modifier = Modifier
                .requiredSize(
                    width = if (aspect > 1f) side * aspect else side,
                    height = if (aspect > 1f) side else side / aspect,
                )
                .alpha(if (ready) 1f else 0f),
        )
    }
}
