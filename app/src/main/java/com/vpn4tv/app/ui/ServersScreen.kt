package com.vpn4tv.app.ui

import android.content.Context
import android.util.Log
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpn4tv.app.R
import com.vpn4tv.app.bg.BoxService
import com.vpn4tv.app.constant.Status
import com.vpn4tv.app.ui.theme.LocalStateColors
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.vpn4tv.app.ui.theme.Aurora
import com.vpn4tv.app.ui.theme.glass
import com.vpn4tv.app.utils.CommandClient
import io.nekohasekai.libbox.OutboundGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.tv.material3.Icon as TvIcon
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Text as TvText

@Composable
fun ServersScreen(onBack: (() -> Unit)?) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // -PuiOnly: a build to look at, where the core cannot run, would show an
    // empty list and the layout could not be checked at all. Every real build
    // has BuildConfig.UI_ONLY = false, so this is nothing but a screenshot aid.
    var groups by remember { mutableStateOf(if (com.vpn4tv.app.BuildConfig.UI_ONLY) demoGroups() else emptyList()) }
    // The server each automatic group ("auto") is on now.
    var autoPicks by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isTestRunning by remember { mutableStateOf(false) }
    // TV: the row in focus, whose country the background shows.
    var focusedTag by remember { mutableStateOf<String?>(null) }

    val commandClient = remember {
        CommandClient(
            scope,
            listOf(CommandClient.ConnectionType.Groups),
            object : CommandClient.Handler {
                override fun updateGroups(newGroups: MutableList<OutboundGroup>) {
                    autoPicks = newGroups.filter { it.type == "urltest" }.associate { it.tag to it.selected }
                    // Only show selector groups (skip internal urltest)
                    groups = newGroups
                        .filter { it.type == "selector" }
                        .map { group ->
                            val items = mutableListOf<ServerItem>()
                            val itemIter = group.items
                            while (itemIter.hasNext()) {
                                val item = itemIter.next()
                                items.add(ServerItem(tag = item.tag, type = item.type, delay = item.urlTestDelay.toInt()))
                            }
                            GroupData(tag = group.tag, type = group.type, selected = group.selected, items = items)
                        }
                }
            }
        )
    }

    // The core's command server runs only with the VPN: connecting while the
    // VPN is off blocks the main thread for seconds (the screen also opens
    // from an app shortcut, VPN off). Without groups the screen asks to connect.
    val status by BoxService.globalStatus.observeAsState(Status.Stopped)
    LaunchedEffect(status) {
        if (status == Status.Started) {
            commandClient.connect()
        } else if (status == Status.Stopped) {
            commandClient.disconnect()
            groups = if (com.vpn4tv.app.BuildConfig.UI_ONLY) demoGroups() else emptyList()
        }
    }
    DisposableEffect(Unit) { onDispose { commandClient.disconnect() } }

    val select: (GroupData, ServerItem) -> Unit = { group, server ->
        scope.launch(Dispatchers.IO) {
            try {
                selectServer(group.tag, server.tag, previous = group.selected)
                // Remember selection
                saveSelectedServer(context, server.tag)
                Log.d("Servers", "Selected ${server.tag} in ${group.tag}")
            } catch (e: Exception) {
                Log.e("Servers", "select failed: ${e.message}")
            }
        }
    }

    val testAll: () -> Unit = {
        if (!isTestRunning) {
            isTestRunning = true
            scope.launch(Dispatchers.IO) {
                groups.filter { it.type == "urltest" || it.type == "selector" }.forEach { group ->
                    try {
                        val client = io.nekohasekai.libbox.Libbox.newStandaloneCommandClient()
                        client.urlTest(group.tag)
                        client.disconnect()
                    } catch (e: Exception) {
                        Log.w("Servers", "urlTest ${group.tag}: ${e.message}")
                    }
                }
                // Wait for results to propagate
                delay(2000)
                withContext(Dispatchers.Main) { isTestRunning = false }
            }
        }
    }

    // TV: behind the list, the country of the row in focus (before any, of
    // the server in use); "auto" shows where it is connected now.
    if (Device.isTv) {
        val tag = focusedTag ?: groups.firstOrNull()?.selected
        val country = tag?.let { serverCountry(autoPicks[it] ?: it) }
        Box(Modifier.fillMaxSize()) {
            CountryBackdrop(country)
            ServersList(onBack, groups, isTestRunning, testAll, autoPicks, onFocused = { focusedTag = it }, onSelect = select)
        }
    } else {
        ServersList(onBack, groups, isTestRunning, testAll, autoPicks, onFocused = {}, onSelect = select)
    }
}

/** The list of servers under the screen's title; the refresh button tests them all. */
@Composable
private fun ServersList(
    onBack: (() -> Unit)?,
    groups: List<GroupData>,
    isTestRunning: Boolean,
    testAll: () -> Unit,
    autoPicks: Map<String, String>,
    onFocused: (String) -> Unit,
    onSelect: (GroupData, ServerItem) -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.title_servers),
        onBack = onBack,
        collapsingTopBar = true,
        actions = {
            // Nothing to test until the tunnel lists its servers.
            if (groups.isNotEmpty()) {
                val testing: @Composable () -> Unit = {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
                if (Device.isTv) {
                    TvIconButton(onClick = testAll) {
                        if (isTestRunning) testing() else TvIcon(Icons.Default.Refresh, stringResource(R.string.action_test_all))
                    }
                } else {
                    IconButton(onClick = testAll) {
                        if (isTestRunning) testing() else Icon(Icons.Default.Refresh, stringResource(R.string.action_test_all))
                    }
                }
            }
        },
    ) { padding ->
        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (Device.isTv) {
                    // Nothing to list until the tunnel runs: said on a card of
                    // its own instead of one grey line in the middle.
                    TvPanel(containerColor = Aurora.GlassFill) {
                        Column(
                            Modifier.padding(horizontal = 34.dp, vertical = 28.dp).widthIn(max = 460.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            TvIcon(
                                Icons.Default.CloudOff, null,
                                tint = Aurora.Ink3, modifier = Modifier.size(40.dp),
                            )
                            Spacer(Modifier.height(14.dp))
                            TvText(
                                stringResource(R.string.servers_empty),
                                style = TvMaterialTheme.typography.titleMedium,
                                color = Aurora.Ink, textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            TvText(
                                stringResource(R.string.aurora_servers_empty_hint),
                                style = TvMaterialTheme.typography.labelSmall,
                                color = Aurora.Ink3, textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    Text(
                        stringResource(R.string.servers_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp,
                    )
                }
            }
            return@ScreenScaffold
        }
        val rows: LazyListScope.() -> Unit = {
            groups.forEach { group ->
                items(group.items, key = { "${group.tag}_${it.tag}" }) { server ->
                    ServerRow(
                        server = server,
                        isSelected = server.tag == group.selected,
                        onFocused = { onFocused(server.tag) },
                        onClick = { onSelect(group, server) },
                    )
                }
            }
        }
        if (Device.isTv) {
            // The list and, beside it, what is running now with the way to
            // re-test everything — the layout the redesign asks for on a
            // 960 × 540 dp canvas, where one long column wastes the width.
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = rows,
                )
                ServersRail(
                    groups = groups,
                    autoPicks = autoPicks,
                    isTestRunning = isTestRunning,
                    onTestAll = testAll,
                )
            }
            return@ScreenScaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(0.dp),
            content = rows,
        )
    }
}

/** What runs now and the way to re-test it, beside the server list (TV). */
@Composable
private fun ServersRail(
    groups: List<GroupData>,
    autoPicks: Map<String, String>,
    isTestRunning: Boolean,
    onTestAll: () -> Unit,
) {
    val type = TvMaterialTheme.typography
    val group = groups.firstOrNull()
    val current = group?.items?.firstOrNull { it.tag == group.selected }
    val name = current?.tag ?: group?.selected ?: "—"
    val country = serverCountry(autoPicks[group?.tag] ?: name)
    Column(
        Modifier.width(340.dp).padding(start = 26.dp).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TvPanel(containerColor = Aurora.GlassFill) {
            Column(Modifier.padding(24.dp)) {
                TvText(stringResource(R.string.aurora_now_selected), style = type.labelSmall, color = Aurora.Ink3)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (country != null) {
                        FlagPlate(country, 48.dp)
                        Spacer(Modifier.width(16.dp))
                    }
                    TvText(
                        name, style = type.titleMedium, fontWeight = FontWeight.Bold, color = Aurora.Ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (current != null) {
                    Spacer(Modifier.height(12.dp))
                    DelayPill(current.delay)
                }
                Spacer(Modifier.height(18.dp))
                TvButton(onClick = onTestAll, fillWidth = true, minHeight = 56.dp) {
                    if (isTestRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        TvText(stringResource(R.string.action_test_all), style = type.labelMedium)
                    }
                }
                Spacer(Modifier.height(6.dp))
                TvText(
                    stringResource(R.string.aurora_test_all_hint),
                    style = type.labelSmall, color = Aurora.Ink3,
                )
            }
        }
        TvPanel(containerColor = Aurora.GlassFill) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                TvText(stringResource(R.string.aurora_in_this_key), style = type.labelSmall, color = Aurora.Ink2)
                Spacer(Modifier.weight(1f))
                TvText(
                    pluralStringResource(R.plurals.aurora_servers, groups.sumOf { it.items.size }, groups.sumOf { it.items.size }),
                    style = type.labelMedium, fontWeight = FontWeight.Bold, color = Aurora.Ink,
                )
            }
        }
    }
}

/** The country's flag on a plate of its own: one shape for a row and for the rail. */
@Composable
private fun FlagPlate(country: String, size: Dp) {
    val flag = remember(country) { flagEmoji(country).takeIf(::canDrawEmoji) }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 3.4f)).background(Aurora.GlassFillStrong),
        contentAlignment = Alignment.Center,
    ) {
        if (flag != null) {
            Text(flag, fontSize = with(LocalDensity.current) { (size * 0.52f).toSp() }, maxLines = 1)
        } else {
            TvText(
                country.take(2).uppercase(),
                style = TvMaterialTheme.typography.labelSmall, color = Aurora.Ink2,
            )
        }
    }
}

/** The delay as a pill: the dot's colour says how good it is, the number how much. */
@Composable
private fun DelayPill(delay: Int) {
    val state = LocalStateColors.current
    val color = when {
        delay == 0 -> Aurora.Ink3
        delay < 0 -> state.danger
        delay < 300 -> state.fast
        delay < 600 -> state.medium
        else -> state.slow
    }
    val text = when {
        delay == 0 -> "—"
        delay < 0 -> "✕"
        else -> "$delay ${stringResource(R.string.unit_ms)}"
    }
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(Aurora.GlassFillStrong)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(9.dp))
        TvText(text, style = TvMaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Medium)
    }
}

/**
 * The selected server carries a check mark; on TV the outline is the focus
 * only. For TalkBack a row is one of a set, as a radio button, on a phone and
 * on TV alike: the server, "selected" or not, what a press does.
 */
@Composable
private fun ServerRow(server: ServerItem, isSelected: Boolean, onFocused: () -> Unit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tv = Device.isTv
    val mark: @Composable () -> Unit = {
        Box(Modifier.width(32.dp)) {
            if (isSelected) {
                Icon(
                    // The row itself says "selected", the mark is only seen.
                    Icons.Default.Check, null,
                    tint = LocalStateColors.current.connected, modifier = Modifier.size(22.dp),
                )
            }
        }
    }
    if (tv) {
        // Aurora Glass: a card per server — the country's flag on a plate, the
        // name over its protocol, the delay as a pill whose dot carries the
        // colour. The list sits on the country backdrop, so the card is glass
        // rather than a solid block.
        val type = TvMaterialTheme.typography
        val country = remember(server.tag) { serverCountry(server.tag) }
        Box(Modifier.glass(18.dp)) {
            TvRow(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) onFocused() }
                    .semantics { role = Role.RadioButton },
                shape = RoundedCornerShape(18.dp),
            ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (country != null) {
                    FlagPlate(country, 48.dp)
                    Spacer(Modifier.width(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    TvText(
                        server.tag, style = type.titleMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) Aurora.Ink else Aurora.Ink2,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (server.type.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        TvText(server.type, style = type.labelSmall, color = Aurora.Ink3)
                    }
                }
                if (isSelected) {
                    Spacer(Modifier.width(14.dp))
                    TvIcon(
                        Icons.Default.Check, null,
                        tint = LocalStateColors.current.connected, modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(18.dp))
                DelayPill(server.delay)
                    Spacer(Modifier.width(12.dp))
                    TvIcon(Icons.Default.ChevronRight, null, tint = Aurora.Ink3, modifier = Modifier.size(22.dp))
                }
            }
        }
        return
    }
    ListItem(
        // One of the list, as a radio button: TalkBack says which server is
        // selected and what a tap does. No wider than a readable column.
        modifier = Modifier.fillMaxWidth().readableWidth(ContentWidth.list)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
        leadingContent = mark,
        headlineContent = { Text(server.tag) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(server.type, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                DelayText(server.delay, 14.sp)
            }
        },
    )
}

@Composable
private fun DelayText(delay: Int, size: androidx.compose.ui.unit.TextUnit) {
    val state = LocalStateColors.current
    val text = when {
        delay == 0 -> "—"
        delay < 0 -> "✕"
        else -> "$delay ${stringResource(R.string.unit_ms)}"
    }
    val color = when {
        delay == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
        delay < 0 -> state.danger
        delay < 300 -> state.fast
        delay < 600 -> state.medium
        else -> state.slow
    }
    if (Device.isTv) TvText(text, style = TvMaterialTheme.typography.bodyMedium, color = color)
    else Text(text, fontSize = size, color = color)
}

/**
 * TV: the flag of a server's country, large and faint, behind the whole
 * screen; it changes as the focus moves from row to row (Google's TV app
 * checklist: "Change the background image as users browse through
 * content"). Nothing for a server whose name gives no country, or where the
 * font has no such flag. Only a picture: TalkBack skips it.
 */
@Composable
private fun CountryBackdrop(country: String?) {
    val flag = remember(country) { country?.let(::flagEmoji)?.takeIf(::canDrawEmoji) }
    Crossfade(targetState = flag, animationSpec = tween(durationMillis = 450), label = "countryBackdrop") { shown ->
        if (shown != null) {
            Box(
                Modifier.fillMaxSize().clearAndSetSemantics {},
                contentAlignment = Alignment.CenterEnd,
            ) {
                // In dp, whatever the font scale: a picture, not text to read.
                val size = with(LocalDensity.current) { BACKDROP_FLAG.toSp() }
                Text(
                    shown,
                    fontSize = size,
                    lineHeight = size,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.offset(x = BACKDROP_FLAG / 6)
                        .graphicsLayer { alpha = BACKDROP_ALPHA; compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            // Its left side fades out: no edge drawn across the rows.
                            drawRect(
                                Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.Black),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
            }
        }
    }
}

private val BACKDROP_FLAG = 420.dp
private const val BACKDROP_ALPHA = 0.12f

/** Whether the device's fonts draw [emoji] as one picture (an old TV may lack a flag). */
private fun canDrawEmoji(emoji: String): Boolean =
    runCatching { android.graphics.Paint().hasGlyph(emoji) }.getOrDefault(false)

data class GroupData(
    val tag: String,
    val type: String,
    val selected: String,
    val items: List<ServerItem>
)

data class ServerItem(
    val tag: String,
    val type: String,
    val delay: Int,
)

/**
 * Puts [server] into the selector [group] of the running core and, when that changes the pick ([previous]: the
 * server picked before, null if unknown), closes the connections already open. The core leaves an open connection
 * on the server it was opened through, so after a switch a browser went on through the old server (support chat
 * 2026-11-17: Gemini kept answering with the old server's country while the client tried server after server).
 * Apps reconnect at once, through the new server; a download or a stream breaks at the moment of the switch.
 * Blocks: call it off the main thread.
 */
fun selectServer(group: String, server: String, previous: String?) {
    val client = io.nekohasekai.libbox.Libbox.newStandaloneCommandClient()
    try {
        client.selectOutbound(group, server)
        if (previous != server) {
            try {
                client.closeConnections()
            } catch (e: Exception) {
                Log.w("Servers", "open connections not closed after the switch: ${e.message}")
            }
        }
    } finally {
        client.disconnect()
    }
}

private const val PREFS_NAME = "server_selection"
private const val LEGACY_KEY = "selected_server"

private fun selectedServerKey(): String {
    val pid = com.vpn4tv.app.database.Settings.selectedProfile
    return "selected_server_$pid"
}

/** One-shot migration: drop the pre-multi-profile key. Idempotent. */
fun migrateLegacySelectedServer(context: Context) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    if (prefs.contains(LEGACY_KEY)) {
        prefs.edit().remove(LEGACY_KEY).apply()
    }
}

fun saveSelectedServer(context: Context, serverTag: String) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit().putString(selectedServerKey(), serverTag).apply()
}

fun getSavedServer(context: Context): String? {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(selectedServerKey(), null)
}

fun clearSavedServer(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit().remove(selectedServerKey()).apply()
}

/** Servers as the screenshot build shows them: names, protocols and delays a real key would give. */
private fun demoGroups(): List<GroupData> {
    val items = listOf(
        ServerItem("NL2 · Amsterdam Reality", "VLESS · XTLS Vision", 42),
        ServerItem("DE3 · Frankfurt CDN", "VLESS · WebSocket + TLS", 61),
        ServerItem("FI1 · Helsinki Hysteria2", "hy2 · for poor links", 78),
        ServerItem("SE4 · Stockholm WireGuard", "wireguard", 96),
        ServerItem("FR2 · Paris Trojan", "trojan + gRPC", 124),
        ServerItem("JP1 · Tokyo Trojan", "trojan + gRPC", 190),
        ServerItem("SG2 · Singapore Shadowsocks", "SIP002 · outline", 210),
        ServerItem("US39 · New York vmess", "vmess · ws", -1),
    )
    return listOf(
        GroupData("auto", "urltest", "NL2 · Amsterdam Reality", items),
        GroupData("Manual", "selector", "FI1 · Helsinki Hysteria2", items),
    )
}
