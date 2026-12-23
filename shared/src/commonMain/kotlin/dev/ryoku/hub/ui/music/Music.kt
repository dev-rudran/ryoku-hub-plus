package dev.ryoku.hub.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.foundation.text.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun DesktopMusic(s: HubState, a: Actions) {
    val d = s.desktop
    val m = s.music
    val list = rememberLazyListState()
    val available = d?.music == true
    val current = m.items.indexOfNow(m.now)
    var follow by remember { mutableStateOf(true) }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) follow = false }
    LaunchedEffect(m.now?.id, m.shelf, m.playlist?.id, m.search, m.queue) {
        follow = m.search == null
        if (!follow) list.scrollToItem(0)
    }
    LaunchedEffect(follow, current, m.now?.id, m.more, m.loading, m.error, m.items.size) {
        if (m.shouldLoadMoreForFollow(follow, current)) a.music(MusicEvent.More)
        else if (follow && current >= 0) list.animateScrollToItem(current)
    }
    val fold = rememberSaveable(saver = PlayerCollapse.Saver) { PlayerCollapse() }
    val scope = rememberCoroutineScope()
    val spec = tween<Float>(form.duration, easing = form.curve)
    val scrolling = remember(fold, form) { fold.connection(spec) }
    fun fold(target: Float) { scope.launch { fold.settle(target, spec) } }
    LaunchedEffect(m.playerError) { if (m.playerError != null) fold.settle(0f, spec) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(20.dp, 8.dp, 20.dp, 0.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { WorkspaceSwitch(Page.RyoTunes,a::open) }
                if (available) Glyph(Icons.AutoMirrored.Outlined.QueueMusic, "Up next") { a.music(MusicEvent.UpNext) }
            }
            Spacer(Modifier.height(10.dp))
            if (d != null) Row(Modifier.foldAway(fold) { fold.headerRange = it }.padding(top = 4.dp,bottom = 14.dp),verticalAlignment = Alignment.CenterVertically) {
                Icon(icons.Computer,null,Modifier.size(18.dp),tint = colors.onSurfaceVariant)
                Text("Plays on ${d.name}", Modifier.padding(start = 8.dp),style = type.titleMedium,
                    maxLines = 1,overflow = TextOverflow.Ellipsis)
            }
            if (d == null || !available) {
                MusicAccess(s, a)
            } else {
                val failure = m.playerError
                when {
                    m.now != null -> {
                        val album = m.now.art.ifEmpty { m.items.firstOrNull(m.now::matches)?.art.orEmpty() }
                        key(s.selected?.id) { PlayingField(m, m.now.copy(art = album), d.controls, a, d.locked, fold) { fold(0f) } }
                    }
                    failure != null -> OfflinePlayer(d, failure, a)
                    else -> IdlePlayer(d, m.loading)
                }
                if (!d.controls) Text("To control playback, turn on Desktop controls in Super + K → Phone.",
                    Modifier.padding(top = 10.dp), color = colors.onSurfaceVariant, style = type.bodyMedium)
                if (m.playerError == null || m.error == null || m.items.isNotEmpty()) {
                    if (!m.queue && m.playlist == null) MusicSearch(m.search, d.name, { fold(1f) }) { a.music(MusicEvent.Search(it)) }
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        if (!m.nested) {
                            val visible = Shelf.entries.filterNot { d.locked && it == Shelf.Downloads }
                            Sections(visible.map { it.name },visible.indexOf(m.shelf).coerceAtLeast(0)) { index ->
                                a.music(MusicEvent.Browse(visible[index]))
                            }
                        } else Row(verticalAlignment = Alignment.CenterVertically) {
                            Glyph(Icons.AutoMirrored.Outlined.ArrowBack, "Back to library") { a.music(MusicEvent.Back) }
                            Text(m.playlist?.title ?: if (m.queue) "Up next" else "Results",
                                Modifier.weight(1f).padding(start = 12.dp).semantics { heading() },
                                style = type.titleLarge, overflow = TextOverflow.Ellipsis, maxLines = 2)
                        }
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth().nestedScroll(scrolling), state = list,
                        contentPadding = PaddingValues(bottom = 28.dp)) {
                        itemsIndexed(m.items, key = { i, item -> "${m.shelf}/${m.playlist?.id}/${m.search}/${m.queue}/$i/${item.id}" }) { i, item ->
                            val current = m.now?.matches(item) == true
                            val pending = (m.pending as? MusicEvent.Choose)?.item == item
                            MusicRow(item, m.media, current, pending, item.playlist || (d.controls && m.pending == null),
                                Modifier.animateItem(), i == 0, i == m.items.lastIndex && !m.more,
                                m.downloads[item.youtubeId],
                                if (d.controls && item.youtubeId.isNotEmpty() && !m.queue)
                                    ({ action -> a.music(MusicEvent.Act(item, action)) }) else null) {
                                a.music(MusicEvent.Choose(item))
                                follow = true
                            }
                        }
                        // The list holds its place by key, so a loading row must not become the row after the songs.
                        item(if (m.items.isEmpty()) "status" else "footer") {
                            when {
                                m.loading -> Row(Modifier.fillMaxWidth().padding(vertical = 25.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text(if (m.search != null) "Searching…" else "Loading ${m.playlist?.title ?: if (m.queue) "queue" else m.shelf.name}…", Modifier.padding(start = 12.dp),
                                        maxLines = 1, style = type.bodyMedium, overflow = TextOverflow.Ellipsis)
                                }
                                m.error != null -> Column {
                                    Text(m.error, Modifier.padding(vertical = 12.dp), style = type.bodyMedium)
                                    Action("Retry", icons.Refresh, filled = false) {
                                        a.music(if (m.more) MusicEvent.More else MusicEvent.Refresh)
                                    }
                                }
                                m.more -> LaunchedEffect(m.items.size) { a.music(MusicEvent.More) }
                                m.items.isEmpty() && m.playerError == null -> EmptyShelf(m)
                            }
                        }
                    }
                }
            }
        }
        (m.controlError ?: m.message)?.let { message ->
            LaunchedEffect(message) { delay(4000); a.music(MusicEvent.DismissError) }
            Snackbar(Modifier.align(Alignment.BottomCenter).padding(16.dp), shape = form.panel,
                dismissAction = { IconButton({ a.music(MusicEvent.DismissError) }) { Icon(icons.Close, "Dismiss") } }) {
                Text(message)
            }
        }
    }
}

@Composable
private fun EmptyShelf(m: MusicState) {
    val (glyph, label) = when {
        m.search != null -> icons.SearchOff to "No songs found"
        m.queue -> Icons.AutoMirrored.Outlined.QueueMusic to "Nothing is queued"
        m.playlist != null -> Icons.AutoMirrored.Outlined.QueueMusic to "This playlist is empty"
        m.shelf == Shelf.Liked -> icons.FavoriteBorder to "No liked songs yet"
        m.shelf == Shelf.Downloads -> icons.Download to "No downloads on this computer"
        else -> Icons.AutoMirrored.Outlined.QueueMusic to "No playlists yet"
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(glyph, null, Modifier.size(32.dp), tint = colors.onSurfaceVariant)
        Text(label, Modifier.padding(top = 8.dp), style = type.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MusicAccess(s: HubState, a: Actions) {
    val unpaired = s.selected == null
    val disabled = s.desktop != null
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        RecordSleeve(Modifier.fillMaxWidth().height(212.dp))
        Text(when {
            unpaired -> "Control music on your PC"
            disabled -> "Share your music library"
            else -> "Waiting for ${s.selected?.name}"
        }, Modifier.padding(top = 22.dp), style = type.headlineSmall, textAlign = TextAlign.Center)
        Text(when {
            unpaired -> "Pair a computer to control RyoTunes and browse its library."
            disabled -> "On ${s.desktop?.name}, press Super+K, open Phone and turn on RyoTunes library."
            else -> s.offlineReason ?: "Looking for your computer on LAN or Tailscale…"
        }, Modifier.padding(top = 8.dp, bottom = 22.dp), style = type.bodyLarge, color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center)
        when {
            unpaired -> Action("Pair a computer", icons.QrCodeScanner) { a.open(Page.Pair) }
            !disabled && s.offlineReason != null -> Action("Try again", icons.Refresh) { a.refresh() }
        }
    }
}

@Composable
private fun IdlePlayer(d: Desktop, loading: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        RecordSleeve(Modifier.size(108.dp, 92.dp))
        Text(if (loading) "Opening RyoTunes…" else if (d.controls) "Choose a song to play on ${d.name}."
            else "Your music library", style = type.titleLarge)
    }
}

@Composable
private fun OfflinePlayer(d: Desktop, message: String, a: Actions) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        RecordSleeve(Modifier.fillMaxWidth().height(160.dp))
        Text(message, Modifier.padding(vertical = 14.dp), style = type.bodyLarge, textAlign = TextAlign.Center)
        if (d.canLaunchTunes && d.controls) {
            Action("Open RyoTunes on ${d.name}", Icons.AutoMirrored.Outlined.OpenInNew) { a.control("openTunes") }
        } else Action("Try again", icons.Refresh, filled = false) { a.music(MusicEvent.Refresh) }
    }
}

@Composable
private fun MusicSearch(active: String?, computer: String, focused: () -> Unit, submit: (String) -> Unit) {
    var query by remember(active) { mutableStateOf(active.orEmpty()) }
    val focus = LocalFocusManager.current
    OutlinedTextField(query, { query = it.take(200) }, Modifier.fillMaxWidth().padding(top = 12.dp)
        .onFocusChanged { if (it.isFocused) focused() },
        singleLine = true, shape = form.action,
        placeholder = { Text("Search songs to play on $computer", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(icons.Search, null) },
        trailingIcon = if (query.isEmpty()) null else ({ IconButton({ query = "" }) { Icon(icons.Close, "Clear search") } }),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            if (query.isNotBlank()) {
                focus.clearFocus()
                submit(query.trim())
            }
        }))
}
