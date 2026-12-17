package com.miiptv.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter

@Composable
fun App(state: AppState) {
    val ctx = LocalContext.current.applicationContext
    LaunchedEffect(state.reloadKey) {
        state.loading = true
        state.channels = Repository.load(ctx, forceRefresh = state.reloadKey > 0)
        state.loading = false
    }

    val gridState = rememberLazyGridState()
    val playing = state.playing
    BackHandler(enabled = playing != null) { state.stop() }

    Box(Modifier.fillMaxSize().background(Bg)) {
        if (playing == null) {
            CatalogScreen(state, gridState)
        } else {
            PlayerScreen(state, playing)
        }
    }
}

private fun filterChannels(s: AppState): List<Channel> {
    val q = normalize(s.query.trim())
    val cat = s.category
    var list: List<Channel> = when {
        cat == "fav" -> s.channels.filter { it.id in s.favs }
        cat == "recent" -> {
            val byId = s.channels.associateBy { it.id }
            s.recents.mapNotNull { byId[it] }
        }
        cat.startsWith("g:") -> {
            val g = cat.substring(2)
            s.channels.filter { c ->
                if (c.categories.isEmpty()) g == "otros" else g in c.categories
            }
        }
        else -> s.channels
    }
    if (q.isNotEmpty()) list = list.filter { q in it.searchKey }
    return list
}

private fun computeCats(list: List<Channel>): List<Pair<String, Int>> {
    val m = HashMap<String, Int>()
    for (c in list) {
        val gs = if (c.categories.isEmpty()) listOf("otros") else c.categories
        for (g in gs) m[g] = (m[g] ?: 0) + 1
    }
    return m.entries.sortedBy { groupLabel(it.key) }.map { it.key to it.value }
}

@Composable
fun CatalogScreen(state: AppState, gridState: LazyGridState) {
    val shown = remember(state.channels, state.query, state.category, state.favs, state.recents) {
        filterChannels(state)
    }
    val cats = remember(state.channels) { computeCats(state.channels) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mi IPTV", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(16.dp))
            OutlinedTextField(
                value = state.query,
                onValueChange = { state.query = it },
                singleLine = true,
                placeholder = { Text("Buscar canal…") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Text("${shown.size} canales", color = Muted, fontSize = 13.sp)
        }

        Spacer(Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip("Todos", state.category == "all") { state.category = "all" } }
            item { Chip("Favoritos (${state.favs.size})", state.category == "fav") { state.category = "fav" } }
            item { Chip("Recientes", state.category == "recent") { state.category = "recent" } }
            items(cats) { (g, n) ->
                Chip("${groupLabel(g)} ($n)", state.category == "g:$g") { state.category = "g:$g" }
            }
        }

        Spacer(Modifier.height(10.dp))

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Accent)
                    Spacer(Modifier.height(14.dp))
                    Text("Cargando canales…", color = Muted)
                }
            }

            state.channels.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No se pudieron cargar los canales.", color = TextMain)
                    Text("Revisa tu conexión a internet.", color = Muted)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { state.reloadKey += 1 }) { Text("Reintentar") }
                }
            }

            shown.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No hay canales en esta vista.", color = Muted)
            }

            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(170.dp),
                state = gridState,
                contentPadding = PaddingValues(bottom = 20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(shown, key = { it.id }) { ch ->
                    ChannelCard(
                        ch = ch,
                        fav = ch.id in state.favs,
                        onClick = { state.play(ch, shown) },
                        onLong = { state.toggleFav(ch) },
                        onStar = { state.toggleFav(ch) }
                    )
                }
            }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelCard(
    ch: Channel,
    fav: Boolean,
    onClick: () -> Unit,
    onLong: () -> Unit,
    onStar: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    var imgFailed by remember(ch.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)

    Box(
        Modifier
            .padding(5.dp)
            .fillMaxWidth()
            .height(112.dp)
            .clip(shape)
            .background(if (focused) Color.White else CardBg)
            .border(if (focused) 3.dp else 0.dp, Accent, shape)
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = onClick, onLongClick = onLong)
    ) {
        if (ch.logo.isNotEmpty() && !imgFailed) {
            AsyncImage(
                model = ch.logo,
                contentDescription = ch.name,
                contentScale = ContentScale.Fit,
                onState = { imgFailed = it is AsyncImagePainter.State.Error },
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 18.dp)
            )
        } else {
            Text(
                ch.name,
                color = Color(0xFF2A2F3D),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(12.dp)
            )
        }

        if (ch.badge.isNotEmpty()) {
            Text(
                ch.badge,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Accent)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }

        Text(
            if (fav) "★" else "☆",
            color = if (fav) Color(0xFFF5B301) else Color(0xFF8B92A6),
            fontSize = 20.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .focusProperties { canFocus = false }
                .clickable(onClick = onStar)
                .padding(4.dp)
        )
    }
}
