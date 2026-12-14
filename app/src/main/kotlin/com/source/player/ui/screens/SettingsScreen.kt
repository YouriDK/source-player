package com.source.player.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.source.player.BuildConfig
import com.source.player.data.freebox.ConnectionMode
import com.source.player.data.freebox.api.ApiUrls
import com.source.player.data.preferences.LibraryLayout
import com.source.player.data.preferences.LibraryMode
import com.source.player.ui.components.openMusicFolderPicker
import com.source.player.service.AudioOutputDevice
import com.source.player.service.DeviceCategory
import com.source.player.ui.icons.AppIcons
import com.source.player.ui.theme.HUE_BLUE
import com.source.player.ui.theme.HUE_GOLD
import com.source.player.ui.theme.HUE_PEACH
import com.source.player.ui.theme.HUE_TEAL
import com.source.player.ui.theme.accentNameFor
import com.source.player.ui.theme.accentPaletteFor
import com.source.player.ui.theme.sourceColors
import com.source.player.ui.viewmodel.AudioOutputViewModel
import com.source.player.ui.viewmodel.FreeboxPairingState
import com.source.player.ui.viewmodel.FreeboxStatusUi
import com.source.player.ui.viewmodel.LastFmLoginState
import com.source.player.ui.viewmodel.SettingsViewModel

/** Accent presets: the hue stored for each (see accentPaletteFor). */
private data class HuePreset(val label: String, val hue: Float)

private val AccentPresets =
        listOf(
                HuePreset("Teal", HUE_TEAL),
                HuePreset("Peach", HUE_PEACH),
                HuePreset("Blue", HUE_BLUE),
                HuePreset("Gold", HUE_GOLD),
        )

@Composable
fun SettingsScreen(
        navController: NavController,
        vm: SettingsViewModel = hiltViewModel(),
        audioVm: AudioOutputViewModel = hiltViewModel(),
) {
  val isDark by vm.isDarkMode.collectAsState()
  val gapless by vm.gapless.collectAsState()
  val ducking by vm.audioDucking.collectAsState()
  val restore by vm.restoreState.collectAsState()
  val scrobble by vm.scrobbling.collectAsState()
  val artPolicy by vm.artDownloadPolicy.collectAsState()
  val rememberTab by vm.rememberLastTab.collectAsState()
  val accentHue by vm.accentHue.collectAsState()
  val lastFmUser by vm.lastFmUser.collectAsState()
  val loginState by vm.loginState.collectAsState()
  val scanProgress by vm.scanProgress.collectAsState()
  val freeboxPaired by vm.freeboxPaired.collectAsState()
  val freeboxBoxName by vm.freeboxBoxName.collectAsState()
  val freeboxMusicFolder by vm.freeboxMusicFolder.collectAsState()
  val libraryMode by vm.libraryMode.collectAsState()
  val layouts by vm.libraryLayouts.collectAsState()
  val freeboxArtCacheSize by vm.freeboxArtCacheSize.collectAsState()
  val openMusicFolderPicker by vm.openMusicFolderPicker.collectAsState()
  val freeboxPairing by vm.freeboxPairing.collectAsState()
  val freeboxStatus by vm.freeboxStatus.collectAsState()
  val freeboxIndexedCount by vm.freeboxIndexedCount.collectAsState()
  val freeboxLastScanAt by vm.freeboxLastScanAt.collectAsState()
  val freeboxScanProgress by vm.freeboxScanProgress.collectAsState()
  val freeboxScanError by vm.freeboxScanError.collectAsState()
  val confirmMobileDataScan by vm.confirmMobileDataScan.collectAsState()

  val audioDevices by audioVm.availableDevices.collectAsState()
  val activeAudioDevice by audioVm.activeDevice.collectAsState()
  val isScanning by audioVm.isScanning.collectAsState()

  var showLastFmModal by remember { mutableStateOf(false) }
  var showColorPicker by remember { mutableStateOf(false) }
  var showAudioOutput by remember { mutableStateOf(false) }
  var showFreeboxDialog by remember { mutableStateOf(false) }

  // Back from Telegram (where the request is approved): ask about the request again.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.resumePairing() }

  // A request carried on after the app was closed or the screen left: show its dialog.
  val pairingInProgress = freeboxPairing is FreeboxPairingState.Pairing
  LaunchedEffect(pairingInProgress) { if (pairingInProgress) showFreeboxDialog = true }

  // Right after a successful pairing: choose the music folder (it switches to Stream).
  LaunchedEffect(openMusicFolderPicker) {
    if (openMusicFolderPicker) {
      vm.onMusicFolderPickerOpened()
      showFreeboxDialog = false
      vm.resetFreeboxPairingState()
      navController.openMusicFolderPicker()
    }
  }

  // One background check per visit so the Freebox row can say Connected / Unreachable.
  LaunchedEffect(freeboxPaired) {
    if (freeboxPaired && vm.freeboxStatus.value is FreeboxStatusUi.Unknown) vm.checkFreebox()
  }

  Column(
          Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()),
  ) {
    TopAppBar(
            title = { Text("Settings", style = MaterialTheme.typography.headlineLarge) },
            colors =
                    TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                    ),
    )

    SettingsSection("Root") {
      SettingsItem(
              "Home server",
              AppIcons.Cloud,
              subtitle =
                      if (!freeboxPaired) "Pair with your home server"
                      else {
                        val name = freeboxBoxName ?: "Home server"
                        when (val st = freeboxStatus) {
                          is FreeboxStatusUi.Ok -> "$name \u00B7 Connected (${st.status.mode.label()})"
                          FreeboxStatusUi.Checking -> "$name \u00B7 Checking\u2026"
                          is FreeboxStatusUi.Failed -> "$name \u00B7 Unreachable"
                          FreeboxStatusUi.Unknown -> name
                        }
                      },
      ) { showFreeboxDialog = true }
      // Library mode + music folder only make sense with a paired box.
      if (freeboxPaired) {
        LibraryModeItem(mode = libraryMode, onChange = { vm.setLibraryMode(it) })
        MusicFolderItem(
                displayPath = freeboxMusicFolder?.displayPath,
                onChange = { navController.openMusicFolderPicker() },
        )
        SettingsItem(
                "Clear cover cache",
                AppIcons.Image,
                subtitle =
                        if (freeboxArtCacheSize > 0) formatBytes(freeboxArtCacheSize)
                        else "Empty",
        ) { if (freeboxArtCacheSize > 0) vm.clearFreeboxArtCache() }
      }
    }

    SettingsSection("Library") {
      SegmentedChoiceItem(
              title = "Songs",
              options = LibraryLayout.entries,
              selected = layouts.songs,
              label = { it.label() },
              onSelect = { vm.setSongsLayout(it) },
      )
      SegmentedChoiceItem(
              title = "Albums",
              options = LibraryLayout.entries,
              selected = layouts.albums,
              label = { it.label() },
              onSelect = { vm.setAlbumsLayout(it) },
      )
      SegmentedChoiceItem(
              title = "Artists",
              options = LibraryLayout.entries,
              selected = layouts.artists,
              label = { it.label() },
              onSelect = { vm.setArtistsLayout(it) },
      )
      SegmentedChoiceItem(
              title = "Playlists",
              options = listOf(LibraryLayout.LIST, LibraryLayout.GALLERY),
              selected = if (layouts.playlists == LibraryLayout.GALLERY) LibraryLayout.GALLERY else LibraryLayout.LIST,
              label = { it.label() },
              onSelect = { vm.setPlaylistsLayout(it) },
      )
      SegmentedChoiceItem(
              title = "Gallery columns",
              options = listOf(2, 3),
              selected = layouts.galleryColumns,
              label = { it.toString() },
              onSelect = { vm.setGalleryColumns(it) },
      )
    }

    SettingsSection("Appearance") {
      SettingsSwitch("Dark mode", AppIcons.DarkMode, isDark) { vm.setDarkMode(it) }
      SettingsItem(
              "Accent color",
              AppIcons.Palette,
              subtitle =
                      accentNameFor(accentHue) ?: "Custom hue ${accentHue.toInt()}\u00B0",
      ) { showColorPicker = true }
    }

    SettingsSection("Playback") {
      SettingsSwitch("Gapless playback", AppIcons.Equalizer, gapless) { vm.setGapless(it) }
      SettingsSwitch("Audio ducking", AppIcons.VolumeLow, ducking) { vm.setAudioDucking(it) }
      SettingsSwitch("Restore last state", AppIcons.Restart, restore) {
        vm.setRestoreState(it)
      }
      SettingsItem(
              "Audio output",
              AppIcons.Speaker,
              subtitle = activeAudioDevice?.name ?: "System default",
      ) { showAudioOutput = true }
    }

    SettingsSection("Library & UX") {
      SettingsSwitch("Remember last tab", AppIcons.Bookmark, rememberTab) {
        vm.setRememberLastTab(it)
      }
      SettingsItem(
              "Scan library",
              AppIcons.Refresh,
              subtitle = scanProgress ?: "Tap to rescan your music library",
      ) { if (scanProgress == null) vm.scanLibrary() }
    }

    SettingsSection("Last.fm") {
      SettingsSwitch("Scrobbling", AppIcons.Radio, scrobble) { vm.setScrobbling(it) }
      SettingsItem(
              "Account",
              AppIcons.Account,
              subtitle = if (!lastFmUser.isNullOrBlank()) "@$lastFmUser" else "Connect Last.fm",
      ) { showLastFmModal = true }
      SettingsItem(
              "Image download",
              AppIcons.Image,
              subtitle =
                      when (artPolicy) {
                        "NEVER" -> "Never"
                        "WIFI" -> "Wi-Fi only"
                        else -> "Always"
                      },
      ) {
        val next =
                when (artPolicy) {
                  "NEVER" -> "WIFI"
                  "WIFI" -> "ALWAYS"
                  else -> "NEVER"
                }
        vm.setArtDownloadPolicy(next)
      }
    }

    Spacer(Modifier.height(24.dp))
    Text(
            // The SHA is developer-facing noise on a shipped build; release
            // shows clean semver, debug carries the commit it was cut from.
            text =
                    "Source \u2014 v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" +
                            if (BuildConfig.DEBUG) " \u00B7 ${BuildConfig.GIT_SHA}" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
    // Mini player floats over the bottom of the content area — same 96.dp
    // clearance the Library / Folders / Search lists reserve for it.
    Spacer(Modifier.height(96.dp))
  }

  if (showColorPicker) {
    AccentHueSheet(
            currentHue = accentHue,
            onHueChanged = { vm.setAccentHue(it) },
            onDismiss = { showColorPicker = false },
    )
  }

  if (showAudioOutput) {
    LaunchedEffect(Unit) { audioVm.scanAll() }
    // Active route discovery (Cast/mDNS scanning) only while the picker is open.
    DisposableEffect(Unit) {
      audioVm.setActiveDiscovery(true)
      onDispose { audioVm.setActiveDiscovery(false) }
    }
    AudioOutputSheet(
            devices = audioDevices,
            activeDevice = activeAudioDevice,
            isScanning = isScanning,
            onScanClicked = { audioVm.scanAll() },
            onDeviceSelected = { audioVm.selectDevice(it) },
            onDismiss = { showAudioOutput = false },
    )
  }

  if (showFreeboxDialog) {
    FreeboxDialog(
            paired = freeboxPaired,
            boxName = freeboxBoxName,
            pairing = freeboxPairing,
            status = freeboxStatus,
            onPair = { vm.startPairing(it) },
            onCancelPairing = { vm.cancelPairing() },
            onCheck = { vm.checkFreebox() },
            onUnpair = { vm.unpairFreebox() },
            indexSummary =
                    freeboxMusicFolder?.let {
                      freeboxIndexSummary(freeboxIndexedCount, freeboxLastScanAt, freeboxScanProgress)
                    },
            indexError = freeboxScanError,
            onDismiss = {
              showFreeboxDialog = false
              vm.resetFreeboxPairingState()
            },
    )
  }

  if (confirmMobileDataScan) {
    AlertDialog(
            onDismissRequest = { vm.dismissMobileDataScan() },
            title = { Text("Scan over mobile data?") },
            text = {
              Text(
                      "Scanning over mobile data may use ~0.5\u20131 MB per new track. Continue?",
                      style = MaterialTheme.typography.bodyMedium,
              )
            },
            confirmButton = {
              TextButton(onClick = { vm.confirmMobileDataScan() }) { Text("Scan anyway") }
            },
            dismissButton = {
              TextButton(onClick = { vm.dismissMobileDataScan() }) { Text("Cancel") }
            },
    )
  }

  if (showLastFmModal) {
    LastFmLoginModal(
            connectedUser = lastFmUser,
            loginState = loginState,
            onLogin = { u, p -> vm.loginLastFm(u, p) },
            onLogout = {
              vm.logoutLastFm()
              showLastFmModal = false
            },
            onDismiss = {
              showLastFmModal = false
              vm.resetLoginState()
            },
    )
  }
}

// ---- Reusable setting rows ----

@Composable
fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
  Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
    Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp),
    )
    Column(
            Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.sourceColors.surface),
            content = content,
    )
  }
}

/** 40dp rounded-square badge: container colour, primary-tone icon. */
@Composable
internal fun SettingsIconBadge(icon: ImageVector, description: String?) {
  Box(
          Modifier.size(40.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
  ) {
    Icon(
            icon,
            description,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
    )
  }
}

@Composable
fun SettingsSwitch(
        title: String,
        icon: ImageVector,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
) {
  ListItem(
          headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge) },
          leadingContent = { SettingsIconBadge(icon, title) },
          trailingContent = { Switch(checked = checked, onCheckedChange = onToggle) },
          colors = ListItemDefaults.colors(containerColor = Color.Transparent),
  )
}

@Composable
fun SettingsItem(title: String, icon: ImageVector, subtitle: String? = null, onClick: () -> Unit) {
  ListItem(
          headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge) },
          supportingContent =
                  subtitle?.let {
                    {
                      Text(
                              it,
                              style = MaterialTheme.typography.bodySmall,
                              color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                  },
          leadingContent = { SettingsIconBadge(icon, title) },
          trailingContent = {
            Icon(
                    AppIcons.ChevronRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          },
          modifier = Modifier.clickable(onClick = onClick),
          colors = ListItemDefaults.colors(containerColor = Color.Transparent),
  )
}

// ---- Accent Hue Bottom Sheet ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccentHueSheet(
        currentHue: Float,
        onHueChanged: (Float) -> Unit,
        onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState()
  ModalBottomSheet(
          onDismissRequest = onDismiss,
          sheetState = sheetState,
          containerColor = MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
      Text("Accent", style = MaterialTheme.typography.displayMedium)
      Spacer(Modifier.height(6.dp))
      Text(
              "Hue rotates — chroma and lightness are fixed.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(20.dp))

      // Preset row
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AccentPresets.forEach { preset ->
          val selected = kotlin.math.abs(preset.hue - currentHue) < 0.5f
          Box(
                  modifier =
                          Modifier.size(40.dp)
                                  .clip(CircleShape)
                                  .background(accentPaletteFor(preset.hue, true).primary)
                                  .clickable { onHueChanged(preset.hue) }
                                  .then(
                                          if (selected)
                                                  Modifier.border(
                                                          BorderStroke(
                                                                  2.dp,
                                                                  MaterialTheme.colorScheme
                                                                          .onSurface,
                                                          ),
                                                          CircleShape,
                                                  )
                                          else Modifier
                                  ),
                  contentAlignment = Alignment.Center,
          ) {
            if (selected) {
              Icon(
                      AppIcons.Check,
                      null,
                      tint = Color(0xFF00201C),
                      modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
      Spacer(Modifier.height(20.dp))

      // Free hue slider
      Text(
              "Custom — ${currentHue.toInt()}\u00B0",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Slider(
              value = currentHue,
              onValueChange = onHueChanged,
              valueRange = 0f..360f,
              colors =
                      SliderDefaults.colors(
                              thumbColor = MaterialTheme.colorScheme.primary,
                              activeTrackColor = MaterialTheme.colorScheme.primary,
                      ),
      )
      Spacer(Modifier.height(12.dp))
    }
  }
}

// ---- Last.fm Login Modal ----

@Composable
fun LastFmLoginModal(
        connectedUser: String?,
        loginState: LastFmLoginState,
        onLogin: (String, String) -> Unit,
        onLogout: () -> Unit,
        onDismiss: () -> Unit,
) {
  // Auto-dismiss on success
  LaunchedEffect(loginState) { if (loginState is LastFmLoginState.Success) onDismiss() }

  var user by remember { mutableStateOf("") }
  var pass by remember { mutableStateOf("") }
  val isLoading = loginState is LastFmLoginState.Loading
  val errorMsg = (loginState as? LastFmLoginState.Error)?.message
  val isConnected = !connectedUser.isNullOrBlank()

  AlertDialog(
          onDismissRequest = { if (!isLoading) onDismiss() },
          title = { Text("Last.fm account") },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              if (isConnected) {
                // Connected state
                Text(
                        "Connected as @$connectedUser",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                )
                Text(
                        "Tap Disconnect to remove your account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                // Login form
                OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text("Last.fm Username (not email)") },
                        supportingText = { Text("Use your display name, not your email") },
                        singleLine = true,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Password") },
                        singleLine = true,
                        enabled = !isLoading,
                        visualTransformation =
                                androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                )
                if (errorMsg != null) {
                  Text(
                          errorMsg,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.error,
                  )
                }
                if (isLoading) {
                  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                  }
                }
              }
            }
          },
          confirmButton = {
            if (isConnected) {
              TextButton(onClick = onLogout) {
                Text("Disconnect", color = MaterialTheme.colorScheme.error)
              }
            } else {
              TextButton(onClick = { onLogin(user, pass) }, enabled = !isLoading) {
                Text("Connect")
              }
            }
          },
          dismissButton = {
            TextButton(onClick = { if (!isLoading) onDismiss() }) { Text("Cancel") }
          },
  )
}

// ---- Library layouts ----

private fun LibraryLayout.label(): String =
        when (this) {
          LibraryLayout.LIST -> "List"
          LibraryLayout.GALLERY -> "Gallery"
          LibraryLayout.DETAILS -> "Details"
        }

/** Title with a segmented choice below it (same segments as the Library mode switch). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SegmentedChoiceItem(
        title: String,
        options: List<T>,
        selected: T,
        label: (T) -> String,
        onSelect: (T) -> Unit,
) {
  ListItem(
          headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge) },
          supportingContent = {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 6.dp)) {
              options.forEachIndexed { index, option ->
                SegmentedButton(
                        selected = selected == option,
                        onClick = { if (selected != option) onSelect(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        icon = {},
                ) {
                  Text(label(option))
                }
              }
            }
          },
          colors = ListItemDefaults.colors(containerColor = Color.Transparent),
  )
}

// ---- Library mode ----

/** Local / Stream switch (Settings → Freebox, only when a box is paired). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryModeItem(mode: LibraryMode, onChange: (LibraryMode) -> Unit) {
  ListItem(
          headlineContent = { Text("Library mode", style = MaterialTheme.typography.bodyLarge) },
          supportingContent = {
            Text(
                    when (mode) {
                      LibraryMode.LOCAL -> "Music on this phone"
                      LibraryMode.STREAM -> "Music folder of your home server"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          leadingContent = {
            SettingsIconBadge(AppIcons.Library, "Library mode")
          },
          trailingContent = {
            SingleChoiceSegmentedButtonRow {
              LibraryMode.entries.forEachIndexed { index, option ->
                SegmentedButton(
                        selected = mode == option,
                        onClick = { if (mode != option) onChange(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, LibraryMode.entries.size),
                        icon = {},
                ) {
                  Text(
                          when (option) {
                            LibraryMode.LOCAL -> "Local"
                            LibraryMode.STREAM -> "Stream"
                          }
                  )
                }
              }
            }
          },
          colors = ListItemDefaults.colors(containerColor = Color.Transparent),
  )
}

/** "Music folder: /Disque dur/Musique  [Change]" — opens the picker. */
@Composable
private fun MusicFolderItem(displayPath: String?, onChange: () -> Unit) {
  ListItem(
          headlineContent = { Text("Music folder", style = MaterialTheme.typography.bodyLarge) },
          supportingContent = {
            Text(
                    displayPath?.let { "/$it" } ?: "Not chosen yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          leadingContent = {
            SettingsIconBadge(AppIcons.Folder, "Music folder")
          },
          trailingContent = {
            TextButton(onClick = onChange) { Text(if (displayPath == null) "Choose" else "Change") }
          },
          modifier = Modifier.clickable(onClick = onChange),
          colors = ListItemDefaults.colors(containerColor = Color.Transparent),
  )
}

// ---- Freebox Dialog ----

/** "N tracks indexed · last scan 5 minutes ago", or the running scan's progress. */
private fun freeboxIndexSummary(count: Int, lastScanAt: Long, progress: String?): String {
  val tracks = if (count == 1) "1 track indexed" else "$count tracks indexed"
  val scan =
          when {
            progress != null -> progress
            lastScanAt <= 0L -> "not fully scanned yet"
            else ->
                    "last scan " +
                            DateUtils.getRelativeTimeSpanString(
                                    lastScanAt,
                                    System.currentTimeMillis(),
                                    DateUtils.MINUTE_IN_MILLIS,
                            )
          }
  return "$tracks \u00B7 $scan"
}

private fun ConnectionMode.label(): String =
        when (this) {
          ConnectionMode.LAN -> "LAN"
          ConnectionMode.REMOTE -> "Remote"
        }

@Composable
fun FreeboxDialog(
        paired: Boolean,
        boxName: String?,
        pairing: FreeboxPairingState,
        status: FreeboxStatusUi,
        onPair: (String?) -> Unit,
        onCancelPairing: () -> Unit,
        onCheck: () -> Unit,
        onUnpair: () -> Unit,
        onDismiss: () -> Unit,
        /** Freebox library index line ("N tracks indexed · last scan …"); null = no music folder. */
        indexSummary: String? = null,
        /** Why the last Freebox scan did not complete. */
        indexError: String? = null,
) {
  val isPairing = pairing is FreeboxPairingState.Pairing
  var advanced by remember { mutableStateOf(false) }
  var host by remember { mutableStateOf("") }
  var confirmUnpair by remember { mutableStateOf(false) }

  // Check once each time the dialog opens on a paired box (and right after pairing).
  LaunchedEffect(paired) { if (paired) onCheck() }

  AlertDialog(
          onDismissRequest = { if (!isPairing) onDismiss() },
          title = { Text("Home server") },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              when {
                isPairing -> {
                  Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Text(
                            (pairing as FreeboxPairingState.Pairing).step,
                            style = MaterialTheme.typography.bodyMedium,
                    )
                  }
                }
                !paired -> {
                  Text(
                          "Pairing must be done at home, on your Wi-Fi. When you tap Pair, " +
                                  "the request is sent to your home server and you accept it in Telegram: " +
                                  "come back here afterwards, the request stays valid for 5 minutes.",
                          style = MaterialTheme.typography.bodyMedium,
                  )
                  Row(
                          modifier = Modifier.fillMaxWidth().clickable { advanced = !advanced },
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                            "Advanced",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                    )
                    Switch(checked = advanced, onCheckedChange = { advanced = it })
                  }
                  if (advanced) {
                    OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Host") },
                            placeholder = { Text(ApiUrls.LAN_HOST) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                    )
                  }
                  (pairing as? FreeboxPairingState.Error)?.let {
                    Text(
                            it.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                    )
                  }
                }
                confirmUnpair -> {
                  Text(
                          "Unpair from the home server? Source will lose access to its disks until " +
                                  "you pair it again.",
                          style = MaterialTheme.typography.bodyMedium,
                  )
                }
                else -> {
                  val name = boxName ?: "Home server"
                  val statusLine =
                          when (status) {
                            is FreeboxStatusUi.Ok ->
                                    buildString {
                                      append(status.status.boxName ?: name)
                                      append(" \u00B7 Connected (${status.status.mode.label()})")
                                      status.status.latencyMs?.let { append(" \u00B7 $it ms") }
                                    }
                            FreeboxStatusUi.Checking -> "$name \u00B7 Checking\u2026"
                            is FreeboxStatusUi.Failed -> "$name \u00B7 ${status.message}"
                            FreeboxStatusUi.Unknown -> name
                          }
                  Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    if (status is FreeboxStatusUi.Checking) {
                      CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                    Text(
                            statusLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color =
                                    if (status is FreeboxStatusUi.Failed)
                                            MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary,
                    )
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                            onClick = onCheck,
                            enabled = status !is FreeboxStatusUi.Checking,
                    ) { Text("Check connection") }
                    // Access revoked in Freebox OS: pair again without unpairing first
                    // (keeps the music folder, the mode and the indexed library).
                    if (status is FreeboxStatusUi.Failed && status.authRefused) {
                      OutlinedButton(onClick = { onPair(null) }) { Text("Re-pair") }
                    }
                  }
                  indexSummary?.let {
                    Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  indexError?.let {
                    Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          },
          confirmButton = {
            when {
              isPairing -> TextButton(onClick = onCancelPairing) { Text("Cancel") }
              !paired ->
                      TextButton(onClick = { onPair(host.takeIf { advanced && it.isNotBlank() }) }) {
                        Text("Pair")
                      }
              confirmUnpair ->
                      TextButton(
                              onClick = {
                                confirmUnpair = false
                                onUnpair()
                              }
                      ) { Text("Unpair", color = MaterialTheme.colorScheme.error) }
              else -> TextButton(onClick = onDismiss) { Text("Close") }
            }
          },
          dismissButton = {
            when {
              isPairing -> Unit
              !paired -> TextButton(onClick = onDismiss) { Text("Cancel") }
              confirmUnpair -> TextButton(onClick = { confirmUnpair = false }) { Text("Cancel") }
              else ->
                      TextButton(onClick = { confirmUnpair = true }) {
                        Text("Unpair", color = MaterialTheme.colorScheme.error)
                      }
            }
          },
  )
}

@Composable
private fun BorderStroke(
        width: androidx.compose.ui.unit.Dp,
        color: Color
): androidx.compose.foundation.BorderStroke = androidx.compose.foundation.BorderStroke(width, color)

// ---- Audio Output Bottom Sheet ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioOutputSheet(
        devices: List<AudioOutputDevice>,
        activeDevice: AudioOutputDevice?,
        isScanning: Boolean,
        onScanClicked: () -> Unit,
        onDeviceSelected: (AudioOutputDevice) -> Unit,
        onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState()
  ModalBottomSheet(
          onDismissRequest = onDismiss,
          sheetState = sheetState,
          containerColor = MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Column(
            Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
    ) {
      // Header with scan button
      Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("Audio output", style = MaterialTheme.typography.titleLarge)
          Spacer(Modifier.height(4.dp))
          Text(
                  if (isScanning) "Scanning for devices…"
                  else "Select where to play audio",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onScanClicked, enabled = !isScanning) {
          if (isScanning) {
            CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
            )
          } else {
            Icon(
                    AppIcons.Refresh,
                    contentDescription = "Scan for devices",
                    tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Spacer(Modifier.height(16.dp))

      // Group devices by category
      val grouped = devices.groupBy { it.type }
      val categoryOrder = listOf(
              DeviceCategory.BUILTIN,
              DeviceCategory.WIRED,
              DeviceCategory.BLUETOOTH,
              DeviceCategory.WIFI,
              DeviceCategory.USB,
              DeviceCategory.HDMI,
              DeviceCategory.OTHER,
      )

      categoryOrder.forEach { category ->
        val group = grouped[category]
        if (!group.isNullOrEmpty()) {
          Text(
                  category.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(vertical = 8.dp),
          )
          group.forEach { device ->
            val isActive = device.id == activeDevice?.id
            ListItem(
                    headlineContent = {
                      Text(
                              device.name,
                              style = MaterialTheme.typography.bodyLarge,
                              fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                      )
                    },
                    supportingContent = {
                      Text(
                              deviceSubtitle(device),
                              style = MaterialTheme.typography.bodySmall,
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    },
                    leadingContent = {
                      Icon(
                              deviceIcon(device.type),
                              contentDescription = device.name,
                              tint =
                                      if (isActive) MaterialTheme.colorScheme.primary
                                      else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    },
                    trailingContent = {
                      if (isActive) {
                        Icon(
                                AppIcons.Check,
                                contentDescription = "Active",
                                tint = MaterialTheme.colorScheme.primary,
                        )
                      }
                    },
                    modifier = Modifier.clickable {
                      onDeviceSelected(device)
                    },
                    colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                    ),
            )
          }
        }
      }

      if (devices.isEmpty() && !isScanning) {
        Box(
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
        ) {
          Text(
                  "No audio devices found",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (devices.isEmpty() && isScanning) {
        Box(
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(Modifier.size(32.dp))
        }
      }
    }
  }
}

/** Short description for each device based on connection type. */
private fun deviceSubtitle(device: AudioOutputDevice): String {
  if (device.routeId != null) {
    return when {
      device.routeId.startsWith("sonos:") -> "Sonos · UPnP"
      else -> "Network · MediaRouter"
    }
  }
  return when (device.type) {
    DeviceCategory.BUILTIN -> "Phone speaker"
    DeviceCategory.WIRED -> "Wired connection"
    DeviceCategory.BLUETOOTH -> "Bluetooth audio"
    DeviceCategory.WIFI -> "Wi-Fi"
    DeviceCategory.USB -> "USB audio"
    DeviceCategory.HDMI -> "HDMI output"
    DeviceCategory.OTHER -> "External device"
  }
}

@Composable
private fun deviceIcon(category: DeviceCategory): ImageVector =
        when (category) {
          DeviceCategory.BUILTIN -> AppIcons.Phone
          DeviceCategory.WIRED -> AppIcons.Headphones
          DeviceCategory.BLUETOOTH -> AppIcons.Bluetooth
          DeviceCategory.WIFI -> AppIcons.Wifi
          DeviceCategory.USB -> AppIcons.Usb
          DeviceCategory.HDMI -> AppIcons.Tv
          DeviceCategory.OTHER -> AppIcons.SpeakerGroup
        }
