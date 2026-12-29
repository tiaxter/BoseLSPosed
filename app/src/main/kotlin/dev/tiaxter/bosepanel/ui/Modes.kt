package dev.tiaxter.bosepanel.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tiaxter.bosepanel.R
import dev.tiaxter.bosepanel.bmap.Favorites
import dev.tiaxter.bosepanel.bmap.Mode

/** Sceglie tra le sole preferite e l'elenco completo. */
@Composable
fun ModeFilter(showAll: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        FilterButton(stringResource(R.string.favorites), R.drawable.ic_star_filled, !showAll, first = true) { onChange(false) }
        FilterButton(stringResource(R.string.all_modes), null, showAll, first = false) { onChange(true) }
    }
}

@Composable
private fun FilterButton(label: String, @DrawableRes icon: Int?, on: Boolean, first: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val start by animateDpAsState(if (on || first) 22.dp else 8.dp, label = "inizio")
    val end by animateDpAsState(if (on || !first) 22.dp else 8.dp, label = "fine")
    val foreground = if (on) colors.onPrimary else colors.onSecondaryContainer
    Row(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(start, end, end, start))
            .background(if (on) colors.primary else colors.secondaryContainer)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(16.dp), tint = foreground)
        Text(label, color = foreground, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** Quante modalità per riga: i nomi lunghi non stanno in quattro colonne. */
private fun columnsFor(modes: List<Mode>): Int = when {
    modes.size <= 3 -> modes.size
    modes.size == 4 -> if (modes.any { it.name.length > 11 }) 2 else 4
    else -> 3
}

/** Pulsanti grandi per cambiare al volo. Le righe incomplete occupano tutta la larghezza. */
@Composable
fun ModeTiles(modes: List<Mode>, selected: Int?, onSelect: (Int) -> Unit) {
    val rows = modes.chunked(columnsFor(modes).coerceAtLeast(1))
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEachIndexed { y, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEachIndexed { x, mode ->
                    val on = mode.index == selected
                    val top = y == 0
                    val bottom = y == rows.lastIndex
                    val left = x == 0
                    val right = x == row.lastIndex
                    val topStart by animateDpAsState(corner(on, top && left), label = "alto inizio")
                    val topEnd by animateDpAsState(corner(on, top && right), label = "alto fine")
                    val bottomEnd by animateDpAsState(corner(on, bottom && right), label = "basso fine")
                    val bottomStart by animateDpAsState(corner(on, bottom && left), label = "basso inizio")
                    val weight by animateFloatAsState(if (on) 1.2f else 1f, label = "larghezza")
                    val colors = MaterialTheme.colorScheme
                    val background by animateColorAsState(if (on) colors.primary else colors.secondaryContainer, label = "sfondo")
                    val foreground by animateColorAsState(if (on) colors.onPrimary else colors.onSecondaryContainer, label = "testo")
                    Column(
                        Modifier
                            .weight(weight)
                            .height(92.dp)
                            .clip(RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart))
                            .background(background)
                            .selectable(on, role = Role.RadioButton) { onSelect(mode.index) }
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) {
                        Icon(painterResource(modeIcon(mode)), contentDescription = null, Modifier.size(26.dp), tint = foreground)
                        Text(
                            mode.name,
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
    }
}

private fun corner(on: Boolean, outer: Boolean) = if (on) 36.dp else if (outer) 28.dp else 10.dp

/** Elenco completo: si tocca la riga per usare la modalità, la stella per le preferite. */
@Composable
fun ModeList(
    modes: List<Mode>,
    selected: Int?,
    favorites: Favorites,
    onSelect: (Int) -> Unit,
    onFavorite: (Int, Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        modes.forEachIndexed { i, mode ->
            val on = mode.index == selected
            val favorite = mode.index in favorites
            val top by animateDpAsState(if (on) 32.dp else if (i == 0) 28.dp else 6.dp, label = "alto")
            val bottom by animateDpAsState(if (on) 32.dp else if (i == modes.lastIndex) 28.dp else 6.dp, label = "basso")
            val background by animateColorAsState(if (on) colors.primary else cardColor, label = "sfondo")
            val foreground = if (on) colors.onPrimary else colors.onSurface
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(background),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .selectable(on, role = Role.RadioButton) { onSelect(mode.index) }
                        .heightIn(min = 64.dp)
                        .padding(start = 18.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(painterResource(modeIcon(mode)), contentDescription = null, Modifier.size(26.dp), tint = foreground)
                    Column {
                        Text(mode.name, color = foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            modeDescription(mode),
                            color = if (on) colors.onPrimary else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Box(
                    Modifier
                        .padding(horizontal = 10.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .toggleable(favorite, role = Role.Checkbox) { onFavorite(mode.index, it) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(if (favorite) R.drawable.ic_star_filled else R.drawable.ic_star),
                        contentDescription = "${mode.name}, ${stringResource(R.string.favorites)}",
                        tint = if (on) colors.onPrimary else if (favorite) colors.primary else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private enum class Kind { QUIET, AWARE, IMMERSION, CINEMA, CUSTOM, OTHER }

private fun kindOf(mode: Mode): Kind {
    val name = mode.name.lowercase()
    return when {
        mode.editable -> Kind.CUSTOM
        name.startsWith("quiet") -> Kind.QUIET
        name.startsWith("aware") -> Kind.AWARE
        name.startsWith("immers") -> Kind.IMMERSION
        name.startsWith("cinema") -> Kind.CINEMA
        else -> Kind.OTHER
    }
}

@DrawableRes
private fun modeIcon(mode: Mode): Int = when (kindOf(mode)) {
    Kind.QUIET -> R.drawable.ic_quiet
    Kind.AWARE -> R.drawable.ic_aware
    Kind.IMMERSION -> R.drawable.ic_immersion
    Kind.CINEMA -> R.drawable.ic_cinema
    Kind.CUSTOM, Kind.OTHER -> R.drawable.ic_custom
}

@Composable
fun modeDescription(mode: Mode): String = stringResource(
    when (kindOf(mode)) {
        Kind.QUIET -> R.string.mode_quiet
        Kind.AWARE -> R.string.mode_aware
        Kind.IMMERSION -> R.string.mode_immersion
        Kind.CINEMA -> R.string.mode_cinema
        Kind.CUSTOM -> R.string.mode_custom
        Kind.OTHER -> R.string.mode_bose
    },
)
