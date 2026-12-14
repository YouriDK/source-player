package com.source.player.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.source.player.data.db.entity.*
import com.source.player.data.preferences.LibraryLayout
import com.source.player.ui.components.StreamStatusBanner
import com.source.player.ui.components.openFoldersTab
import com.source.player.ui.components.openMusicFolderPicker
import com.source.player.ui.components.MetaText
import com.source.player.ui.components.CardRow
import com.source.player.ui.components.CoverBox
import com.source.player.ui.components.CoverMosaic
import com.source.player.ui.components.PillTab
import com.source.player.ui.components.SectionKicker
import com.source.player.ui.icons.AppIcons
import com.source.player.ui.navigation.Routes
import com.source.player.ui.theme.sourceColors
import com.source.player.ui.theme.sourceText
import com.source.player.ui.viewmodel.LibraryModeViewModel
import com.source.player.ui.viewmodel.LibraryTab
import com.source.player.ui.viewmodel.LibraryViewModel
import com.source.player.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
        navController: NavController,
        vm: LibraryViewModel = hiltViewModel(),
        playerVm: PlayerViewModel = hiltViewModel(),
        modeVm: LibraryModeViewModel = hiltViewModel(),
) {
    val modeStatus by modeVm.status.collectAsStateWithLifecycle()
    val songCount by vm.songCount.collectAsStateWithLifecycle()
    val scanProgress by vm.scanProgress.collectAsStateWithLifecycle()
    val indexingProgress by vm.indexingProgress.collectAsStateWithLifecycle()
    val permission = rememberAudioPermissionState(onGranted = { vm.scanLibrary() })
    // Nothing to list: the body shows a state with its action instead of the lists.
    // Stream never asks for the audio permission: the Freebox library needs none.
    val emptyState: LibraryEmptyState? =
            modeStatus.let { status ->
                when {
                    status == null -> LibraryEmptyState.Loading
                    status.needsMusicFolder -> LibraryEmptyState.ChooseMusicFolder
                    !status.isStream && !permission.granted -> LibraryEmptyState.AudioPermission
                    songCount < 0 -> LibraryEmptyState.Loading
                    songCount > 0 -> null
                    status.isStream ->
                            if (indexingProgress != null) LibraryEmptyState.Indexing
                            else LibraryEmptyState.NoStreamTracks
                    scanProgress != null -> LibraryEmptyState.Scanning
                    else -> LibraryEmptyState.NoLocalTracks
                }
            }
    val filteredSongs by vm.filteredSongs.collectAsStateWithLifecycle()
    val filteredAlbums by vm.filteredAlbums.collectAsStateWithLifecycle()
    val filteredArtists by vm.filteredArtists.collectAsStateWithLifecycle()
    val filteredPlaylists by vm.filteredPlaylists.collectAsStateWithLifecycle()
    val filteredGenres by vm.filteredGenres.collectAsStateWithLifecycle()

    val layouts by vm.layouts.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val selectedTab by vm.activeTab.collectAsStateWithLifecycle()
    val nowPlaying by playerVm.currentSong.collectAsStateWithLifecycle()
    // Mini player sits above the tab bar when a track is playing — the
    // floating search bar must stack above it, never be occluded.
    // Matches the "Library / w/ mini player" artboard and README §Screens/2.4.
    val miniPlayerVisible = nowPlaying != null

    var selectedSong by remember { mutableStateOf<SongEntity?>(null) }
    var flashLetter by remember { mutableStateOf<Char?>(null) }

    selectedSong?.let { song ->
        SongOptionsSheet(
                song = song,
                navController = navController,
                onDismiss = { selectedSong = null },
        )
    }

    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText

    val typing = query.isNotEmpty()
    // Kept as State objects (no `by`) so the animated values are read only
    // inside graphicsLayer blocks — never in composition — and the fade
    // animation doesn't recompose the screen every frame.
    val chromeAlpha =
            animateFloatAsState(
                    targetValue = if (typing) 0.35f else 1f,
                    animationSpec = tween(250),
                    label = "libraryChromeAlpha",
            )
    val railAlpha =
            animateFloatAsState(
                    targetValue = if (typing) 0f else 1f,
                    animationSpec = tween(250),
                    label = "libraryRailAlpha",
            )

    Box(Modifier.fillMaxSize().systemBarsPadding().background(colors.bg)) {
        Column(Modifier.fillMaxSize()) {
            // Header --------------------------------------------------
            Row(
                    modifier =
                            Modifier.fillMaxWidth()
                                    .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = "Library", style = text.editorialHeadline32, color = colors.text)
                LibraryCountLabel(
                        selectedTab = selectedTab,
                        typing = typing,
                        visibleCount =
                                visibleCount(
                                        selectedTab,
                                        filteredSongs,
                                        filteredAlbums,
                                        filteredArtists,
                                        filteredPlaylists,
                                        filteredGenres,
                                ),
                        vm = vm,
                )
            }

            StreamStatusBanner(modeStatus?.banner, navController)

            if (emptyState != null) {
                LibraryEmptyBody(
                        state = emptyState,
                        permission = permission,
                        scanProgress = scanProgress,
                        indexingProgress = indexingProgress,
                        onChooseFolder = { navController.openMusicFolderPicker() },
                        onScan = { vm.scanLibrary() },
                        onBrowseFolder = { navController.openFoldersTab() },
                )
                return@Column
            }

            // Tabs ----------------------------------------------------
            Row(
                    modifier =
                            Modifier.fillMaxWidth()
                                    .graphicsLayer { alpha = chromeAlpha.value }
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LibraryTab.entries.forEach { tab ->
                    PillTab(
                            label = tab.name,
                            selected = tab == selectedTab,
                            onClick = { if (!typing) vm.onTabChange(tab) },
                    )
                }
            }

            // Body ----------------------------------------------------
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    LibraryTab.Songs ->
                            SongsList(
                                    songs = filteredSongs,
                                    query = query,
                                    layout = layouts.songs,
                                    columns = layouts.galleryColumns,
                                    onPlayAll = { vm.playAllSongs() },
                                    onShuffleAll = { vm.shuffleAllSongs() },
                                    onSongClick = { idx ->
                                        vm.playSongsFromIndex(filteredSongs, idx)
                                    },
                                    onMore = { selectedSong = it },
                            )
                    LibraryTab.Albums ->
                            AlbumsGrid(
                                    albums = filteredAlbums,
                                    query = query,
                                    layout = layouts.albums,
                                    columns = layouts.galleryColumns,
                                    onClick = {
                                        navController.navigate(Routes.albumDetail(it.id))
                                    },
                            )
                    LibraryTab.Artists ->
                            ArtistsList(
                                    artists = filteredArtists,
                                    query = query,
                                    layout = layouts.artists,
                                    columns = layouts.galleryColumns,
                                    railAlpha = { railAlpha.value },
                                    flashLetter = flashLetter,
                                    onJump = { c -> flashLetter = c },
                                    onClick = {
                                        navController.navigate(Routes.artistDetail(it.id))
                                    },
                            )
                    LibraryTab.Playlists ->
                            PlaylistsList(
                                    playlists = filteredPlaylists,
                                    playlistCovers = vm.playlistCovers,
                                    query = query,
                                    gallery = layouts.playlists == LibraryLayout.GALLERY,
                                    columns = layouts.galleryColumns,
                                    onCreate = { vm.createPlaylist(it) },
                                    onClick = {
                                        navController.navigate(Routes.playlistDetail(it.id))
                                    },
                            )
                    LibraryTab.Genres ->
                            GenresList(genres = filteredGenres, query = query)
                }
            }
        }

        // Floating search bar — overlays, pinned above the system nav bar.
        // When the mini player is visible it stacks directly on top of the tab
        // bar, so the search bar must clear it (+66dp). Matches the design's
        // bottom-stack order: tab bar → mini player → search bar.
        if (emptyState == null) FloatingSearchBar(
                query = query,
                placeholder = placeholderFor(selectedTab),
                onChange = vm::onQueryChange,
                onClear = { vm.onQueryChange("") },
                modifier =
                        Modifier.align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(
                                        start = 12.dp,
                                        end = 12.dp,
                                        top = 12.dp,
                                        bottom = if (miniPlayerVisible) 96.dp else 12.dp,
                                )
                                .imePadding(),
        )
    }

    // Letter-flash auto-clear after 600ms (SEARCH_MERGE.md §2b).
    LaunchedEffect(flashLetter) {
        if (flashLetter != null) {
            delay(600)
            flashLetter = null
        }
    }
}

// "N / M" header label. Collects the unfiltered flow of the selected tab
// here so that collection only ever recomposes this label, never the screen.
@Composable
private fun LibraryCountLabel(
        selectedTab: LibraryTab,
        typing: Boolean,
        visibleCount: Int,
        vm: LibraryViewModel,
) {
    val colors = MaterialTheme.sourceColors
    val counter =
            if (typing) {
                val total =
                        when (selectedTab) {
                            LibraryTab.Songs ->
                                    vm.songs.collectAsStateWithLifecycle().value.size
                            LibraryTab.Albums ->
                                    vm.albums.collectAsStateWithLifecycle().value.size
                            LibraryTab.Artists ->
                                    vm.artists.collectAsStateWithLifecycle().value.size
                            LibraryTab.Playlists ->
                                    vm.playlists.collectAsStateWithLifecycle().value.size
                            LibraryTab.Genres ->
                                    vm.genres.collectAsStateWithLifecycle().value.size
                        }
                "$visibleCount / $total"
            } else "A–Z"
    MetaText(
            text = counter,
            color = colors.textMute
    )
}

private fun visibleCount(
        tab: LibraryTab,
        songs: List<*>,
        albums: List<*>,
        artists: List<*>,
        playlists: List<*>,
        genres: List<*>,
): Int =
        when (tab) {
            LibraryTab.Songs -> songs.size
            LibraryTab.Albums -> albums.size
            LibraryTab.Artists -> artists.size
            LibraryTab.Playlists -> playlists.size
            LibraryTab.Genres -> genres.size
        }

private fun placeholderFor(tab: LibraryTab): String =
        when (tab) {
            LibraryTab.Songs -> "Filter songs…"
            LibraryTab.Albums -> "Filter albums…"
            LibraryTab.Artists -> "Filter artists…"
            LibraryTab.Playlists -> "Filter playlists…"
            LibraryTab.Genres -> "Filter genres…"
        }

// ── Songs: play-all / shuffle-all + 22px serif rows ───────────────────────
@Composable
private fun SongsList(
        songs: List<SongEntity>,
        query: String,
        layout: LibraryLayout,
        columns: Int,
        onPlayAll: () -> Unit,
        onShuffleAll: () -> Unit,
        onSongClick: (Int) -> Unit,
        onMore: (SongEntity) -> Unit,
) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText

    Column(Modifier.fillMaxSize()) {
        if (songs.isNotEmpty() && query.isBlank()) {
            Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                        onClick = onPlayAll,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier.weight(1f),
                ) { Text("Play all", style = text.pillLabel13) }
                FilledTonalButton(
                        onClick = onShuffleAll,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier.weight(1f),
                ) { Text("Shuffle", style = text.pillLabel13) }
            }
        }
        if (songs.isEmpty() && query.isNotBlank()) {
            NoResultsState(query = query)
            return@Column
        }
        when (layout) {
            LibraryLayout.GALLERY ->
                    SongsGallery(songs, query, columns, onSongClick = onSongClick, onMore = onMore)
            LibraryLayout.DETAILS ->
                    SongsDetailsList(songs, query, onSongClick = onSongClick, onMore = onMore)
            LibraryLayout.LIST ->
        LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            itemsIndexed(songs, key = { _, s -> s.id }) { i, song ->
                // animateItem: rows fade and slide into place when the list changes —
                // search filtering, a rescan adding tracks. Handled by the lazy layout
                // itself, so it costs nothing while the list is static.
                Row(
                        modifier =
                                Modifier.animateItem()
                                        .fillMaxWidth()
                                        .clickable { onSongClick(i) }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverBox(model = song.albumArtUri, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                                text = highlightMatch(song.title, query, colors.accent),
                                style = text.listTitle17,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                                text = highlightMatch(song.artist, query, colors.accent),
                                style = text.meta13,
                                color = colors.textDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    MetaText(
                            text = formatDuration(song.duration),
                            color = colors.textMute
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                            text = "…",
                            style = text.listTitle17,
                            color = colors.textMute,
                            modifier = Modifier.clickable { onMore(song) }.padding(horizontal = 6.dp),
                    )
                }
            }
        }
        }
    }
}

// ── Albums grid: 2-col, 2px radius, italic 18 title ───────────────────────
@Composable
private fun AlbumsGrid(
        albums: List<AlbumEntity>,
        query: String,
        layout: LibraryLayout,
        columns: Int,
        onClick: (AlbumEntity) -> Unit,
) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText
    if (albums.isEmpty() && query.isNotBlank()) {
        NoResultsState(query = query)
        return
    }
    if (layout != LibraryLayout.GALLERY) {
        AlbumsRows(albums, query, detailed = layout == LibraryLayout.DETAILS, onClick = onClick)
        return
    }
    LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
    ) {
        items(albums, key = { it.id }, contentType = { "album" }) { album ->
            Column(modifier = Modifier.animateItem().clickable { onClick(album) }) {
                CoverBox(
                        model = album.artUri,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        shape = RoundedCornerShape(20.dp),
                        icon = AppIcons.Album,
                        iconSize = 40.dp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                        text = highlightMatch(album.title, query, colors.accent),
                        style = text.listTitle17,
                        color = colors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                )
                Text(
                        text = album.artist,
                        style = text.meta13,
                        color = colors.textDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ── Artists: 64px accent italic jump letters + A-Z rail w/ flash ──────────
@Composable
private fun ArtistsList(
        artists: List<ArtistEntity>,
        query: String,
        layout: LibraryLayout,
        columns: Int,
        railAlpha: () -> Float,
        flashLetter: Char?,
        onJump: (Char) -> Unit,
        onClick: (ArtistEntity) -> Unit,
) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText

    if (artists.isEmpty() && query.isNotBlank()) {
        NoResultsState(query = query)
        return
    }
    if (layout == LibraryLayout.GALLERY) {
        ArtistsGallery(artists, query, columns, onClick)
        return
    }
    val detailed = layout == LibraryLayout.DETAILS

    // Build letter → first-index map for jumping.
    val letterIndex =
            remember(artists) {
                val map = LinkedHashMap<Char, Int>()
                artists.forEachIndexed { i, a ->
                    val c = a.name.firstOrNull()?.uppercaseChar() ?: '#'
                    if (c !in map) map[c] = i
                }
                map
            }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Scroll-driven active letter. Kept as State — its value is only read
    // inside RailLetter, so scrolling recomposes the rail labels, not this
    // whole list.
    val activeLetter =
            remember(artists, letterIndex) {
                derivedStateOf {
                    artists.getOrNull(listState.firstVisibleItemIndex)
                            ?.name
                            ?.firstOrNull()
                            ?.uppercaseChar()
                }
            }

    Row(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
                modifier = Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            itemsIndexed(artists, key = { _, a -> a.id }) { i, artist ->
                val prev = artists.getOrNull(i - 1)
                val thisLetter = artist.name.firstOrNull()?.uppercaseChar()
                val isNewLetter =
                        i == 0 ||
                                (prev?.name?.firstOrNull()?.uppercaseChar() != thisLetter)
                if (isNewLetter && thisLetter != null) {
                    val flashing = flashLetter == thisLetter
                    // 600ms accent-tinted gradient flash on the jumped letter.
                    val flashBg by
                            animateColorAsState(
                                    targetValue =
                                            if (flashing) colors.accent.copy(alpha = 0.14f)
                                            else Color.Transparent,
                                    animationSpec = tween(200),
                                    label = "letterFlash",
                            )
                    Text(
                            text = thisLetter.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color =
                                    if (query.isBlank() || flashing) colors.accent
                                    else colors.textMute,
                            modifier =
                                    Modifier.fillMaxWidth()
                                            .background(flashBg)
                                            .padding(start = 24.dp, top = 14.dp, bottom = 2.dp),
                    )
                }
                CardRow(
                        modifier = Modifier.padding(vertical = if (detailed) 4.dp else 0.dp),
                        onClick = { onClick(artist) },
                ) {
                    Box(
                            modifier =
                                    Modifier.size(48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colors.accentContainer),
                            contentAlignment = Alignment.Center,
                    ) {
                        Text(
                                text =
                                        artist.name.firstOrNull()?.uppercaseChar()?.toString()
                                                ?: "#",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onAccentContainer,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                                text = highlightMatch(artist.name, query, colors.accent),
                                style = text.listTitle17,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                        )
                        if (detailed) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                    text = "${artist.albumCount} albums",
                                    style = text.meta13,
                                    color = colors.textDim,
                            )
                            Text(
                                    text = "${artist.songCount} songs",
                                    style = text.meta13,
                                    color = colors.textDim,
                            )
                        } else {
                            Text(
                                    text = "${artist.albumCount} albums · ${artist.songCount} songs",
                                    style = text.meta13,
                                    color = colors.textDim,
                            )
                        }
                    }
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = colors.textMute)
                }
            }
        }

        // A-Z rail — fades out when typing, disables pointer input too. The
        // animated alpha is read only inside graphicsLayer blocks; composition
        // only sees the derived visible/hidden flip, never per-frame values.
        val railVisible by remember(railAlpha) { derivedStateOf { railAlpha() > 0f } }
        if (railVisible) {
            val letters = remember(letterIndex) { letterIndex.keys.toList() }
            val density = LocalDensity.current
            val topPadPx = with(density) { 20.dp.toPx() }
            val bottomPadPx = with(density) { 20.dp.toPx() }
            var columnHeightPx by remember { mutableStateOf(0) }

            Column(
                    modifier =
                            Modifier.width(28.dp)
                                    .fillMaxHeight()
                                    .graphicsLayer { alpha = railAlpha() }
                                    .padding(top = 20.dp, bottom = 20.dp)
                                    .onSizeChanged { columnHeightPx = it.height }
                                    .pointerInput(letters) {
                                        if (letters.isEmpty()) return@pointerInput
                                        awaitEachGesture {
                                            var lastLetter: Char? = null
                                            fun dispatch(y: Float) {
                                                val h = columnHeightPx
                                                if (h <= 0) return
                                                val inner =
                                                        (h - topPadPx - bottomPadPx)
                                                                .coerceAtLeast(1f)
                                                val slot =
                                                        (((y - topPadPx) / inner) *
                                                                        letters.size)
                                                                .toInt()
                                                                .coerceIn(0, letters.size - 1)
                                                val letter = letters[slot]
                                                if (letter != lastLetter) {
                                                    lastLetter = letter
                                                    letterIndex[letter]?.let { idx ->
                                                        scope.launch {
                                                            listState.scrollToItem(idx)
                                                        }
                                                        onJump(letter)
                                                    }
                                                }
                                            }
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            dispatch(down.position.y)
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change =
                                                        event.changes.firstOrNull() ?: break
                                                if (!change.pressed) break
                                                dispatch(change.position.y)
                                                change.consume()
                                            }
                                        }
                                    },
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                letters.forEach { letter -> RailLetter(letter, activeLetter) }
            }
        }
    }
}

// One A-Z rail label. Reads the scroll-derived active letter here so scroll
// updates recompose only these labels, not ArtistsList.
@Composable
private fun RailLetter(letter: Char, activeLetter: State<Char?>) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText
    val active = letter == activeLetter.value
    Box {
        Text(
                text = letter.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = if (active) colors.accent else colors.textMute,
        )
    }
}

// ── Playlists ─────────────────────────────────────────────────────────────
@Composable
private fun PlaylistsList(
        playlists: List<PlaylistEntity>,
        playlistCovers: StateFlow<Map<Long, List<String>>>,
        query: String,
        gallery: Boolean,
        columns: Int,
        onClick: (PlaylistEntity) -> Unit,
        onCreate: (String) -> Unit,
) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText

    val covers by playlistCovers.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    if (playlists.isEmpty() && query.isNotBlank()) {
        NoResultsState(query = query)
        return
    }

    Column(Modifier.fillMaxSize()) {
        if (query.isBlank()) {
            Row(
                    modifier =
                            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionKicker(
                        label = "${playlists.size} playlists",
                        color = colors.textMute,
                )
                FilledTonalButton(
                        onClick = { showDialog = true },
                        shape = RoundedCornerShape(100.dp),
                ) {
                    Icon(AppIcons.Add, null)
                    Spacer(Modifier.width(4.dp))
                    Text("New", style = text.pillLabel13)
                }
            }
        }
        if (gallery) {
            LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding =
                            PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
            ) {
                items(playlists, key = { it.id }, contentType = { "playlist" }) { playlist ->
                    Column(modifier = Modifier.animateItem().clickable { onClick(playlist) }) {
                        CoverMosaic(
                                covers = covers[playlist.id].orEmpty(),
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                shape = RoundedCornerShape(20.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                                text = highlightMatch(playlist.name, query, colors.accent),
                                style = text.listTitle17,
                                color = colors.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            itemsIndexed(playlists, key = { _, p -> p.id }) { _, playlist ->
                CardRow(
                        modifier = Modifier.animateItem(),
                        onClick = { onClick(playlist) },
                ) {
                    CoverMosaic(
                            covers = covers[playlist.id].orEmpty(),
                            modifier = Modifier.size(56.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                            text = highlightMatch(playlist.name, query, colors.accent),
                            style = text.listTitle17,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                    )
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = colors.textMute)
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
                onDismissRequest = { showDialog = false },
                title = { Text("New playlist", style = text.editorialHeadline32) },
                text = {
                    OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("Name") },
                            singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(
                            onClick = {
                                onCreate(newName)
                                newName = ""
                                showDialog = false
                            },
                    ) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } },
        )
    }
}

// ── Genres ────────────────────────────────────────────────────────────────
@Composable
private fun GenresList(genres: List<GenreEntity>, query: String) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText

    if (genres.isEmpty() && query.isNotBlank()) {
        NoResultsState(query = query)
        return
    }
    LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        itemsIndexed(genres, key = { _, g -> g.id }) { _, genre ->
            CardRow(modifier = Modifier.animateItem()) {
                Text(
                        text = highlightMatch(genre.name, query, colors.accent),
                        style = text.listTitle17,
                        color = colors.text,
                        modifier = Modifier.weight(1f),
                )
                MetaText(
                        text = "${genre.songCount} songs",
                        color = colors.textMute
                )
            }
        }
    }
}

// ── No-results editorial message ──────────────────────────────────────────
@Composable
internal fun NoResultsState(query: String) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText
    Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val msg = buildAnnotatedString {
            withStyle(SpanStyle(color = colors.textDim)) {
                append("Nothing for “")
            }
            withStyle(SpanStyle(color = colors.text)) {
                append(query)
            }
            withStyle(SpanStyle(color = colors.textDim)) {
                append("”.")
            }
        }
        Text(
                text = msg,
                style = text.editorialHeadline32,
                textAlign = TextAlign.Center,
        )
    }
}

// ── Floating search bar (above system nav bar) ────────────────────────────
@Composable
private fun FloatingSearchBar(
        query: String,
        placeholder: String,
        onChange: (String) -> Unit,
        onClear: () -> Unit,
        modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val borderColor by
            animateColorAsState(
                    targetValue =
                            if (focused || query.isNotEmpty()) colors.accent else Color.Transparent,
                    animationSpec = tween(200),
                    label = "searchBarBorder",
            )

    Row(
            modifier =
                    modifier.clip(RoundedCornerShape(28.dp))
                            .background(colors.surface2)
                            .border(1.dp, borderColor, RoundedCornerShape(28.dp))
                            .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                            ) { focusRequester.requestFocus() }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
                AppIcons.Search,
                contentDescription = null,
                tint = if (focused || query.isNotEmpty()) colors.accent else colors.textDim,
                modifier = Modifier.size(22.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty() && !focused) {
                Text(
                        text = placeholder,
                        style =
                                text.listTitle17,
                        color = colors.textMute,
                )
            }
            BasicTextField(
                    value = query,
                    onValueChange = onChange,
                    modifier =
                            Modifier.fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { focused = it.isFocused },
                    singleLine = true,
                    textStyle =
                            text.listTitle17.copy(
                                    color = colors.text,
                            ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                    modifier =
                            Modifier.size(22.dp)
                                    .clip(CircleShape)
                                    .background(colors.hair)
                                    .clickable { onClear() },
                    contentAlignment = Alignment.Center,
            ) {
                Icon(
                        AppIcons.Close,
                        contentDescription = "Clear",
                        tint = colors.textDim,
                        modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

// ── Match highlighting ────────────────────────────────────────────────────
internal fun highlightMatch(source: String, query: String, accent: Color): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(source)
    val idx = source.lowercase().indexOf(query.lowercase())
    if (idx < 0) return AnnotatedString(source)
    return buildAnnotatedString {
        append(source.substring(0, idx))
        withStyle(SpanStyle(color = accent)) {
            append(source.substring(idx, idx + query.length))
        }
        append(source.substring(idx + query.length))
    }
}

// Legacy exported name kept so other files (if any) don't break while the
// codebase is migrated off of it. Unused callers will be tree-shaken.
@Composable
fun SongsList(
        songs: List<SongEntity>,
        onSongClick: (Int) -> Unit,
        onMoreClick: ((SongEntity) -> Unit)? = null,
        modifier: Modifier = Modifier,
) {
    SongsList(
            songs = songs,
            query = "",
            layout = LibraryLayout.LIST,
            columns = 2,
            onPlayAll = {},
            onShuffleAll = {},
            onSongClick = onSongClick,
            onMore = { onMoreClick?.invoke(it) },
    )
}
