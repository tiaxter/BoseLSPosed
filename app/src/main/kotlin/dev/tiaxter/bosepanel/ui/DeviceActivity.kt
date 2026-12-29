package dev.tiaxter.bosepanel.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.tiaxter.bosepanel.BoseDevices
import dev.tiaxter.bosepanel.R
import kotlin.math.roundToInt

const val EXTRA_MAC = "dev.tiaxter.bosepanel.MAC"

/** Si apre dall'ingranaggio (con l'indirizzo) o dal launcher (con l'elenco delle cuffie). */
class DeviceActivity : ComponentActivity() {

    private val vm: DeviceViewModel by viewModels()
    private var allowed by mutableStateOf(false)

    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        openRequested(intent)
    }

    /** Vale per tutta l'app, compresi pannelli e finestre di dialogo. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val smaller = Configuration().apply {
            fontScale = 0f // 0 = non cambiare la dimensione del testo scelta nel telefono
            densityDpi = (newBase.resources.configuration.densityDpi * UI_SCALE).roundToInt()
        }
        applyOverrideConfiguration(smaller)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        allowed = checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
        if (allowed) openRequested(intent) else askPermission.launch(PERMISSION)
        setContent {
            PanelTheme {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    val device by vm.device.collectAsState()
                    when {
                        !allowed -> PermissionScreen()
                        device == null -> PickerScreen()
                        else -> DeviceScreen(vm, ::finish)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequested(intent)
    }

    private fun openRequested(intent: Intent) {
        if (!allowed) return
        val requested = intent.getStringExtra(EXTRA_MAC)
        when {
            requested != null -> vm.open(requested)
            // Dal launcher: se c'è un solo paio connesso si apre direttamente.
            vm.device.value == null ->
                vm.pairedHeadphones().filter(BoseDevices::isConnected).singleOrNull()?.let { vm.open(it.address) }
        }
    }

    @Composable
    private fun PermissionScreen() = Page("Bose Panel") {
        Text(stringResource(R.string.permission_needed))
        BigButton(
            stringResource(R.string.allow),
            RoundedCornerShape(28.dp),
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.onPrimary,
            Modifier.fillMaxWidth(),
        ) { askPermission.launch(PERMISSION) }
    }

    @Composable
    private fun PickerScreen() = Page("Bose Panel") {
        val paired = vm.pairedHeadphones()
        if (paired.isEmpty()) Text(stringResource(R.string.no_paired))
        Group(stringResource(R.string.paired_headphones), paired.map { device ->
            val connected = BoseDevices.isConnected(device)
            val item: GroupItem = { shape ->
                ActionRow(
                    shape,
                    device.alias ?: device.name ?: "Bose",
                    if (connected) stringResource(R.string.connected) else stringResource(R.string.not_connected),
                    R.drawable.ic_headphones,
                ) { vm.open(device.address) }
            }
            item
        })
    }

    @Composable
    private fun Page(title: String, content: @Composable () -> Unit) {
        Column(
            Modifier
                .fillMaxSize()
                .background(pageColor)
                .verticalScroll(rememberScrollState())
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(title, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
            content()
        }
    }

    private companion object {
        /** Dimensione dell'interfaccia rispetto a quella del telefono: 1 = invariata. */
        const val UI_SCALE = 0.85f
        const val PERMISSION = Manifest.permission.BLUETOOTH_CONNECT
    }
}
