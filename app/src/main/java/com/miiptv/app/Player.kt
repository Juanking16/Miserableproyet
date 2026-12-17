package com.miiptv.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.channels.Channel as EventChannel

private const val CONNECT_TIMEOUT_MS = 20_000L

private fun mediaSourceFor(st: StreamInfo): MediaSource {
    val http = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(15_000)
        .setUserAgent(
            if (st.userAgent.isNotEmpty()) st.userAgent else "Mozilla/5.0 (Linux; Android 11) MiIPTV"
        )
    if (st.referrer.isNotEmpty()) {
        http.setDefaultRequestProperties(mapOf("Referer" to st.referrer))
    }
    return DefaultMediaSourceFactory(http).createMediaSource(MediaItem.fromUri(st.url))
}

private fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
private fun HideSystemBars() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
fun PlayerScreen(state: AppState, channel: Channel) {
    val context = LocalContext.current
    val exo = remember { ExoPlayer.Builder(context).build() }
    val events = remember { EventChannel<Boolean>(EventChannel.UNLIMITED) }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) events.trySend(true)
            }

            override fun onPlayerError(error: PlaybackException) {
                events.trySend(false)
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }
    HideSystemBars()

    val ordered = remember(channel.id, state.quality) { orderStreams(channel, state.quality) }
    var streamIndex by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var overlay by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }

    // Reproduce el canal; si una señal falla o tarda, pasa a la siguiente.
    LaunchedEffect(channel.id, state.quality) {
        failed = false
        ready = false
        streamIndex = 0

        val cap = state.quality.toIntOrNull()
        val base = exo.trackSelectionParameters.buildUpon()
        exo.trackSelectionParameters = if (cap == null) {
            base.clearVideoSizeConstraints().build()
        } else {
            base.setMaxVideoSize(cap * 16 / 9, cap).build()
        }

        var i = 0
        while (i < ordered.size) {
            streamIndex = i
            ready = false
            while (events.tryReceive().isSuccess) { /* descarta eventos viejos */ }
            exo.setMediaSource(mediaSourceFor(ordered[i]))
            exo.prepare()
            exo.playWhenReady = true

            val ok = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { events.receive() } ?: false
            if (ok) {
                ready = true
                // Vigila caídas durante la reproducción
                while (true) {
                    val ev = events.receive()
                    if (!ev) break
                }
                ready = false
            }
            i++
        }
        failed = true
        exo.stop()
    }

    LaunchedEffect(overlay, tick, failed) {
        if (overlay && !failed) {
            delay(4000)
            overlay = false
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }

    val status = when {
        failed -> "Sin señal"
        ready -> "En vivo"
        streamIndex == 0 -> "Conectando…"
        else -> "Cambiando de señal (${streamIndex + 1}/${ordered.size})…"
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures {
                    overlay = !overlay
                    tick++
                }
            }
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                overlay = true
                tick++
                when (ev.key) {
                    Key.DirectionLeft, Key.ChannelDown -> { state.step(-1); true }
                    Key.DirectionRight, Key.ChannelUp -> { state.step(1); true }
                    Key.DirectionUp -> { state.cycleQuality(1); true }
                    Key.DirectionDown -> { state.cycleQuality(-1); true }
                    Key.MediaPlayPause, Key.Spacebar -> { exo.playWhenReady = !exo.playWhenReady; true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> true
                    else -> false
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    this.player = exo
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!ready) ConnectingCard(channel, status)

        AnimatedVisibility(
            visible = overlay || failed || !ready,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            PlayerOverlay(state, channel, status, failed)
        }
    }
}

@Composable
private fun ConnectingCard(channel: Channel, status: String) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B0D12), Color(0xFF1A1F2C)))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(width = 220.dp, height = 130.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardBg),
                contentAlignment = Alignment.Center
            ) {
                if (channel.logo.isNotEmpty()) {
                    AsyncImage(
                        model = channel.logo,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(18.dp)
                    )
                } else {
                    Text(
                        channel.name.take(2).uppercase(),
                        color = Color(0xFF2A2F3D),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(channel.name, color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(status, color = Muted, fontSize = 15.sp)
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color = Accent) {
    Text(
        text,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    )
}

@Composable
private fun OverlayButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0x66FFFFFF), contentColor = Color.White),
        modifier = Modifier.focusProperties { canFocus = false }
    ) { Text(text) }
}

@Composable
private fun PlayerOverlay(state: AppState, channel: Channel, status: String, failed: Boolean) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                .padding(horizontal = 28.dp, vertical = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(channel.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                if (channel.badge.isNotEmpty()) Pill(channel.badge)
                if (channel.country.isNotEmpty()) Pill(channel.country, Color(0x55FFFFFF))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                status,
                color = if (failed) Color(0xFFFF8A8A) else Color(0xFFB8C4E0),
                fontSize = 16.sp
            )
            if (failed) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Este canal no responde ahora. Cambia de canal con ◀ ▶.",
                    color = Color.White,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Start
                )
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000))))
                .padding(horizontal = 28.dp, vertical = 20.dp)
        ) {
            Text(
                "◀ ▶ cambiar canal     ▲ ▼ calidad: ${qualityLabel(state.quality)}     Atrás: volver",
                color = Color(0xFFB8C4E0),
                fontSize = 14.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OverlayButton("← Canales") { state.stop() }
                OverlayButton("◀ Anterior") { state.step(-1) }
                OverlayButton("Siguiente ▶") { state.step(1) }
                OverlayButton(if (channel.id in state.favs) "★ Favorito" else "☆ Favorito") { state.toggleFav(channel) }
                OverlayButton("Calidad: ${qualityLabel(state.quality)}") { state.cycleQuality(1) }
            }
        }
    }
}
