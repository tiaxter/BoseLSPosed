package dev.tiaxter.bosepanel.ui

import android.bluetooth.BluetoothProfile
import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.tiaxter.bosepanel.BoseDevices
import dev.tiaxter.bosepanel.Product
import dev.tiaxter.bosepanel.R
import dev.tiaxter.bosepanel.bmap.Battery
import dev.tiaxter.bosepanel.bmap.HeadphonesState
import dev.tiaxter.bosepanel.bmap.LinkStatus
import dev.tiaxter.bosepanel.bmap.Mode
import dev.tiaxter.bosepanel.bmap.Peer

@Composable
fun DeviceScreen(vm: DeviceViewModel, onClose: () -> Unit) {
    val state by vm.state.collectAsState()
    val profiles by vm.profiles.collectAsState()
    val product = BoseDevices.product(state.productId, state.name)
    val name = state.name ?: product.name
    val savedColors by vm.colors.collectAsState()
    val chosen = vm.savedColor(state, savedColors)
    val color = product.shownColor(chosen, state.variant)
    val snackbar = remember { SnackbarHostState() }
    var equalizer by remember { mutableStateOf(false) }
    var choices by remember { mutableStateOf<ChoiceSheet?>(null) }
    var customizing by remember { mutableStateOf(false) }
    var unpairing by remember { mutableStateOf(false) }
    val ready = state.link == LinkStatus.READY
    val offline = state.link.offline

    val context = LocalContext.current
    LaunchedEffect(vm, context) { vm.messages.collect { snackbar.showSnackbar(context.getString(it)) } }

    Box(Modifier.fillMaxSize().background(pageColor)) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .systemBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (offline) 96.dp else 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Box {
                Hero(
                    product = product,
                    photo = color?.photo ?: product.photo,
                    name = name,
                    link = state.link,
                    battery = state.battery.takeIf { ready },
                    shape = vm.photoShape,
                    onShape = { vm.photoShape = it },
                    modifier = Modifier.padding(top = 36.dp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    RoundButton(R.drawable.ic_back, stringResource(R.string.back), onClose)
                    if (ready) RoundButton(R.drawable.ic_edit, stringResource(R.string.customize)) { customizing = true }
                }
            }
            when (state.link) {
                LinkStatus.CONNECTING, LinkStatus.LINKING -> Loading()
                LinkStatus.OFFLINE, LinkStatus.LINK_FAILED ->
                    ConnectCard(product.earbuds, failed = state.link == LinkStatus.LINK_FAILED, vm::linkDevice)
                LinkStatus.FAILED, LinkStatus.LOST -> Retry(state.link, vm::connect)
                LinkStatus.READY -> {
                    Modes(state, vm)
                    DirectNoise(state, vm)
                    MultipointGroup(state, vm)
                    SoundGroup(state, vm) { equalizer = true }
                    ControlsGroup(state, product, vm) { choices = it }
                    DeviceGroup(state, product, vm) { choices = it }
                }
            }
            if (!offline) {
                ConnectionGroup(profiles, vm)
                val colors = MaterialTheme.colorScheme
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BigButton(stringResource(R.string.disconnect), RoundedCornerShape(28.dp, 10.dp, 10.dp, 28.dp), colors.primary, colors.onPrimary, Modifier.weight(1f), R.drawable.ic_unlink) {
                        vm.disconnect(onClose)
                    }
                    if (ready && (state.hasPower || !product.earbuds)) {
                        BigButton(stringResource(R.string.power_off), RoundedCornerShape(10.dp), colors.secondaryContainer, colors.onSecondaryContainer, Modifier.weight(1f), R.drawable.ic_power) {
                            vm.powerOff(onClose)
                        }
                    }
                    BigButton(stringResource(R.string.delete), RoundedCornerShape(10.dp, 28.dp, 28.dp, 10.dp), colors.errorContainer, colors.onErrorContainer, Modifier.weight(1f), R.drawable.ic_delete) {
                        unpairing = true
                    }
                }
            }
        }
        if (offline && state.link != LinkStatus.LINKING) {
            PlainButton(
                stringResource(R.string.delete_from_phone),
                R.drawable.ic_delete,
                MaterialTheme.colorScheme.error,
                Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(bottom = 24.dp),
            ) { unpairing = true }
        }
        // Il contenuto che scorre non deve confondersi con l'ora e le icone di stato.
        Spacer(
            Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(pageColor.copy(alpha = 0.92f)),
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).systemBarsPadding())
    }

    if (equalizer && state.eq.isNotEmpty()) {
        EqualizerSheet(state.eq, state.revision, vm::setEq) { equalizer = false }
    }
    choices?.let { OptionsSheet(it) { choices = null } }
    // Senza connessione il nome non si può scrivere nelle cuffie: il pannello si chiude e non riappare da solo.
    LaunchedEffect(ready) { if (!ready) customizing = false }
    if (customizing && ready) {
        val known = product.knownColor(chosen, state.variant)
        CustomizeSheet(
            name = name,
            colors = product.colors,
            selected = known,
            onSave = { newName, newColor ->
                if (newName != name) vm.rename(newName)
                // Un colore solo riconosciuto non diventa una scelta.
                if (newColor != null && newColor != known) vm.setColor(newColor)
            },
        ) { customizing = false }
    }
    if (unpairing) UnpairDialog(name, { vm.unpair(onClose) }) { unpairing = false }
}

@Composable
private fun RoundButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(cardColor)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = label, tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Hero(
    product: Product,
    @DrawableRes photo: Int?,
    name: String,
    link: LinkStatus,
    battery: Battery?,
    shape: Int,
    onShape: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        ProductPhoto(photo, active = !link.offline, shape = shape, onShape = onShape, Modifier.size(240.dp))
        if (battery != null) BatteryRow(battery, Modifier.padding(top = 14.dp))
        Text(
            name,
            Modifier.padding(top = 10.dp, bottom = 8.dp),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        StatusPill(link)
    }
}

/** Stato della connessione: più bassa di un pulsante, perché non si tocca. */
@Composable
private fun StatusPill(link: LinkStatus) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (link) {
        LinkStatus.READY -> connectedColors
        LinkStatus.LINK_FAILED -> Pair(colors.error.copy(alpha = 0.16f).compositeOver(pageColor), colors.error)
        else -> Pair(colors.surfaceContainerHighest, colors.onSurfaceVariant)
    }
    Row(
        Modifier
            .heightIn(min = 28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .padding(start = 10.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Vuoto da scollegate: la differenza non dipende solo dal colore.
        val dot = when (link) {
            LinkStatus.OFFLINE -> Modifier.border(2.dp, foreground, CircleShape)
            LinkStatus.CONNECTING, LinkStatus.LINKING -> Modifier.background(colors.primary, CircleShape)
            else -> Modifier.background(foreground, CircleShape)
        }
        Box(Modifier.size(8.dp).then(dot))
        Text(
            when (link) {
                LinkStatus.CONNECTING -> stringResource(R.string.reading)
                LinkStatus.READY -> stringResource(R.string.connected)
                LinkStatus.FAILED, LinkStatus.LOST -> stringResource(R.string.unavailable)
                LinkStatus.LINKING -> stringResource(R.string.connecting)
                LinkStatus.OFFLINE, LinkStatus.LINK_FAILED -> stringResource(R.string.not_connected)
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = foreground,
        )
    }
}

/** Cuffie scollegate dal telefono: cosa fare e il pulsante per collegarle. */
@Composable
private fun ConnectCard(earbuds: Boolean, failed: Boolean, onConnect: () -> Unit) {
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Labels(
                when {
                    failed -> stringResource(R.string.connect_failed)
                    earbuds -> stringResource(R.string.take_out_buds)
                    else -> stringResource(R.string.turn_on_headphones)
                },
                if (failed) stringResource(R.string.connect_failed_hint) else stringResource(R.string.keep_close),
            )
            BigButton(
                if (failed) stringResource(R.string.retry) else stringResource(R.string.connect),
                RoundedCornerShape(28.dp),
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.onPrimary,
                Modifier.fillMaxWidth(),
                R.drawable.ic_bluetooth,
                onClick = onConnect,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(64.dp)) }
}

@Composable
private fun Retry(link: LinkStatus, onRetry: () -> Unit) {
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Labels(
                if (link == LinkStatus.LOST) stringResource(R.string.connection_lost) else stringResource(R.string.not_responding),
                stringResource(R.string.check_headphones),
            )
            BigButton(
                stringResource(R.string.retry),
                RoundedCornerShape(28.dp),
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.onPrimary,
                Modifier.fillMaxWidth(),
                onClick = onRetry,
            )
        }
    }
}

/** Sinistro, custodia e destro; un livello solo per le cuffie. */
@Composable
private fun BatteryRow(battery: Battery, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        if (battery.left == null && battery.right == null && battery.case == null) {
            battery.main?.let { BatteryLevel(null, stringResource(R.string.battery), it) }
        } else {
            battery.left?.let { BatteryLevel(R.drawable.ic_bud_left, stringResource(R.string.left_bud), it) }
            battery.case?.let { BatteryLevel(R.drawable.ic_case, stringResource(R.string.charging_case), it) }
            battery.right?.let { BatteryLevel(R.drawable.ic_bud_right, stringResource(R.string.right_bud), it) }
        }
    }
}

/** Senza [icon] disegna una batteria piena quanto la carica. */
@Composable
private fun BatteryLevel(@DrawableRes icon: Int?, label: String, level: Int) {
    val colors = MaterialTheme.colorScheme
    val tint = if (level <= 20) colors.error else colors.primary
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = label, Modifier.size(20.dp), tint = tint)
        else BatteryIcon(level, tint, label)
        Text(percent(level), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
    }
}

@Composable
private fun BatteryIcon(level: Int, color: Color, label: String) {
    Canvas(Modifier.size(24.dp).semantics { contentDescription = label }) {
        val unit = size.width / 24
        drawRoundRect(
            color = color,
            topLeft = Offset(2 * unit, 7 * unit),
            size = Size(18 * unit, 10 * unit),
            cornerRadius = CornerRadius(2 * unit),
            style = Stroke(2 * unit),
        )
        drawLine(color, Offset(23 * unit, 11 * unit), Offset(23 * unit, 13 * unit), strokeWidth = 2 * unit, cap = StrokeCap.Round)
        drawRect(
            color = color,
            topLeft = Offset(4.5f * unit, 9.5f * unit),
            size = Size(13 * unit * level.coerceIn(0, 100) / 100, 5 * unit),
        )
    }
}

@Composable
private fun Modes(state: HeadphonesState, vm: DeviceViewModel) {
    val modes = state.modes
    if (modes.isEmpty()) return
    val showAll by vm.showAllModes.collectAsState()
    val favorites = state.favorites
    // Senza preferite nelle cuffie il filtro non avrebbe senso.
    val filter: (@Composable () -> Unit)? =
        if (favorites != null) { @Composable { ModeFilter(showAll, vm::setShowAllModes) } } else null
    Section(stringResource(R.string.modes), filter) {
        if (favorites != null && showAll) {
            ModeList(modes, state.modeIndex, favorites, vm::selectMode, vm::setFavorite)
            Text(
                stringResource(R.string.favorites_hint),
                Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            ModeTiles(state.favoriteModes, state.modeIndex, vm::selectMode)
        }
        val mode = state.mode
        // Nell'elenco la descrizione è già nella riga: serve solo se c'è qualcosa da regolare.
        if (mode != null && (mode.editable || state.liveAudio != null || favorites == null || !showAll)) {
            Card {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(
                        modeDescription(mode),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (mode.editable) ModeEditor(mode, state.revision, vm)
                    else state.liveAudio?.let { SpatialButtons(it.spatial, vm::setLiveSpatial) }
                }
            }
        }
    }
}

@Composable
private fun ModeEditor(mode: Mode, revision: Int, vm: DeviceViewModel) {
    NoiseSlider(mode.noiseLevel, 10, revision) { level ->
        // Il blocco vento funziona solo con la cancellazione al massimo.
        vm.editMode(mode.copy(rawCnc = 10 - level, wind = mode.wind && level == 10))
    }
    SpatialButtons(mode.spatial) { vm.editMode(mode.copy(spatial = it)) }
    val windAvailable = mode.rawCnc == 0
    SwitchLine(
        stringResource(R.string.wind_block),
        if (windAvailable) stringResource(R.string.wind_block_hint) else stringResource(R.string.wind_block_needs),
        mode.wind,
        enabled = windAvailable || mode.wind,
        lead = R.drawable.ic_wind,
    ) { vm.editMode(mode.copy(wind = it)) }
}

@Composable
private fun SpatialButtons(value: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        IconLabels(R.drawable.ic_spatial, stringResource(R.string.immersive_audio), null)
        ConnectedButtons(listOf(Choice(0, stringResource(R.string.off)), Choice(1, stringResource(R.string.still)), Choice(2, stringResource(R.string.motion))), value, onSelect = onSelect)
    }
}

@Composable
private fun NoiseSlider(level: Int, max: Int, revision: Int, onCommit: (Int) -> Unit) {
    var shown by remember(level, revision) { mutableStateOf(level) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconLabels(R.drawable.ic_noise, stringResource(R.string.noise_cancellation), null, Modifier.weight(1f))
            Text("$shown", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        ExpressiveSlider(level, 0..max, stringResource(R.string.noise_cancellation), onCommit, resetKey = revision, onChange = { shown = it })
    }
}

/** Modelli senza modalità modificabili: livello diretto, oppure i quattro livelli delle QC35. */
@Composable
private fun DirectNoise(state: HeadphonesState, vm: DeviceViewModel) {
    if (state.modes.isNotEmpty()) return
    val cnc = state.cnc
    val anr = state.anr
    if (cnc != null) {
        Section(stringResource(R.string.noise)) {
            Card {
                Box(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    NoiseSlider(cnc.level, cnc.max, state.revision, vm::setDirectNoise)
                }
            }
        }
    } else if (anr != null) {
        Section(stringResource(R.string.noise)) {
            ConnectedButtons(
                listOf(Choice(0, stringResource(R.string.off)), Choice(3, stringResource(R.string.low)), Choice(1, stringResource(R.string.high)), Choice(2, stringResource(R.string.wind))),
                anr,
                onSelect = vm::setAnr,
            )
        }
    }
}

@Composable
private fun MultipointGroup(state: HeadphonesState, vm: DeviceViewModel) {
    val multipoint = state.multipoint ?: return
    Group("Multipoint", buildList<GroupItem> {
        add { shape ->
            SwitchRow(
                shape,
                stringResource(R.string.two_devices),
                if (multipoint.canChange) stringResource(R.string.two_devices_hint) else stringResource(R.string.only_bose_app),
                multipoint.enabled,
                multipoint.canChange,
                R.drawable.ic_two_devices,
                vm::setMultipoint,
            )
        }
        add { shape -> DevicesCard(shape, state.peers.values, vm) }
    })
}

/** Un'unica scheda: l'elenco sta dentro la voce che lo apre, diviso tra connessi e già abbinati. */
@Composable
private fun DevicesCard(shape: Shape, peers: Collection<Peer>, vm: DeviceViewModel) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val connected = peers.filter { it.connected }.sortedByDescending { it.self }
    val paired = peers.filter { !it.connected && !it.self }.sortedBy { it.name }
    Card(shape = shape) {
        Column {
            val names = connected.map { peerName(it) }.joinToString(" · ")
            ExpandHeader(
                stringResource(R.string.devices),
                names.ifEmpty { stringResource(R.string.none_connected) },
                expanded,
                R.drawable.ic_link,
            ) { expanded = !expanded }
            AnimatedVisibility(expanded) {
                Column(
                    Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (connected.isNotEmpty() || paired.isNotEmpty()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(pageColor)
                                .padding(top = 12.dp, bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PeerList(stringResource(R.string.connected_devices), connected, vm)
                            PeerList(stringResource(R.string.paired_devices), paired, vm)
                        }
                    }
                    PlainButton(
                        stringResource(R.string.pair_new),
                        R.drawable.ic_add,
                        MaterialTheme.colorScheme.primary,
                        Modifier.fillMaxWidth(),
                        onClick = vm::startPairing,
                    )
                }
            }
        }
    }
}

@Composable
private fun PeerList(title: String, peers: List<Peer>, vm: DeviceViewModel) {
    if (peers.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    Column {
        Text(
            title,
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = colors.onSurfaceVariant,
        )
        for (peer in peers) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val name = peerName(peer)
                LeadIcon(peerIcon(peer), Modifier.size(22.dp), if (peer.connected) colors.primary else colors.onSurfaceVariant)
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                if (peer.self) {
                    Text(
                        stringResource(R.string.in_use),
                        Modifier.padding(horizontal = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                } else {
                    val action = if (peer.connected) stringResource(R.string.disconnect) else stringResource(R.string.connect)
                    SmallButton(if (peer.connected) R.drawable.ic_unlink else R.drawable.ic_link, "$action, $name") {
                        if (peer.connected) vm.disconnectPeer(peer) else vm.connectPeer(peer)
                    }
                }
            }
        }
    }
}

@Composable
private fun peerName(peer: Peer): String =
    if (peer.self) stringResource(R.string.this_phone) else peer.name.ifEmpty { stringResource(R.string.other_device) }

/** Le cuffie comunicano solo il nome: se non dice che dispositivo è, resta l'icona Bluetooth. */
@DrawableRes
private fun peerIcon(peer: Peer): Int {
    val name = peer.name.lowercase()
    fun has(vararg words: String) = words.any { it in name }
    return when {
        peer.self -> R.drawable.ic_phone
        has("ipad", "tablet", "galaxy tab") -> R.drawable.ic_tablet
        has("macbook", "laptop", "notebook", "thinkpad", "desktop", "imac", "mac mini") -> R.drawable.ic_laptop
        has("iphone", "phone", "pixel", "galaxy") -> R.drawable.ic_phone
        else -> R.drawable.ic_bluetooth
    }
}

@Composable
private fun SoundGroup(state: HeadphonesState, vm: DeviceViewModel, onEqualizer: () -> Unit) {
    Group(stringResource(R.string.sound), buildList<GroupItem> {
        if (state.eq.isNotEmpty()) {
            add { shape -> ActionRow(shape, stringResource(R.string.equalizer), eqSummary(state.eq), R.drawable.ic_more, R.drawable.ic_eq, onEqualizer) }
        }
        val sidetone = state.sidetone
        if (sidetone != null) {
            add { shape ->
                Card(shape = shape) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconLabels(R.drawable.ic_mic, stringResource(R.string.self_voice), stringResource(R.string.self_voice_hint))
                        ConnectedButtons(
                            listOf(Choice(0, stringResource(R.string.off)), Choice(3, stringResource(R.string.low)), Choice(2, stringResource(R.string.medium)), Choice(1, stringResource(R.string.high))),
                            sidetone,
                            onSelect = vm::setSidetone,
                        )
                    }
                }
            }
        }
    })
}

@Composable
private fun ControlsGroup(state: HeadphonesState, product: Product, vm: DeviceViewModel, onChoices: (ChoiceSheet) -> Unit) {
    Group(stringResource(R.string.controls), buildList<GroupItem> {
        for (button in state.buttons.values.sortedByDescending { it.id }) {
            // Solo le azioni di cui il codice è noto e che le cuffie dichiarano di supportare.
            val options = SHORTCUTS.filter { (code, _) -> code == button.action || (button.supported ushr code) and 1 == 1 }
                .map { (code, label) -> Choice(code, stringResource(label), SHORTCUT_ICONS[code]) }
            val current = stringResource(SHORTCUTS[button.action] ?: R.string.other_action)
            val title = when (button.id) {
                3 -> stringResource(R.string.shortcut_right)
                4 -> stringResource(R.string.shortcut_left)
                else -> stringResource(R.string.shortcut)
            }
            val lead = when (button.id) {
                3 -> R.drawable.ic_bud_right
                4 -> R.drawable.ic_bud_left
                else -> R.drawable.ic_button
            }
            add { shape ->
                if (options.size > 1) {
                    ActionRow(shape, title, current, R.drawable.ic_more, lead) {
                        onChoices(ChoiceSheet(title, options, button.action) { vm.setShortcut(button, it) })
                    }
                } else {
                    InfoRow(shape, title, current, lead)
                }
            }
        }
        val pause = state.autoPause
        if (pause != null) {
            add { shape ->
                SwitchRow(shape, stringResource(R.string.auto_pause), if (product.earbuds) stringResource(R.string.when_remove_bud) else stringResource(R.string.when_remove_headphones), pause, lead = R.drawable.ic_pause, onChange = vm::setAutoPause)
            }
        }
        val answer = state.autoAnswer
        if (answer != null) {
            add { shape ->
                SwitchRow(shape, stringResource(R.string.auto_answer), if (product.earbuds) stringResource(R.string.when_wear_bud) else stringResource(R.string.when_wear_headphones), answer, lead = R.drawable.ic_answer, onChange = vm::setAutoAnswer)
            }
        }
        val touch = state.touch
        if (touch != null) {
            add { shape ->
                SwitchRow(shape, stringResource(R.string.touch), stringResource(R.string.touch_hint), touch, lead = R.drawable.ic_touch, onChange = vm::setTouch)
            }
        }
        val aware = state.autoAware
        if (aware != null && product.earbuds) {
            add { shape ->
                SwitchRow(shape, stringResource(R.string.auto_aware), stringResource(R.string.auto_aware_hint), aware, lead = R.drawable.ic_ear, onChange = vm::setAutoAware)
            }
        }
    })
}

@Composable
private fun DeviceGroup(state: HeadphonesState, product: Product, vm: DeviceViewModel, onChoices: (ChoiceSheet) -> Unit) {
    Group(stringResource(R.string.device), buildList<GroupItem> {
        val autoOff = state.autoOff
        if (autoOff != null) {
            add { shape ->
                val title = stringResource(R.string.auto_off)
                val options = (if (autoOff.wide) AUTO_OFF else AUTO_OFF - 1440).map { Choice(it, autoOffLabel(it)) }
                ActionRow(shape, title, autoOffLabel(autoOff.minutes), R.drawable.ic_more, R.drawable.ic_timer) {
                    onChoices(ChoiceSheet(title, options, autoOff.minutes, vm::setAutoOff))
                }
            }
        }
        val motion = state.motionOff
        if (motion != null) {
            add { shape ->
                SwitchRow(
                    shape,
                    stringResource(R.string.still_off),
                    stringResource(R.string.still_off_hint, duration(if (product.earbuds) 10 else 60)),
                    motion,
                    lead = R.drawable.ic_sleep,
                    onChange = vm::setMotionOff,
                )
            }
        }
        val prompts = state.prompts
        if (prompts != null) {
            if (prompts.canToggle) {
                add { shape ->
                    SwitchRow(shape, stringResource(R.string.voice_prompts), stringResource(R.string.voice_prompts_hint), prompts.enabled, lead = R.drawable.ic_message) {
                        vm.setPrompts(prompts.copy(enabled = it))
                    }
                }
            }
            add { shape ->
                val title = stringResource(R.string.voice_language)
                ActionRow(shape, title, LANGUAGES[prompts.language] ?: stringResource(R.string.other_language), R.drawable.ic_more, R.drawable.ic_globe) {
                    val options = LANGUAGES.filterKeys(prompts::speaks).map { (code, label) -> Choice(code, label) }
                    onChoices(ChoiceSheet(title, options, prompts.language) { vm.setPrompts(prompts.copy(language = it)) })
                }
            }
            if (prompts.battery != null) {
                add { shape ->
                    SwitchRow(shape, stringResource(R.string.announce_battery), stringResource(R.string.at_power_on), prompts.battery, lead = R.drawable.ic_battery) {
                        vm.setPrompts(prompts.copy(battery = it))
                    }
                }
            }
        }
        val remember = state.rememberMode
        if (remember != null) {
            add { shape -> SwitchRow(shape, stringResource(R.string.remember_mode), stringResource(R.string.remember_mode_hint), remember, lead = R.drawable.ic_history, onChange = vm::setRememberMode) }
        }
        val firmware = state.firmware
        if (firmware != null) add { shape -> InfoRow(shape, "Firmware", firmware, R.drawable.ic_firmware) }
    })
}

@Composable
private fun ConnectionGroup(profiles: AudioProfiles, vm: DeviceViewModel) {
    Group(stringResource(R.string.connection), buildList<GroupItem> {
        if (profiles.media != null) {
            add { shape -> SwitchRow(shape, stringResource(R.string.media_audio), null, profiles.media, lead = R.drawable.ic_music) { vm.setProfile(BluetoothProfile.A2DP, it) } }
        }
        if (profiles.calls != null) {
            add { shape -> SwitchRow(shape, stringResource(R.string.phone_calls), null, profiles.calls, lead = R.drawable.ic_call) { vm.setProfile(BluetoothProfile.HEADSET, it) } }
        }
    })
}

@Composable
private fun autoOffLabel(minutes: Int): String = if (minutes == 0) stringResource(R.string.never) else duration(minutes)

/** Ci pensa Android, che conosce plurali e cifre di ogni lingua. */
@Composable
private fun duration(minutes: Int): String {
    val measure = if (minutes % 60 == 0) Measure(minutes / 60, MeasureUnit.HOUR) else Measure(minutes, MeasureUnit.MINUTE)
    return MeasureFormat.getInstance(LocalConfiguration.current.locales[0], MeasureFormat.FormatWidth.WIDE).format(measure)
}

@Composable
private fun percent(level: Int): String =
    NumberFormat.getPercentInstance(LocalConfiguration.current.locales[0]).format(level / 100.0)

private val AUTO_OFF = listOf(5, 20, 40, 60, 180, 1440, 0)

private val SHORTCUTS = mapOf(
    17 to R.string.cycle_modes,
    3 to R.string.battery_level,
    19 to R.string.immersive_audio,
    1 to R.string.assistant,
    16 to R.string.spotify,
    2 to R.string.change_noise,
    7 to R.string.wake_word,
    14 to R.string.no_action,
)

private val SHORTCUT_ICONS = mapOf(
    17 to R.drawable.ic_cycle,
    3 to R.drawable.ic_battery,
    19 to R.drawable.ic_spatial,
    1 to R.drawable.ic_mic,
    16 to R.drawable.ic_music,
    2 to R.drawable.ic_noise,
    7 to R.drawable.ic_message,
    14 to R.drawable.ic_none,
)

private val LANGUAGES = mapOf(
    3 to "Italiano", 1 to "English (US)", 0 to "English (UK)", 2 to "Français", 4 to "Deutsch",
    5 to "Español (España)", 6 to "Español (MX)", 7 to "Português (BR)", 14 to "Nederlands", 11 to "Polski",
    18 to "Svenska", 19 to "Dansk", 20 to "Norsk", 21 to "Suomi", 10 to "Русский", 13 to "Türkçe",
    12 to "עברית", 17 to "العربية", 22 to "हिन्दी", 15 to "日本語", 9 to "한국어", 8 to "普通话", 16 to "粵語",
)
