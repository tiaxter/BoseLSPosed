package dev.tiaxter.bosepanel.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tiaxter.bosepanel.R

private val Outer = 28.dp
private val Inner = 6.dp

/** Contenuto di una voce; riceve la forma che le spetta nel gruppo. */
typealias GroupItem = @Composable (Shape) -> Unit

/** [action], se c'è, sta sulla stessa riga del titolo. */
@Composable
fun Section(title: String, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            action?.invoke()
        }
        content()
    }
}

/** Lista a segmenti: angoli ampi solo all'inizio e alla fine. */
@Composable
fun Group(title: String, items: List<GroupItem>) {
    if (items.isEmpty()) return
    Section(title) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEachIndexed { i, item ->
                val top = if (i == 0) Outer else Inner
                val bottom = if (i == items.lastIndex) Outer else Inner
                item(RoundedCornerShape(top, top, bottom, bottom))
            }
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Outer), content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(shape).background(cardColor)) { content() }
}

@Composable
fun Labels(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        if (!subtitle.isNullOrEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Icona a inizio riga: grigia, così il colore resta su ciò che è attivo. */
@Composable
fun LeadIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(painterResource(icon), contentDescription = null, modifier = modifier, tint = tint)
}

@Composable
fun IconLabels(@DrawableRes icon: Int?, title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (icon != null) LeadIcon(icon, Modifier.size(24.dp))
        Labels(title, subtitle, Modifier.weight(1f))
    }
}

@Composable
fun InfoRow(shape: Shape, title: String, subtitle: String?, @DrawableRes lead: Int? = null) {
    Card(shape = shape) {
        Box(
            Modifier.heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) { IconLabels(lead, title, subtitle) }
    }
}

@Composable
fun ActionRow(
    shape: Shape,
    title: String,
    subtitle: String?,
    @DrawableRes icon: Int,
    @DrawableRes lead: Int? = null,
    onClick: () -> Unit,
) {
    Card(Modifier.clip(shape).clickable(role = Role.Button, onClick = onClick), shape) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconLabels(lead, title, subtitle, Modifier.weight(1f))
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Intestazione che mostra o nasconde ciò che la segue nella stessa scheda. */
@Composable
fun ExpandHeader(title: String, subtitle: String?, expanded: Boolean, @DrawableRes lead: Int?, onClick: () -> Unit) {
    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "freccia")
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconLabels(lead, title, subtitle, Modifier.weight(1f))
        Icon(
            painterResource(R.drawable.ic_more),
            contentDescription = if (expanded) stringResource(R.string.hide) else stringResource(R.string.show_all),
            modifier = Modifier.rotate(angle),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SwitchRow(
    shape: Shape,
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    @DrawableRes lead: Int? = null,
    onChange: (Boolean) -> Unit,
) {
    Card(shape = shape) {
        SwitchLine(title, subtitle, checked, Modifier.heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp), enabled, lead, onChange)
    }
}

@Composable
fun SwitchLine(
    title: String,
    subtitle: String?,
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes lead: Int? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconLabels(lead, title, subtitle, Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = {
                Icon(
                    painterResource(if (checked) R.drawable.ic_check else R.drawable.ic_close),
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
        )
    }
}

data class Choice<T>(val value: T, val label: String, @param:DrawableRes val icon: Int? = null)

/** Pulsanti collegati: quello scelto diventa una pillola, la larghezza segue il testo. */
@Composable
fun <T> ConnectedButtons(
    choices: List<Choice<T>>,
    selected: T?,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        choices.forEachIndexed { i, choice ->
            val on = choice.value == selected
            val start by animateDpAsState(if (on || i == 0) 24.dp else 8.dp, label = "inizio")
            val end by animateDpAsState(if (on || i == choices.lastIndex) 24.dp else 8.dp, label = "fine")
            val colors = MaterialTheme.colorScheme
            val background by animateColorAsState(if (on) colors.primary else colors.secondaryContainer, label = "sfondo")
            val foreground by animateColorAsState(if (on) colors.onPrimary else colors.onSecondaryContainer, label = "testo")
            Box(
                Modifier
                    .weight(choice.label.length * 7f + 60f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(start, end, end, start))
                    .background(background)
                    .selectable(on, role = Role.RadioButton) { onSelect(choice.value) }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    choice.label,
                    color = foreground,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Pulsante compatto per scelte rapide, come i preset dell'equalizzatore. */
@Composable
fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val radius by animateDpAsState(if (on) 24.dp else 14.dp, label = "raggio")
    Box(
        Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(radius))
            .background(if (on) colors.primary else colors.secondaryContainer)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (on) colors.onPrimary else colors.onSecondaryContainer,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun BigButton(
    label: String,
    shape: Shape,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .height(56.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) LeadIcon(icon, Modifier.size(20.dp), foreground)
        Text(
            label,
            Modifier.weight(1f, fill = false),
            color = foreground,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Azione secondaria, senza sfondo. */
@Composable
fun PlainButton(label: String, @DrawableRes icon: Int, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        LeadIcon(icon, Modifier.size(20.dp), color)
        Text(label, color = color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Pulsante a fine riga con la sola icona: [description] dice cosa fa e a cosa si riferisce. */
@Composable
fun SmallButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(colors.secondaryContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        LeadIcon(icon, Modifier.size(22.dp), colors.onSecondaryContainer)
    }
}
