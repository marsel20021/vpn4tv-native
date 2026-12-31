package com.vpn4tv.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpn4tv.app.ui.theme.Aurora
import com.vpn4tv.app.ui.theme.AuroraMotion
import com.vpn4tv.app.ui.theme.rememberReduceMotion
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Text as TvText

/**
 * What the orb is showing. The orb is the whole connection control: the state
 * (the colour of its light), the action (the word inside) and the server's
 * delay, all in one object, so nothing has to be looked for with the remote.
 */
enum class OrbState { Idle, Busy, Connected }

/**
 * The connection orb.
 *
 * The halo is two radial gradients drawn behind the face. No Modifier.blur:
 * that needs an off-screen buffer per frame from API 31 and does nothing at
 * all below it, while these gradients are one draw call each — the boxes with
 * the weakest GPUs are the ones this app runs on.
 *
 * Focus: the same white 3 dp ring and 1.06 growth as every other control (the
 * TV guide's one focus mark), plus the soft glow only the orb has. Connected:
 * the light turns mint and breathes at 2.4 s, with three waves running out of
 * it — both off when the system asks for less motion.
 */
@Composable
fun AuroraOrb(
    state: OrbState,
    label: String,
    hint: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 170.dp,
    glyphSize: Dp? = null,
    labelSize: TextUnit? = null,
    onFocused: () -> Unit = {},
) {
    val reduceMotion = rememberReduceMotion()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val ring = when (state) {
        OrbState.Connected -> Aurora.Mint
        OrbState.Busy -> Aurora.Amber
        OrbState.Idle -> Aurora.Violet
    }
    val glow = when (state) {
        OrbState.Connected -> listOf(Aurora.Mint, Aurora.Teal)
        OrbState.Busy -> listOf(Aurora.Amber, Aurora.Violet)
        OrbState.Idle -> listOf(Aurora.Violet, Aurora.Indigo)
    }

    val breath by rememberInfiniteTransition().animateFloat(
        initialValue = 1f,
        targetValue = if (reduceMotion) 1f else 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(AuroraMotion.BREATH, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb-breath",
    )
    val focusScale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = tween(AuroraMotion.FOCUS),
        label = "orb-focus",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = when (state) {
            OrbState.Connected -> 0.95f
            OrbState.Busy -> 0.7f
            OrbState.Idle -> 0.8f
        },
        animationSpec = tween(AuroraMotion.ORB),
        label = "orb-halo",
    )

    val ripple = rememberInfiniteTransition()
    val wave by ripple.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(AuroraMotion.RIPPLE, easing = FastOutSlowInEasing),
        ),
        label = "orb-wave",
    )

    Box(modifier.size(diameter + 70.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val face = diameter.toPx() / 2f
            // Two rings of light at different spreads: the outer one carries
            // the colour, the inner one the tight glow around the face.
            listOf(2.05f to 0.55f, 1.42f to 0.9f).forEach { (spread, weight) ->
                val r = face * spread
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glow[0].copy(alpha = haloAlpha * weight * 0.5f),
                            glow[1].copy(alpha = haloAlpha * weight * 0.26f),
                            Color.Transparent,
                        ),
                        center = c,
                        radius = r,
                    ),
                    radius = r,
                    center = c,
                )
            }
            // The state's ring, at the face's edge.
            drawCircle(
                color = ring.copy(alpha = 0.85f),
                radius = face + 5.dp.toPx(),
                center = c,
                style = Stroke(width = 2.dp.toPx()),
            )
            if (state == OrbState.Connected) {
                if (!reduceMotion) {
                    repeat(3) { i ->
                        val t = (wave + i / 3f) % 1f
                        drawCircle(
                            color = Aurora.Mint.copy(alpha = 0.18f * (1f - t)),
                            radius = face * (1.05f + 0.8f * t),
                            center = c,
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                }
            } else {
                // At rest the waves are two still circles, a hint of the same shape.
                listOf(1.3f, 1.62f).forEach { spread ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.06f),
                        radius = face * spread,
                        center = c,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
        }

        val face = diameter.value
        // A TV floor: on a 1080p box the canvas is 960 × 540 dp, so the orb is
        // given a share of the height instead of a fixed size, and its glyphs
        // follow it — a 300 dp orb would be taller than the room it has.
        val glyph = glyphSize ?: (diameter * 0.26f)
        val labelUnit = labelSize ?: (diameter.value * 0.115f).sp
        Box(
            Modifier
                .size(diameter)
                .scale(if (state == OrbState.Connected) focusScale * breath else focusScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x26FFFFFF), Color(0x0AFFFFFF), Color(0xC405050A)),
                        center = Offset(face * 0.32f, face * 0.2f),
                        radius = face * 0.95f,
                    ),
                    CircleShape,
                )
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .semantics { role = Role.Button }
                .onFocusChanged { if (it.hasFocus) onFocused() }
                .then(if (focused) Modifier.border(3.dp, Color.White, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.PowerSettingsNew,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(glyph),
                )
                Spacer(Modifier.height(10.dp))
                TvText(
                    text = label,
                    color = Color.White,
                    style = TvMaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    fontSize = labelUnit,
                )
                if (hint != null) {
                    Spacer(Modifier.height(6.dp))
                    TvText(
                        text = hint,
                        color = Aurora.Ink3,
                        style = TvMaterialTheme.typography.labelSmall,
                        fontSize = (diameter.value * 0.078f).sp,
                    )
                }
            }
        }
    }
}

/**
 * The session's speed, one point per second: the last 60 samples as a line with
 * a gradient under it. The numbers next to it say what it is; the shape says
 * whether it is alive, which is the one question a VPN screen must answer at a
 * glance.
 */
@Composable
fun Sparkline(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 72.dp,
    strokeWidth: Dp = 2.5.dp,
) {
    Canvas(modifier.fillMaxWidth().height(chartHeight)) {
        if (values.isEmpty()) return@Canvas
        val top = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val step = if (values.size > 1) size.width / (values.size - 1) else size.width
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i * step
            val y = size.height - (v / top).coerceIn(0f, 1f) * (size.height - 6.dp.toPx()) - 3.dp.toPx()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.4f), Color.Transparent)),
        )
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * The remote's hints along the bottom. The TV navigation guide asks for the
 * keys to be named where they act, and a new layout needs it more than a
 * settled one. Each entry is key → what it does.
 */
@Composable
fun TvHintBar(hints: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { (key, action) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Aurora.GlassFillStrong)
                        .border(1.dp, Aurora.GlassLine, RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    TvText(text = key, color = Aurora.Ink, style = TvMaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.width(9.dp))
                TvText(text = action, color = Aurora.Ink3, style = TvMaterialTheme.typography.labelSmall)
            }
        }
    }
}

/**
 * A short fact about the key or the session: one glass pill, so the header
 * reads as a row of facts instead of as a paragraph of grey text.
 */
@Composable
fun GlassPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    dot: Color? = null,
    accent: Boolean = false,
    maxWidth: Dp = 560.dp,
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .widthIn(max = maxWidth)
            .clip(shape)
            .background(
                if (accent) Brush.linearGradient(listOf(Color(0x478B5CF6), Color(0x2E4F7CFF)))
                else Brush.linearGradient(listOf(Aurora.GlassFillStrong, Aurora.GlassFill)),
                shape,
            )
            .border(1.dp, if (accent) Color(0x2EFFFFFF) else Aurora.GlassLine, shape)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Aurora.Ink3, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        }
        TvText(
            text = text,
            color = if (accent) Aurora.Ink else Aurora.Ink2,
            style = TvMaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}
