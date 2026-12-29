package dev.tiaxter.bosepanel.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.tiaxter.bosepanel.ProductColor
import dev.tiaxter.bosepanel.R

/** Le cuffie accettano al massimo 26 byte UTF-8. */
private const val MAX_NAME_BYTES = 26

/**
 * Nome e colore insieme: niente cambia finché non si salva.
 * [selected] è null se il colore non è stato scelto né riconosciuto, [colors] è vuoto se c'è una sola foto.
 */
@Composable
fun CustomizeSheet(
    name: String,
    colors: List<ProductColor>,
    selected: ProductColor?,
    onSave: (String, ProductColor?) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(name) }
    var picked by remember { mutableStateOf(selected) }
    val clean = text.trim()
    val problem = when {
        clean.isEmpty() -> R.string.enter_name
        clean.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES -> R.string.name_too_long
        else -> null
    }
    val support: (@Composable () -> Unit)? =
        if (problem != null) { @Composable { Text(stringResource(problem)) } } else null
    PanelSheet(onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(stringResource(R.string.customize), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Labels(stringResource(R.string.device_name), null)
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = problem != null,
                    supportingText = support,
                    shape = RoundedCornerShape(18.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        errorIndicatorColor = Color.Transparent,
                    ),
                )
            }
            if (colors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Labels(stringResource(R.string.color), stringResource(R.string.color_photo_hint))
                    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (row in colors.chunked(3)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (color in row) ColorTile(color, color == picked, Modifier.weight(1f)) { picked = color }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            val scheme = MaterialTheme.colorScheme
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BigButton(
                    stringResource(R.string.cancel),
                    RoundedCornerShape(28.dp, 10.dp, 10.dp, 28.dp),
                    scheme.secondaryContainer,
                    scheme.onSecondaryContainer,
                    Modifier.weight(1f),
                    onClick = onDismiss,
                )
                BigButton(
                    stringResource(R.string.save),
                    RoundedCornerShape(10.dp, 28.dp, 28.dp, 10.dp),
                    scheme.primary,
                    scheme.onPrimary,
                    Modifier.weight(1f),
                    enabled = problem == null,
                ) {
                    onSave(clean, picked)
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun ColorTile(color: ProductColor, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val radius by animateDpAsState(if (on) 36.dp else 14.dp, label = "raggio")
    Column(
        modifier
            .height(128.dp)
            .clip(RoundedCornerShape(radius))
            .background(if (on) scheme.primary else scheme.secondaryContainer)
            .selectable(on, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Image(painterResource(color.photo), contentDescription = null, Modifier.size(76.dp))
        Text(
            stringResource(color.label),
            color = if (on) scheme.onPrimary else scheme.onSecondaryContainer,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
