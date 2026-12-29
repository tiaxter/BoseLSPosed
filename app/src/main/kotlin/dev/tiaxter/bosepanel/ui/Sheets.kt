package dev.tiaxter.bosepanel.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.tiaxter.bosepanel.R
import dev.tiaxter.bosepanel.bmap.EqBand

private class Preset(@param:StringRes val label: Int, val bass: Int, val mid: Int, val treble: Int) {
    fun matches(bands: Map<Int, Int>) = bands[0] == bass && bands[1] == mid && bands[2] == treble
}

private val PRESETS = listOf(
    Preset(R.string.flat, 0, 0, 0),
    Preset(R.string.more_bass, 6, 0, 0),
    Preset(R.string.less_bass, -6, 0, 0),
    Preset(R.string.more_treble, 0, 0, 6),
    Preset(R.string.less_treble, 0, 0, -6),
)

private val BANDS = listOf(R.string.bass, R.string.mid, R.string.treble)

@Composable
private fun bandName(id: Int): String = BANDS.getOrNull(id)?.let { stringResource(it) } ?: "${id + 1}"

fun signed(value: Int): String = when {
    value > 0 -> "+$value"
    value < 0 -> "−${-value}"
    else -> "0"
}

@Composable
fun eqSummary(eq: Map<Int, EqBand>): String {
    val values = eq.mapValues { it.value.value }
    return PRESETS.firstOrNull { it.matches(values) }?.let { stringResource(it.label) }
        ?: eq.values.sortedBy { it.id }.map { "${bandName(it.id)} ${signed(it.value)}" }.joinToString(" · ")
}

/** Si apre subito per intero, così i pulsanti in fondo sono sempre visibili. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanelSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        containerColor = pageColor,
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerSheet(eq: Map<Int, EqBand>, revision: Int, onChange: (Map<Int, Int>) -> Unit, onDismiss: () -> Unit) {
    val values = eq.mapValues { it.value.value }
    PanelSheet(onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(stringResource(R.string.equalizer), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (preset in PRESETS) {
                    val on = preset.matches(values)
                    Chip(stringResource(preset.label), on) { onChange(mapOf(0 to preset.bass, 1 to preset.mid, 2 to preset.treble)) }
                }
            }
            for (band in eq.values.sortedBy { it.id }) {
                var shown by remember(band.value, revision) { mutableStateOf(band.value) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val label = bandName(band.id)
                    Text(
                        label,
                        Modifier.width(72.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    ExpressiveSlider(
                        value = band.value,
                        range = band.min..band.max,
                        label = label,
                        onCommit = { onChange(mapOf(band.id to it)) },
                        modifier = Modifier.weight(1f),
                        resetKey = revision,
                        centered = true,
                        trackHeight = 16.dp,
                        handleHeight = 44.dp,
                        onChange = { shown = it },
                    )
                    Text(
                        signed(shown),
                        Modifier.width(32.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                    )
                }
            }
            val colors = MaterialTheme.colorScheme
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BigButton(
                    stringResource(R.string.reset),
                    RoundedCornerShape(28.dp, 10.dp, 10.dp, 28.dp),
                    colors.secondaryContainer,
                    colors.onSecondaryContainer,
                    Modifier.weight(1f),
                ) { onChange(eq.mapValues { 0 }) }
                BigButton(
                    stringResource(R.string.done),
                    RoundedCornerShape(10.dp, 28.dp, 28.dp, 10.dp),
                    colors.primary,
                    colors.onPrimary,
                    Modifier.weight(1f),
                    onClick = onDismiss,
                )
            }
        }
    }
}

class ChoiceSheet(val title: String, val options: List<Choice<Int>>, val selected: Int, val onSelect: (Int) -> Unit)

@Composable
fun OptionsSheet(sheet: ChoiceSheet, onDismiss: () -> Unit) {
    PanelSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                sheet.title,
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            for (option in sheet.options) {
                val on = option.value == sheet.selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(on, role = Role.RadioButton) {
                            sheet.onSelect(option.value)
                            onDismiss()
                        }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    RadioButton(selected = on, onClick = null)
                    option.icon?.let { LeadIcon(it, Modifier.size(24.dp)) }
                    Text(option.label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
fun UnpairDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title, name)) },
        text = { Text(stringResource(R.string.delete_text)) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
