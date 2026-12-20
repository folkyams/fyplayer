package com.convx.music.ui.tv

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.convx.music.BuildConfig
import com.convx.music.constants.DarkModeKey
import com.convx.music.constants.EnableLastFMScrobblingKey
import com.convx.music.constants.FyAllowedExtensionsKey
import com.convx.music.constants.FyAutoFetchOnlineLyricsKey
import com.convx.music.constants.FyAutoSyncIntervalHoursKey
import com.convx.music.constants.FyDynamicArtworkTintKey
import com.convx.music.constants.FyEnableFtpBackendKey
import com.convx.music.constants.FyLastFmApiKeyKey
import com.convx.music.constants.FyLastFmSecretKey
import com.convx.music.constants.FyReadAheadBufferKbKey
import com.convx.music.constants.LastFMSessionKey
import com.convx.music.constants.LastFMUseNowPlaying
import com.convx.music.constants.LastFMUsernameKey
import com.convx.music.constants.ListenBrainzEnabledKey
import com.convx.music.constants.ListenBrainzTokenKey
import com.convx.music.constants.PureBlackKey
import com.convx.music.constants.ScrobbleDelayPercentKey
import com.convx.music.constants.ScrobbleDelaySecondsKey
import com.convx.music.constants.SelectedThemeColorKey
import com.convx.music.core.updater.GitHubReleaseSource
import com.convx.music.core.updater.UpdatePhase
import com.convx.music.native.FyNativeAccelerator
import com.convx.music.network.NetworkSyncWorker
import com.convx.music.ui.screens.settings.DarkMode
import com.convx.music.ui.screens.settings.ListenBrainzManager
import com.convx.music.utils.NetworkLibraryImporter
import com.convx.music.utils.rememberPreference
import com.convx.music.viewmodels.NetworkStorageViewModel
import com.convx.music.viewmodels.UpdateViewModel
import com.convx.storage.domain.NetworkProtocol
import com.convx.storage.domain.NetworkServer
import com.music.lastfm.LastFM
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

enum class TvSettingsCategory(val label: String, val icon: ImageVector) {
    SERVERS("Servers & Storage", Icons.Rounded.Dns),
    LIBRARY_SYNC("Library & Sync", Icons.Rounded.Sync),
    PLAYBACK_EQ("Playback & Equalizer", Icons.Rounded.Equalizer),
    LYRICS("Lyrics", Icons.Rounded.Lyrics),
    SCROBBLING("Scrobbling", Icons.Rounded.Album),
    APPEARANCE("Appearance & Themes", Icons.Rounded.Palette),
    UPDATES("Updates & About", Icons.Rounded.SystemUpdate),
}

private val AccentPresets = listOf(
    Color(0xFF1DB954), // Spotify Green
    Color(0xFF3B82F6), // Electric Blue
    Color(0xFFEF4444), // Crimson
    Color(0xFFA855F7), // Violet
    Color(0xFFF59E0B), // Amber
    Color(0xFF14B8A6), // Teal
    Color(0xFFF43F5E), // Rose
    Color(0xFFE5E7EB), // Pure Silver
)

/**
 * Clean two-pane Android TV Settings screen with all 7 requested categories.
 */
@Composable
fun TvSettingsScreen(
    palette: TvPalette,
    initialCategory: TvSettingsCategory = TvSettingsCategory.SERVERS,
    onOpenFullEqualizer: () -> Unit,
    onOpenLyricsSettings: () -> Unit,
    networkViewModel: NetworkStorageViewModel = koinViewModel(),
    updateViewModel: UpdateViewModel = koinViewModel(),
    modifier: Modifier = Modifier,
) {
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 32.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        // Left category pane
        Column(
            modifier = Modifier
                .width(260.dp)
                .fillMaxHeight(),
        ) {
            Text(
                text = "Settings",
                fontFamily = FyInterFont,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                color = palette.textPrimary,
                modifier = Modifier.padding(bottom = 16.dp, start = 4.dp),
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TvSettingsCategory.entries) { cat ->
                    val selected = cat == selectedCategory
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (selected) palette.surfaceElevated else Color.Transparent, RoundedCornerShape(14.dp))
                            .tvFocusSurface(
                                shape = RoundedCornerShape(14.dp),
                                focusedColor = palette.focusRing,
                                onClick = { selectedCategory = cat },
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = cat.icon,
                            contentDescription = cat.label,
                            tint = if (selected) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = cat.label,
                            fontFamily = FyInterFont,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 14.sp,
                            color = if (selected) palette.textPrimary else palette.textSecondary,
                        )
                    }
                }
            }
        }

        // Right detail pane
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(palette.surface, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            when (selectedCategory) {
                TvSettingsCategory.SERVERS -> ServersPane(palette, networkViewModel)
                TvSettingsCategory.LIBRARY_SYNC -> LibrarySyncPane(palette)
                TvSettingsCategory.PLAYBACK_EQ -> PlaybackEqPane(palette, networkViewModel, onOpenFullEqualizer)
                TvSettingsCategory.LYRICS -> LyricsPane(palette, onOpenLyricsSettings)
                TvSettingsCategory.SCROBBLING -> LastFmPane(palette)
                TvSettingsCategory.APPEARANCE -> AppearancePane(palette)
                TvSettingsCategory.UPDATES -> UpdatesAboutPane(palette, updateViewModel)
            }
        }
    }
}

@Composable
private fun PaneHeading(title: String, subtitle: String, palette: TvPalette) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontFamily = FyInterFont, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.textPrimary)
        Text(subtitle, fontFamily = FyInterFont, fontSize = 13.sp, color = palette.textSecondary)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: TvPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated, RoundedCornerShape(14.dp))
            .tvFocusSurface(shape = RoundedCornerShape(14.dp), focusedColor = palette.focusRing, onClick = { onCheckedChange(!checked) })
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
            Text(subtitle, fontFamily = FyInterFont, fontSize = 12.sp, color = palette.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsPillButton(
    label: String,
    selected: Boolean,
    palette: TvPalette,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        fontFamily = FyInterFont,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = if (selected) Color.Black else palette.textPrimary,
        modifier = Modifier
            .background(if (selected) palette.accent else palette.surfacePill, RoundedCornerShape(999.dp))
            .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

@Composable
private fun ServersPane(palette: TvPalette, viewModel: NetworkStorageViewModel) {
    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val busyId by viewModel.busyId.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val (ftpEnabled, setFtpEnabled) = rememberPreference(FyEnableFtpBackendKey, defaultValue = false)
    var showAdd by remember { mutableStateOf(false) }

    PaneHeading("Servers & Storage", "Connect SMB 2/3, Navidrome / Subsonic, WebDAV, and FTP/FTPS libraries.", palette)

    status?.let { msg ->
        Text(
            text = msg,
            fontFamily = FyInterFont,
            fontSize = 13.sp,
            color = palette.accent,
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceElevated, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .background(palette.accent, RoundedCornerShape(999.dp))
                .tvFocusSurface(shape = RoundedCornerShape(999.dp), focusedColor = palette.focusRing, onClick = { showAdd = true })
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add server", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.Black)
        }
    }

    SettingsToggleRow(
        title = "Enable FTP / FTPS backend",
        subtitle = "Optional Apache Commons Net backend for legacy FTP music servers.",
        checked = ftpEnabled,
        palette = palette,
        onCheckedChange = {
            setFtpEnabled(it)
            viewModel.setFtpEnabled(it)
        },
    )

    if (servers.isEmpty()) {
        Text("No servers configured yet.", fontFamily = FyInterFont, fontSize = 14.sp, color = palette.textSecondary)
    } else {
        servers.forEach { server ->
            val protoLabel = when (server.protocol) {
                NetworkProtocol.SMB -> "SMB 2/3"
                NetworkProtocol.SUBSONIC -> "Navidrome / Subsonic"
                NetworkProtocol.WEBDAV -> "WebDAV"
                NetworkProtocol.FTP -> if ((server as? NetworkServer.Ftp)?.useFtps == true) "FTPS" else "FTP"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceElevated, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(server.name, fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = palette.textPrimary)
                        Text("$protoLabel  •  ${server.address}", fontFamily = FyInterFont, fontSize = 12.sp, color = palette.textSecondary)
                    }
                    if (busyId == server.id) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsPillButton("Test", false, palette) { viewModel.test(server) }
                    SettingsPillButton("Scan", true, palette) { viewModel.scan(server) }
                    SettingsPillButton("Remove", false, palette) { viewModel.delete(server) }
                }
            }
        }
    }

    if (showAdd) {
        AddTvServerDialog(
            ftpEnabled = ftpEnabled,
            palette = palette,
            onDismiss = { showAdd = false },
            onSave = { proto, name, addr, user, pass, domain, legacy, ftps ->
                viewModel.addOrUpdate(
                    protocol = proto,
                    name = name,
                    address = addr,
                    user = user,
                    password = pass,
                    domain = domain,
                    useLegacyAuth = legacy,
                    useFtps = ftps,
                    passiveMode = true,
                )
                showAdd = false
            },
        )
    }
}

@Composable
private fun AddTvServerDialog(
    ftpEnabled: Boolean,
    palette: TvPalette,
    onDismiss: () -> Unit,
    onSave: (NetworkProtocol, String, String, String, String, String, Boolean, Boolean) -> Unit,
) {
    var protocol by remember { mutableStateOf(NetworkProtocol.SMB) }
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var legacyAuth by remember { mutableStateOf(false) }
    var useFtps by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(520.dp)
                .background(palette.surface, RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Add Music Server", fontFamily = FyInterFont, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = palette.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = buildList {
                    add(NetworkProtocol.SMB to "SMB")
                    add(NetworkProtocol.SUBSONIC to "Navidrome")
                    add(NetworkProtocol.WEBDAV to "WebDAV")
                    if (ftpEnabled) add(NetworkProtocol.FTP to "FTP/FTPS")
                }
                options.forEach { (proto, label) ->
                    SettingsPillButton(label, protocol == proto, palette) { protocol = proto }
                }
            }
            OutlinedTextField(name, { name = it }, label = { Text("Server name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                address, { address = it },
                label = {
                    Text(
                        when (protocol) {
                            NetworkProtocol.SMB -> "smb://192.168.1.10/music"
                            NetworkProtocol.SUBSONIC -> "https://navidrome.example.com"
                            NetworkProtocol.WEBDAV -> "https://nas.example.com/music"
                            NetworkProtocol.FTP -> "ftp://192.168.1.10:21/music"
                        },
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(user, { user = it }, label = { Text("Username (leave blank for guest)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                password, { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            if (protocol == NetworkProtocol.SMB) {
                OutlinedTextField(domain, { domain = it }, label = { Text("Domain (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            if (protocol == NetworkProtocol.SUBSONIC) {
                SettingsToggleRow("Legacy password auth", "Off uses salted MD5 token (recommended).", legacyAuth, palette) { legacyAuth = it }
            }
            if (protocol == NetworkProtocol.FTP) {
                SettingsToggleRow("Use explicit FTPS (TLS)", "Encrypt FTP control & data connections.", useFtps, palette) { useFtps = it }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SettingsPillButton("Cancel", false, palette, onDismiss)
                Spacer(Modifier.width(10.dp))
                SettingsPillButton("Save & Test", true, palette) {
                    if (name.isNotBlank() && address.isNotBlank()) {
                        onSave(protocol, name, address, user, password, domain, legacyAuth, useFtps)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibrarySyncPane(palette: TvPalette) {
    val context = LocalContext.current
    val syncStatus by NetworkSyncWorker.status.collectAsStateWithLifecycle()
    val (intervalHours, setIntervalHours) = rememberPreference(FyAutoSyncIntervalHoursKey, defaultValue = 6)
    val (extensions, setExtensions) = rememberPreference(FyAllowedExtensionsKey, defaultValue = NetworkLibraryImporter.DEFAULT_EXTENSIONS)

    PaneHeading("Library & Sync", "Incremental multi-server indexing without duplicating existing tracks.", palette)

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SettingsPillButton(if (syncStatus.syncing) "Syncing…" else "Rescan all now", true, palette) {
            NetworkSyncWorker.triggerManualSync(context)
        }
        syncStatus.lastError?.let {
            Text(it, fontFamily = FyInterFont, fontSize = 12.sp, color = Color(0xFFF87171))
        }
    }

    Text("Auto-sync interval", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to "Off", 1 to "1h", 6 to "6h", 12 to "12h", 24 to "24h").forEach { (h, label) ->
            SettingsPillButton(label, intervalHours == h, palette) {
                setIntervalHours(h)
                NetworkSyncWorker.schedulePeriodic(context, h)
            }
        }
    }

    Text("File extensions filter", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
    OutlinedTextField(
        value = extensions,
        onValueChange = setExtensions,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PlaybackEqPane(
    palette: TvPalette,
    networkViewModel: NetworkStorageViewModel,
    onOpenFullEqualizer: () -> Unit,
) {
    val (readAheadKb, setReadAheadKb) = rememberPreference(FyReadAheadBufferKbKey, defaultValue = 512)

    PaneHeading("Playback & Equalizer", "Audio engine tuning and lossless FLAC read-ahead buffering for SMB/FTP.", palette)

    Text("Network read-ahead buffer (lossless FLAC)", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to "Off", 256 to "256 KB", 512 to "512 KB", 1024 to "1 MB", 2048 to "2 MB", 4096 to "4 MB").forEach { (kb, label) ->
            SettingsPillButton(label, readAheadKb == kb, palette) {
                setReadAheadKb(kb)
                networkViewModel.setReadAheadBufferKb(kb)
            }
        }
    }

    SettingsPillButton("Open Parametric Equalizer", true, palette, onOpenFullEqualizer)
}

@Composable
private fun LyricsPane(palette: TvPalette, onOpenLyricsSettings: () -> Unit) {
    val (autoFetch, setAutoFetch) = rememberPreference(FyAutoFetchOnlineLyricsKey, defaultValue = true)
    PaneHeading("Lyrics", "Auto-fetch synced and plain lyrics from LRCLIB & Convx providers when missing.", palette)
    SettingsToggleRow(
        title = "Auto-fetch online lyrics",
        subtitle = "Automatically query LRCLIB and fallback providers when embedded or server lyrics are missing.",
        checked = autoFetch,
        palette = palette,
        onCheckedChange = setAutoFetch,
    )
    SettingsPillButton("Configure Providers & Synced Style", false, palette, onOpenLyricsSettings)
}

@Composable
private fun LastFmPane(palette: TvPalette) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ListenBrainz (free, zero API key required)
    val (lbEnabled, setLbEnabled) = rememberPreference(ListenBrainzEnabledKey, false)
    val (lbTokenSaved, setLbTokenSaved) = rememberPreference(ListenBrainzTokenKey, "")
    var lbTokenInput by remember(lbTokenSaved) { mutableStateOf(lbTokenSaved) }
    var lbStatus by remember { mutableStateOf<String?>(null) }

    // Last.fm (supports built-in BuildConfig keys OR user-supplied API Key + Secret)
    var username by rememberPreference(LastFMUsernameKey, "")
    var session by rememberPreference(LastFMSessionKey, "")
    val (customApiKey, setCustomApiKey) = rememberPreference(FyLastFmApiKeyKey, "")
    val (customSecret, setCustomSecret) = rememberPreference(FyLastFmSecretKey, "")
    val (scrobbleEnabled, setScrobbleEnabled) = rememberPreference(EnableLastFMScrobblingKey, false)
    val (nowPlaying, setNowPlaying) = rememberPreference(LastFMUseNowPlaying, true)
    val (delayPercent, setDelayPercent) = rememberPreference(ScrobbleDelayPercentKey, LastFM.DEFAULT_SCROBBLE_DELAY_PERCENT)
    val (delaySeconds, setDelaySeconds) = rememberPreference(ScrobbleDelaySecondsKey, 240)

    var apiKeyInput by remember(customApiKey) { mutableStateOf(customApiKey) }
    var secretInput by remember(customSecret) { mutableStateOf(customSecret) }
    var inputUser by remember { mutableStateOf(username) }
    var inputPass by remember { mutableStateOf("") }
    var loginMsg by remember { mutableStateOf<String?>(null) }

    fun applyLastFmKeys(): Boolean {
        val k = apiKeyInput.trim().ifEmpty { BuildConfig.LASTFM_API_KEY }
        val s = secretInput.trim().ifEmpty { BuildConfig.LASTFM_SECRET }
        if (k.isBlank() || s.isBlank()) {
            loginMsg = "Enter a Last.fm API Key and Secret first (or use ListenBrainz above — no key needed)."
            return false
        }
        setCustomApiKey(apiKeyInput.trim())
        setCustomSecret(secretInput.trim())
        LastFM.initialize(k, s)
        return true
    }

    PaneHeading("Scrobbling", "Track plays with ListenBrainz (no API key needed) or Last.fm.", palette)

    // --- ListenBrainz Section ---
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated, RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("ListenBrainz  •  Free, no API key required", fontFamily = FyInterFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textPrimary)
        Text("Get your free User Token from listenbrainz.org/settings/ and paste it below.", fontFamily = FyInterFont, fontSize = 12.sp, color = palette.textSecondary)
        SettingsToggleRow(
            title = "Enable ListenBrainz scrobbling",
            subtitle = "Submits Now Playing and finished listens automatically.",
            checked = lbEnabled,
            palette = palette,
            onCheckedChange = setLbEnabled,
        )
        OutlinedTextField(
            value = lbTokenInput,
            onValueChange = { lbTokenInput = it },
            label = { Text("ListenBrainz User Token") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingsPillButton("Save & Verify", true, palette) {
                val clean = lbTokenInput.trim()
                lbStatus = "Verifying…"
                scope.launch {
                    ListenBrainzManager.validateToken(clean).onSuccess { lbUser ->
                        setLbTokenSaved(clean)
                        setLbEnabled(true)
                        lbStatus = "Connected as $lbUser"
                    }.onFailure { err ->
                        lbStatus = "Failed: ${err.message ?: "invalid token"}"
                    }
                }
            }
            if (lbTokenSaved.isNotBlank()) {
                SettingsPillButton("Remove token", false, palette) {
                    setLbTokenSaved("")
                    setLbEnabled(false)
                    lbTokenInput = ""
                    lbStatus = "Token removed."
                }
            }
        }
        lbStatus?.let { Text(it, fontFamily = FyInterFont, fontSize = 13.sp, color = palette.accent) }
    }

    // --- Last.fm Section ---
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated, RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Last.fm", fontFamily = FyInterFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textPrimary)

        if (session.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Signed in as $username", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = palette.textPrimary)
                    Text("Last.fm session active", fontFamily = FyInterFont, fontSize = 12.sp, color = Color(0xFF22C55E))
                }
                SettingsPillButton("Log out", false, palette) {
                    session = ""
                    LastFM.sessionKey = null
                }
            }
        } else {
            Text(
                if (BuildConfig.LASTFM_API_KEY.isNotBlank() && BuildConfig.LASTFM_SECRET.isNotBlank())
                    "Built-in API keys detected — enter your username & password, or override with your own keys below."
                else
                    "Enter your Last.fm API Key & Secret (last.fm/api/account/create) to sign in.",
                fontFamily = FyInterFont,
                fontSize = 12.sp,
                color = palette.textSecondary,
            )
            OutlinedTextField(apiKeyInput, { apiKeyInput = it }, label = { Text("Last.fm API Key (optional if built-in)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                secretInput, { secretInput = it },
                label = { Text("Last.fm Shared Secret (optional if built-in)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(inputUser, { inputUser = it }, label = { Text("Last.fm username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                inputPass, { inputPass = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsPillButton("Sign in (Mobile Auth)", true, palette) {
                    if (!applyLastFmKeys()) return@SettingsPillButton
                    scope.launch(Dispatchers.IO) {
                        LastFM.getMobileSession(inputUser.trim(), inputPass).onSuccess { auth ->
                            username = auth.session.name
                            session = auth.session.key
                            LastFM.sessionKey = auth.session.key
                            loginMsg = "Signed in as ${auth.session.name}!"
                        }.onFailure { err ->
                            loginMsg = err.message ?: "Login failed"
                        }
                    }
                }
                SettingsPillButton("Web OAuth Login", false, palette) {
                    if (!applyLastFmKeys()) return@SettingsPillButton
                    scope.launch(Dispatchers.IO) {
                        LastFM.getToken().onSuccess { resp ->
                            val url = LastFM.getAuthUrl(resp.token)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                            loginMsg = "Approve access in browser, then return."
                        }.onFailure { loginMsg = it.message }
                    }
                }
            }
            loginMsg?.let { Text(it, fontFamily = FyInterFont, fontSize = 13.sp, color = palette.accent) }
        }

        SettingsToggleRow("Enable Last.fm scrobbling", "Submit played tracks to Last.fm automatically.", scrobbleEnabled, palette, setScrobbleEnabled)
        SettingsToggleRow("Update Now Playing", "Show current track live on your Last.fm profile.", nowPlaying, palette, setNowPlaying)

        Text("Scrobble threshold", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.25f to "25%", 0.50f to "50%", 0.75f to "75%").forEach { (pct, label) ->
                SettingsPillButton(label, delayPercent == pct, palette) { setDelayPercent(pct) }
            }
            SettingsPillButton("4 min cap", delaySeconds == 240, palette) { setDelaySeconds(240) }
        }
    }
}

@Composable
private fun AppearancePane(palette: TvPalette) {
    val (darkModeRaw, setDarkModeRaw) = rememberPreference(DarkModeKey, defaultValue = DarkMode.ON.name)
    val (pureBlack, setPureBlack) = rememberPreference(PureBlackKey, defaultValue = true)
    val (accentInt, setAccentInt) = rememberPreference(SelectedThemeColorKey, defaultValue = AccentPresets.first().toArgb())
    val (dynamicTint, setDynamicTint) = rememberPreference(FyDynamicArtworkTintKey, defaultValue = true)

    val currentMode = when {
        darkModeRaw == DarkMode.OFF.name -> FyThemeMode.LIGHT
        pureBlack -> FyThemeMode.AMOLED
        else -> FyThemeMode.DARK
    }

    PaneHeading("Appearance & Themes", "Tune FyPlayer for OLED / AMOLED TVs and living rooms.", palette)

    Text("Theme mode", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FyThemeMode.entries.forEach { mode ->
            val label = if (mode == FyThemeMode.AMOLED) "AMOLED (#000000)" else mode.label
            SettingsPillButton(label, currentMode == mode, palette) {
                when (mode) {
                    FyThemeMode.AMOLED -> { setDarkModeRaw(DarkMode.ON.name); setPureBlack(true) }
                    FyThemeMode.DARK -> { setDarkModeRaw(DarkMode.ON.name); setPureBlack(false) }
                    FyThemeMode.LIGHT -> { setDarkModeRaw(DarkMode.OFF.name); setPureBlack(false) }
                }
            }
        }
    }

    Text("Accent color", fontFamily = FyInterFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AccentPresets.forEach { color ->
            val active = color.toArgb() == accentInt
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(color, CircleShape)
                    .then(if (active) Modifier.border(2.dp, palette.textPrimary, CircleShape) else Modifier)
                    .tvFocusSurface(shape = CircleShape, focusedColor = palette.focusRing, onClick = { setAccentInt(color.toArgb()) }),
                contentAlignment = Alignment.Center,
            ) {
                if (active) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
            }
        }
    }

    SettingsToggleRow(
        title = "Album-art dynamic tinting",
        subtitle = "Softly tint the Continue listening card with the playing album's dominant color.",
        checked = dynamicTint,
        palette = palette,
        onCheckedChange = setDynamicTint,
    )
}

@Composable
private fun UpdatesAboutPane(palette: TvPalette, updateViewModel: UpdateViewModel) {
    val state by updateViewModel.state.collectAsStateWithLifecycle()
    val installedLabel = "${BuildConfig.VERSION_NAME}(${BuildConfig.BUILD_NUMBER.toString().padStart(2, '0')})"

    PaneHeading("Updates & About", "Updates are fetched exclusively from github.com/${GitHubReleaseSource.REPO_SLUG}.", palette)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated, RoundedCornerShape(14.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FyBrandWordmark(color = palette.textPrimary, fySize = 26.sp, playerSize = 18.sp)
        Text("Version $installedLabel  •  Build ${BuildConfig.BUILD_NUMBER}", fontFamily = FyInterFont, fontSize = 13.sp, color = palette.textSecondary)
        Text(
            "Rust accelerator: " + if (FyNativeAccelerator.isNativeLoaded) "Active (native)" else "Kotlin fallback",
            fontFamily = FyInterFont,
            fontSize = 12.sp,
            color = palette.accent,
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SettingsPillButton(
            label = if (state.phase == UpdatePhase.CHECKING) "Checking…" else "Check for updates",
            selected = true,
            palette = palette,
            onClick = { updateViewModel.check(manual = true) },
        )
        state.release?.let { rel ->
            SettingsPillButton("Download ${rel.version}(${rel.buildNumber.toString().padStart(2, '0')})", false, palette) {
                updateViewModel.download()
            }
        }
    }

    val statusText = when (state.phase) {
        UpdatePhase.CHECKING -> "Checking folkyams/fyplayer releases…"
        UpdatePhase.AVAILABLE -> state.release?.let { "Update ${it.version}(${it.buildNumber.toString().padStart(2, '0')}) available." } ?: "Update available."
        UpdatePhase.DOWNLOADING -> "Downloading update… ${((state.progress ?: 0f) * 100).toInt()}%"
        UpdatePhase.VERIFYING -> "Verifying APK…"
        UpdatePhase.READY -> "Update ready to install."
        UpdatePhase.FAILED -> "Could not check updates (${state.error?.name ?: "NETWORK"})."
        else -> "You're on the latest version ($installedLabel)."
    }
    Text(statusText, fontFamily = FyInterFont, fontSize = 13.sp, color = palette.textSecondary)
}
