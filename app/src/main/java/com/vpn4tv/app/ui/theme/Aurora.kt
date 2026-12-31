package com.vpn4tv.app.ui.theme

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Aurora Glass — the app's own look, drawn under the screens.
 *
 * The TV screens used to sit on one flat grey (#0E0E0E); here the base is a
 * near-black with four large, soft lights (violet, indigo, magenta, teal) and
 * one diagonal beam. Nothing is really blurred: a radial gradient with a wide
 * radius costs one draw and no off-screen buffer, which is what the boxes with
 * the weakest GPUs (SberBox-class) can afford — the design's "glass" is the
 * translucency of the cards over these lights, not a filter.
 *
 * Every colour the redesign added lives here, so a screen names a role
 * (Aurora.Mint) instead of a literal, and the phone, which keeps its owned
 * Material look, is not touched: nothing in this file is used there.
 */
object Aurora {

    // base
    val Bg0 = Color(0xFF05050A)
    val Bg1 = Color(0xFF030308)
    val Ink = Color(0xFFF6F5FF)
    val Ink2 = Color(0xFFA9A6C4)
    val Ink3 = Color(0xFF6F6C88)

    // lights
    val Violet = Color(0xFF8B5CF6)
    val Indigo = Color(0xFF4F7CFF)
    val Magenta = Color(0xFFC084FC)
    val Teal = Color(0xFF1FB8A6)

    // states
    val Mint = Color(0xFF4ADE80)
    val MintText = Color(0xFF8EF7B6)
    val Amber = Color(0xFFFBBF24)
    val Danger = Color(0xFFFB7185)

    /** The glass of a card or a row: 6 % white, framed by an 11 % white hairline and a top highlight. */
    val GlassFill = Color(0x0FFFFFFF)
    val GlassFillStrong = Color(0x17FFFFFF)
    val GlassLine = Color(0x1CFFFFFF)
    val GlassHighlight = Color(0x29FFFFFF)

    /** What a focused row or card sits on (the TV components' "plate"). */
    val Plate = Color(0x1AFFFFFF)
}

/** A glass card: the fill, the hairline and the top highlight, as one modifier. */
fun Modifier.glass(radius: Dp = 28.dp, strong: Boolean = false): Modifier = this
    .clip(RoundedCornerShape(radius))
    .background(if (strong) Aurora.GlassFillStrong else Aurora.GlassFill)
    .border(1.dp, Aurora.GlassLine, RoundedCornerShape(radius))

/**
 * The lights behind a screen. [seed] shifts which three lights a screen gets,
 * so Home, Servers and Settings do not look like the same wallpaper.
 *
 * Plain alpha, no blend modes: an emulator's software renderer (and some box
 * firmware) drops the advanced ones silently, and over a base this dark an
 * alpha-blended light is the same picture anyway. Drawn per frame from the same
 * static description: no allocation, no bitmap.
 */
fun Modifier.auroraBackground(seed: Int = 0): Modifier = drawLights(seed)

private fun Modifier.drawLights(seed: Int): Modifier {
    val lights = when (seed % 3) {
        1 -> listOf(Light(0.92f, -0.12f, 0.58f, 0.46f, Aurora.Indigo), Light(0.64f, 1.10f, 0.66f, 0.50f, Aurora.Magenta), Light(-0.10f, -0.18f, 0.62f, 0.50f, Aurora.Violet))
        2 -> listOf(Light(0.64f, 1.10f, 0.66f, 0.50f, Aurora.Magenta), Light(0.06f, 1.02f, 0.50f, 0.30f, Aurora.Teal), Light(0.92f, -0.12f, 0.58f, 0.46f, Aurora.Indigo))
        else -> listOf(Light(-0.10f, -0.18f, 0.62f, 0.50f, Aurora.Violet), Light(0.92f, -0.12f, 0.58f, 0.46f, Aurora.Indigo), Light(0.64f, 1.10f, 0.66f, 0.50f, Aurora.Magenta))
    }
    return drawBehind {
        drawRect(Brush.linearGradient(listOf(Aurora.Bg0, Aurora.Bg1)))
        lights.forEach { light ->
            val o = Offset(size.width * light.x, size.height * light.y)
            val r = size.maxDimension * light.radius
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(light.color.copy(alpha = light.alpha), Color.Transparent),
                    center = o,
                    radius = r,
                ),
                radius = r,
                center = o,
            )
        }
        // One diagonal beam, the "aurora" part of the name.
        drawRect(
            brush = Brush.linearGradient(
                listOf(Color.Transparent, Color(0x24BEAAFF), Color.Transparent),
                start = Offset(0f, size.height * 0.85f),
                end = Offset(size.width * 0.55f, 0f),
            ),
        )
        // The lights are strongest where the eye does not read; darken the middle.
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color(0x8C000000)),
                center = Offset(size.width * 0.5f, size.height * 0.45f),
                radius = size.maxDimension * 0.72f,
            ),
        )
    }
}

/**
 * One light: where its centre sits (fractions of the screen), how wide it is
 * (fraction of the screen's larger side), how strong, and its colour.
 */
private class Light(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
    val color: Color,
)

/** The gradients the design uses for accent fills (buttons, the orb), as brushes. */
object AuroraBrush {
    val accent = Brush.linearGradient(listOf(Aurora.Violet, Aurora.Indigo))
    val accentSoft = Brush.linearGradient(listOf(Color(0x478B5CF6), Color(0x2E4F7CFF)))
    val mint = Brush.linearGradient(listOf(Color(0xFF1FB8A6), Aurora.Mint))
    val mintSoft = Brush.linearGradient(listOf(Color(0x3D4ADE80), Color(0x2E1FB8A6)))
}

/** The durations the redesign moves at, in one place: a screen is not faster than the next. */
object AuroraMotion {
    const val FOCUS = 120
    const val SCREEN = 220
    const val ORB = 900
    const val PING = 300
    const val RIPPLE = 1800
    const val BREATH = 2400
}

/**
 * Whether the user asked the system for less motion (Developer options'
 * "Animator duration scale" at 0, or a battery saver that flattens it): the
 * redesign's loops and ripples are then not drawn at all, only the 120 ms
 * focus mark stays, because a control without any feedback is worse than an
 * animation.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE)
        }.getOrDefault(1f)
        scale == 0f
    }
}
