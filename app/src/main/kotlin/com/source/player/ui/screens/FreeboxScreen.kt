package com.source.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.source.player.data.freebox.FreeboxFolder
import com.source.player.data.freebox.RemoteEntry
import com.source.player.ui.components.BreadcrumbChip
import com.source.player.ui.components.BrowserEmptyState
import com.source.player.ui.components.BrowserFolderRow
import com.source.player.ui.components.BrowserTrackRow
import com.source.player.ui.components.ConfirmTrashDialog
import com.source.player.ui.components.FolderPickerSheet
import com.source.player.ui.components.SelectionActionBar
import com.source.player.ui.components.NewFolderDialog
import com.source.player.ui.components.RenameDialog
import com.source.player.ui.components.SectionKicker
import com.source.player.ui.components.openMusicFolderPicker
import com.source.player.ui.components.openSettingsTab
import com.source.player.ui.icons.AppIcons
import com.source.player.ui.theme.sourceColors
import com.source.player.ui.theme.sourceText
import com.source.player.ui.viewmodel.FreeboxBrowseMode
import com.source.player.ui.viewmodel.FreeboxUiState
import com.source.player.ui.viewmodel.FreeboxViewModel

/**
 * Live Freebox browser, in one of two [FreeboxBrowseMode]s:
 * - MUSIC_FOLDER — content of the Folders tab in Stream mode, rooted at the music folder
 *   (no way up to the disks); [banner] is the Stream status strip.
 * - PICK — the music folder picker, rooted at the disks, with "Choose this folder" and
 *   suggestions; pops itself once a folder is chosen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreeboxScreen(
        navController: NavController,
        vm: FreeboxViewModel = hiltViewModel(),
        banner: (@Composable () -> Unit)? = null,
) {
    val isPaired by vm.isPaired.collectAsStateWithLifecycle()
    val boxName by vm.boxName.collectAsStateWithLifecycle()
    val currentFolder by vm.currentFolder.collectAsStateWithLifecycle()
    val breadcrumbs by vm.breadcrumbs.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val hasSubfolderSongs by vm.hasSubfolderSongs.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val chosen by vm.chosen.collectAsStateWithLifecycle()

    val selection by vm.selection.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val picker by vm.picker.collectAsStateWithLifecycle()

    val picking = vm.mode == FreeboxBrowseMode.PICK
    val selecting = !picking && selection.isNotEmpty()
    var sheetTrack by remember { mutableStateOf<RemoteEntry?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var namingFolder by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<RemoteEntry?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText
    val openSettings = { navController.openSettingsTab() }

    LaunchedEffect(chosen) { if (chosen) navController.popBackStack() }

    BackHandler(enabled = breadcrumbs.size > 1) { vm.goUp() }
    // Declared last so it wins: Back first leaves selection mode.
    BackHandler(enabled = selecting) { vm.clearSelection() }

    Box(Modifier.fillMaxSize().systemBarsPadding().background(colors.bg)) {
        Column(Modifier.fillMaxSize()) {
            // Header ------------------------------------------------
            if (selecting) {
                SelectionActionBar(
                        count = selection.size,
                        busy = busy,
                        onMove = { vm.openMovePicker() },
                        onDelete = { confirmDelete = true },
                        onCancel = { vm.clearSelection() },
                        onRename = { renaming = vm.renameTarget() },
                )
            } else Row(
                    modifier =
                            Modifier.fillMaxWidth()
                                    .padding(start = 24.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // The picker can always leave; the Folders tab only goes back up its tree.
                if (picking || breadcrumbs.size > 1) {
                    IconButton(
                            onClick = { if (!vm.goUp()) navController.popBackStack() },
                            modifier = Modifier.size(32.dp),
                    ) {
                        Icon(AppIcons.ArrowLeft, "Back", tint = colors.text)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                            text = if (picking) "Music folder" else "Folders",
                            style = text.editorialHeadline32,
                            color = colors.text,
                    )
                    val subtitle = if (picking) "Choose your music folder" else boxName
                    if (isPaired == true && !subtitle.isNullOrBlank()) {
                        Text(
                                subtitle,
                                style = text.meta13,
                                color = colors.textMute,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isPaired == true) {
                    IconButton(onClick = { vm.refresh() }) {
                        Icon(AppIcons.Refresh, "Refresh", tint = colors.textDim)
                    }
                }
            }

            banner?.invoke()

            when (isPaired) {
                null -> CenteredProgress()
                false ->
                        BrowserEmptyState(
                                icon = AppIcons.Cloud,
                                title = "Connect your home server",
                                body =
                                        "Pair Source with your home server to browse its disks and play your music.",
                                action = "Connect your home server",
                                onAction = openSettings,
                        )
                true -> {
                    // Breadcrumb trail --------------------------------------
                    Row(
                            modifier =
                                    Modifier.fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 24.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        breadcrumbs.forEachIndexed { index, crumb ->
                            val isLast = index == breadcrumbs.lastIndex
                            BreadcrumbChip(
                                    label = crumb.name,
                                    selected = isLast,
                                    leading = if (index == 0) AppIcons.Cloud else null,
                                    onClick = { if (!isLast) vm.navigateTo(index) },
                            )
                            if (!isLast) {
                                Icon(
                                        AppIcons.ChevronRight,
                                        null,
                                        modifier = Modifier.size(14.dp),
                                        tint = colors.textMute,
                                )
                            }
                        }
                    }


                    // Picker: every screen but the disks can be chosen.
                    if (picking && currentFolder != null) {
                        Button(
                                onClick = { vm.chooseCurrent() },
                                enabled = !chosen,
                                shape = RoundedCornerShape(100.dp),
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 14.dp),
                        ) { Text("Choose this folder", style = text.pillLabel13) }
                    }

                    when (val state = entries) {
                        FreeboxUiState.Loading -> CenteredProgress()
                        is FreeboxUiState.Error ->
                                BrowserEmptyState(
                                        icon = AppIcons.FolderOff,
                                        title =
                                                if (state.musicFolderMissing) "Music folder not found"
                                                else "Can't open this folder",
                                        body = state.message,
                                        action =
                                                when {
                                                    state.musicFolderMissing -> "Choose your music folder"
                                                    state.needsPairing -> "Open settings"
                                                    state.retryable -> "Retry"
                                                    else -> null
                                                },
                                        onAction = {
                                            when {
                                                state.musicFolderMissing ->
                                                        navController.openMusicFolderPicker()
                                                state.needsPairing -> openSettings()
                                                else -> vm.retry()
                                            }
                                        },
                                )
                        is FreeboxUiState.Content ->
                                if (picking) {
                                    FreeboxPickerListing(
                                            content = state,
                                            atRoot = currentFolder == null,
                                            suggestions = if (currentFolder == null) suggestions else emptyList(),
                                            onOpen = { vm.open(it) },
                                            onOpenFolder = { vm.open(it) },
                                            onChoose = { vm.choose(it) },
                                    )
                                } else {
                                    FreeboxListing(
                                            content = state,
                                            atRoot = currentFolder == null,
                                            onOpen = { vm.open(it) },
                                            hasSubfolderSongs = hasSubfolderSongs,
                                            onPlay = { vm.playTrack(it) },
                                            onMore = { sheetTrack = it },
                                            onPlayAll = { vm.playAll() },
                                            onShuffle = { vm.shuffleAll() },
                                            onQueueFolder = { vm.addFolderToQueue() },
                                            selection = if (selecting) selection else null,
                                            onStartSelection = { vm.startSelection(it) },
                                            onToggleSelection = { vm.toggleSelection(it) },
                                    )
                                }
                    }
                }
            }
        }

        // New folder: only where the listing is known, so a clash shows while typing.
        if (!picking && !selecting && isPaired == true && entries is FreeboxUiState.Content) {
            FloatingActionButton(
                    onClick = { if (!busy) namingFolder = true },
                    modifier =
                            Modifier.align(Alignment.BottomEnd)
                                    .padding(end = 16.dp, bottom = 104.dp),
                    shape = RoundedCornerShape(18.dp),
                    containerColor = colors.accentContainer,
                    contentColor = colors.onAccentContainer,
            ) {
                Icon(AppIcons.Add, "New folder")
            }
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    if (confirmDelete) {
        ConfirmTrashDialog(
                count = selection.size,
                onConfirm = {
                    confirmDelete = false
                    vm.deleteSelected()
                },
                onDismiss = { confirmDelete = false },
        )
    }

    if (namingFolder) {
        val content = entries as? FreeboxUiState.Content
        NewFolderDialog(
                existing = content?.let { c -> (c.folders + c.tracks).map { it.name } }.orEmpty(),
                onCreate = {
                    namingFolder = false
                    vm.createFolder(it)
                },
                onDismiss = { namingFolder = false },
        )
    }

    renaming?.let { entry ->
        val content = entries as? FreeboxUiState.Content
        RenameDialog(
                currentName = entry.name,
                isDirectory = entry.isDirectory,
                existing = content?.let { c -> (c.folders + c.tracks).map { it.name } }.orEmpty(),
                onRename = {
                    renaming = null
                    vm.renameSelected(it)
                },
                onDismiss = { renaming = null },
        )
    }

    picker?.let { state ->
        FolderPickerSheet(
                state = state,
                count = selection.size,
                onOpen = { vm.pickerOpen(it) },
                onCrumb = { vm.pickerCrumb(it) },
                onChoose = { vm.confirmMove() },
                onDismiss = { vm.dismissPicker() },
                onNewFolder = { vm.pickerCreateFolder(it) },
        )
    }

    sheetTrack?.let { track ->
        ModalBottomSheet(onDismissRequest = { sheetTrack = null }) {
            Column(
                    Modifier.fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 16.dp)
            ) {
                Text(
                        track.name,
                        style = text.listTitle17,
                        color = colors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp),
                )
                ListItem(
                        headlineContent = { Text("Play next", style = text.listTitle17) },
                        leadingContent = { Icon(AppIcons.Next, null) },
                        modifier =
                                Modifier.clickable {
                                    vm.playNext(track)
                                    sheetTrack = null
                                },
                )
                ListItem(
                        headlineContent = { Text("Add to queue", style = text.listTitle17) },
                        leadingContent = { Icon(AppIcons.Queue, null) },
                        modifier =
                                Modifier.clickable {
                                    vm.addToQueue(track)
                                    sheetTrack = null
                                },
                )
            }
        }
    }
}

/** Picker body: suggestions (disks root only), then sub-folders; tracks are only counted. */
@Composable
private fun FreeboxPickerListing(
        content: FreeboxUiState.Content,
        atRoot: Boolean,
        suggestions: List<FreeboxFolder>,
        onOpen: (RemoteEntry) -> Unit,
        onOpenFolder: (FreeboxFolder) -> Unit,
        onChoose: (FreeboxFolder) -> Unit,
) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText

    if (content.folders.isEmpty() && content.tracks.isEmpty() && suggestions.isEmpty()) {
        BrowserEmptyState(
                icon = AppIcons.FolderOff,
                title = if (atRoot) "No disks found" else "Empty folder",
                body = if (atRoot) "No disk is shared by your home server." else null,
        )
        return
    }

    LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        if (suggestions.isNotEmpty()) {
            item(key = "suggested-kicker") {
                SectionKicker(
                        label = "Suggested",
                        color = colors.accent,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            items(suggestions, key = { "s:" + it.url }) { folder ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        BrowserFolderRow(
                                name = "Suggested: ${folder.name}",
                                meta = "/" + folder.displayPath,
                                onClick = { onOpenFolder(folder) },
                        )
                    }
                    TextButton(
                            onClick = { onChoose(folder) },
                            modifier = Modifier.padding(end = 12.dp),
                    ) { Text("Choose", style = text.pillLabel13, color = colors.accent) }
                }
            }
        }

        if (content.tracks.isNotEmpty()) {
            item(key = "track-count") {
                Text(
                        "${content.tracks.size} audio files in this folder",
                        style = text.meta13,
                        color = colors.textMute,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        }

        items(content.folders, key = { "d:" + it.url }) { folder ->
            BrowserFolderRow(
                    name = folder.name,
                    meta = null,
                    onClick = { onOpen(folder) },
            )
        }
    }
}

@Composable
private fun FreeboxListing(
        content: FreeboxUiState.Content,
        atRoot: Boolean,
        /** Songs further down: the folder can be played even without a track of its own. */
        hasSubfolderSongs: Boolean,
        onOpen: (RemoteEntry) -> Unit,
        onPlay: (RemoteEntry) -> Unit,
        onMore: (RemoteEntry) -> Unit,
        onPlayAll: () -> Unit,
        onShuffle: () -> Unit,
        onQueueFolder: () -> Unit,
        /** Selected urls while selecting, null otherwise. */
        selection: Set<String>?,
        onStartSelection: (RemoteEntry) -> Unit,
        onToggleSelection: (RemoteEntry) -> Unit,
) {
    val colors = MaterialTheme.sourceColors
    val text = MaterialTheme.sourceText
    val selecting = selection != null

    if (content.folders.isEmpty() && content.tracks.isEmpty()) {
        BrowserEmptyState(
                icon = AppIcons.MusicNote,
                title = if (atRoot) "No disks found" else "No audio files here",
                body = if (atRoot) "No disk is shared by your home server." else null,
        )
        return
    }

    LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        if ((content.tracks.isNotEmpty() || hasSubfolderSongs) && !selecting) {
            item(key = "actions") {
                Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                            onClick = onPlayAll,
                            shape = RoundedCornerShape(100.dp),
                            modifier = Modifier.weight(1f),
                    ) { Text("Play all", style = text.pillLabel13) }
                    FilledTonalButton(
                            onClick = onShuffle,
                            shape = RoundedCornerShape(100.dp),
                            modifier = Modifier.weight(1f),
                    ) { Text("Shuffle", style = text.pillLabel13) }
                    IconButton(onClick = onQueueFolder) {
                        Icon(AppIcons.PlaylistAdd, "Add folder to queue", tint = colors.textDim)
                    }
                }
            }
        }

        items(content.folders, key = { "d:" + it.url }) { folder ->
            BrowserFolderRow(
                    name = folder.name,
                    meta = null,
                    onClick = { if (selecting) onToggleSelection(folder) else onOpen(folder) },
                    onLongClick = { if (selecting) onToggleSelection(folder) else onStartSelection(folder) },
                    selected = selection?.let { folder.url in it },
            )
        }

        if (content.folders.isNotEmpty() && content.tracks.isNotEmpty()) {
            item(key = "sep") { Spacer(Modifier.height(8.dp)) }
        }

        items(content.tracks, key = { "f:" + it.url }) { track ->
            BrowserTrackRow(
                    title = track.name,
                    subtitle = null,
                    trailingMeta = formatBytes(track.size),
                    onClick = { if (selecting) onToggleSelection(track) else onPlay(track) },
                    // Long press selects; the queue options stay on the trailing button.
                    onLongClick = { if (selecting) onToggleSelection(track) else onStartSelection(track) },
                    selected = selection?.let { track.url in it },
                    trailing = {
                        IconButton(onClick = { onMore(track) }) {
                            Icon(AppIcons.Queue, "Queue options", tint = colors.textMute)
                        }
                    },
            )
        }
    }
}

@Composable
private fun CenteredProgress() {
    Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(32.dp))
    }
}

/** 1536 → "1.5 KB"; binary units, one decimal under 10. */
internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (value < 10) String.format(java.util.Locale.US, "%.1f %s", value, units[unit])
    else "${value.toInt()} ${units[unit]}"
}
