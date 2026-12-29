package dev.tiaxter.bosepanel.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.tiaxter.bosepanel.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

private const val POINTS = 180

/**
 * Le forme dietro la foto, come raggio in funzione dell'angolo (0,5 = bordo).
 * Descritte così si trasformano l'una nell'altra senza scatti.
 */
private val SHAPES: List<(Double) -> Double> = listOf(
    { a -> 0.465 + 0.025 * cos(9 * a) }, // biscotto
    { a -> 0.435 - 0.055 * cos(4 * a) }, // quadrifoglio
    { a -> 0.470 + 0.020 * cos(16 * a) }, // sole
    { a -> 0.415 / (abs(sin(a)).pow(4) + abs(cos(a)).pow(4)).pow(0.25) }, // quadrato morbido
    { a -> 0.440 + 0.045 * cos(6 * a) }, // fiore
    { a -> 0.455 + 0.025 * cos(5 * a) }, // pentagono morbido
)

/** [position] intera = una forma; i valori intermedi sono a metà tra due forme vicine. */
private fun shapePath(size: Size, position: Float): Path {
    val step = floor(position)
    val from = SHAPES[step.toInt().mod(SHAPES.size)]
    val to = SHAPES[(step.toInt() + 1).mod(SHAPES.size)]
    val mix = position - step
    val path = Path()
    for (i in 0 until POINTS) {
        val angle = i * 2 * PI / POINTS
        val radius = from(angle) * (1 - mix) + to(angle) * mix
        val x = (size.width * (0.5 + radius * sin(angle))).toFloat()
        val y = (size.height * (0.5 - radius * cos(angle))).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** Un tocco cambia la forma dietro la foto, tenendo premuto la si fa girare: solo per gioco. */
@Composable
fun ProductPhoto(
    @DrawableRes photo: Int?,
    active: Boolean,
    shape: Int,
    onShape: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // Le cuffie nere si perderebbero sul contenitore scuro.
    val full = if (isSystemInDarkTheme()) colors.primary else colors.primaryContainer
    val foreground = if (isSystemInDarkTheme()) colors.onPrimary else colors.onPrimaryContainer
    // Da scollegate lo sfondo si spegne e si riaccende con la connessione.
    val background by animateColorAsState(if (active) full else lerp(pageColor, full, 0.45f), label = "sfondo foto")

    // Cresce sempre: dopo l'ultima forma si torna alla prima senza ripassare dalle altre.
    var target by remember { mutableIntStateOf(shape) }
    val position = remember { Animatable(shape.toFloat()) }
    LaunchedEffect(target) { position.animateTo(target.toFloat(), spring(dampingRatio = 0.55f, stiffness = 300f)) }

    var spinning by remember { mutableStateOf(false) }
    val angle = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (spinning) {
            angle.animateTo(angle.value + 360f, tween(900, easing = FastOutLinearInEasing))
            while (true) angle.animateTo(angle.value + 360f, tween(600, easing = LinearEasing))
        } else if (angle.value != 0f) {
            // Rallenta e si ferma dritta.
            angle.animateTo((ceil(angle.value / 360f) + 1) * 360f, tween(1100, easing = LinearOutSlowInEasing))
            angle.snapTo(0f)
        }
    }

    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        tryAwaitRelease()
                        spinning = false
                    },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        spinning = true
                    },
                    onTap = {
                        target++
                        onShape(target.mod(SHAPES.size))
                    },
                )
            }
            .drawBehind {
                rotate(angle.value) { drawPath(shapePath(size, position.value), background) }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Crossfade(photo, label = "foto") {
                Image(painterResource(it), contentDescription = null, Modifier.size(172.dp))
            }
        } else {
            Icon(painterResource(R.drawable.ic_headphones), contentDescription = null, Modifier.fillMaxSize(0.5f), tint = foreground)
        }
    }
}
