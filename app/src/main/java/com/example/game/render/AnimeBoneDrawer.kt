package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Modular 2D anime skeletal sprite renderer.
 * Attaches hand-drawn cel-shaded body parts, heads, weapons, and full-body sakuga keyframes
 * cleanly onto [SkeletonJoints] bone pairs with controlled overlap padding to hide seams.
 */
internal object AnimeBoneDrawer {

    val hurtTintFilter: ColorFilter = ColorFilter.tint(Color(0xFFD61F33), BlendMode.SrcAtop)

    /** Slightly darkened depth filter for far/back limbs so foreground limbs pop crisply. */
    val backLimbDepthFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.76f, 0f, 0f, 0f, 0f,
                0f, 0.76f, 0f, 0f, 0f,
                0f, 0f, 0.82f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    /** Subtle ethereal pearlescent-crimson tint for Yukina's Phase 2 Twin Shadow Clone. */
    val twinCloneFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1.06f, 0f, 0f, 0f, 10f,
                0f, 0.94f, 0f, 0f, 0f,
                0f, 0f, 1.04f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    /**
     * Draws a modular anime sprite stretched/aligned along bone segment [a] -> [b].
     *
     * @param horizontalBoneAxis When `false` (default), the sprite is authored vertically
     *   (proximal joint at top, distal at bottom, facing right). When `true` (weapons/saya),
     *   the sprite is authored horizontally (hilt/back at left, tip/front at right).
     * @param overlapRatio Controlled bone-length overlap (`0.12f..0.18f`) to seamlessly bridge joints.
     * @param handlePivotFrac For horizontal weapon assets, where the hand grip sits along `[0..1]` width.
     */
    fun DrawScope.drawBoneSprite(
        bitmap: ImageBitmap,
        a: Offset,
        b: Offset,
        facing: Float,
        thicknessScale: Float = 1.0f,
        overlapRatio: Float = 0.15f,
        horizontalBoneAxis: Boolean = false,
        handlePivotFrac: Float = 0.24f,
        alpha: Float = 1.0f,
        hurtFlash: Boolean = false,
        colorFilterOverride: ColorFilter? = null,
        offsetAlongNormalPx: Float = 0f
    ) {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val boneLen = hypot(dx, dy).coerceAtLeast(1f)
        val rawAngleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
        val filter = if (hurtFlash) hurtTintFilter else colorFilterOverride

        val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = bitmap.height.coerceAtLeast(1).toFloat()

        if (horizontalBoneAxis) {
            // Horizontal weapon/scabbard aligned directly along a (hilt) -> b (tip)
            // Keep blade length equal to boneLen while letting the tsuka hilt extend behind `a`
            val bladeFrac = (1f - handlePivotFrac).coerceIn(0.45f, 0.95f)
            val totalLen = (boneLen / bladeFrac) * (1f + overlapRatio * 0.35f)
            val drawH = (totalLen * (bmpH / bmpW) * thicknessScale).coerceAtLeast(2f)
            val leftOffset = -totalLen * handlePivotFrac
            val topOffset = -drawH * 0.5f + offsetAlongNormalPx

            withTransform({
                translate(a.x, a.y)
                rotate(degrees = rawAngleDeg, pivot = Offset.Zero)
                scale(scaleX = 1f, scaleY = if (facing < 0f) -1f else 1f, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(leftOffset.roundToInt(), topOffset.roundToInt()),
                    dstSize = IntSize(totalLen.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                    alpha = alpha.coerceIn(0f, 1f),
                    colorFilter = filter,
                    filterQuality = FilterQuality.Medium
                )
            }
        } else {
            // Vertical limb/torso asset (proximal joint at top, distal joint at bottom)
            val midX = (a.x + b.x) * 0.5f
            val midY = (a.y + b.y) * 0.5f
            val drawH = (boneLen * (1f + overlapRatio * 2f)).coerceAtLeast(2f)
            val drawW = (drawH * (bmpW / bmpH) * thicknessScale).coerceAtLeast(2f)
            val angleDeg = rawAngleDeg - 90f

            withTransform({
                translate(midX, midY)
                rotate(degrees = angleDeg, pivot = Offset.Zero)
                scale(scaleX = if (facing < 0f) -1f else 1f, scaleY = 1f, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(
                        (-drawW * 0.5f + offsetAlongNormalPx).roundToInt(),
                        (-drawH * 0.5f).roundToInt()
                    ),
                    dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                    alpha = alpha.coerceIn(0f, 1f),
                    colorFilter = filter,
                    filterQuality = FilterQuality.Medium
                )
            }
        }
    }

    /**
     * Draws an upright anime character head sprite centered on [headPos] with subtle tilt
     * derived from [neckPos] -> [headPos] and horizontal mirroring by [facing].
     */
    fun DrawScope.drawHeadSprite(
        bitmap: ImageBitmap,
        neckPos: Offset,
        headPos: Offset,
        facing: Float,
        heightPx: Float,
        alpha: Float = 1.0f,
        hurtFlash: Boolean = false,
        colorFilterOverride: ColorFilter? = null,
        offsetXLocalPx: Float = 0f,
        offsetYLocalPx: Float = 0f
    ) {
        val dx = headPos.x - neckPos.x
        val dy = headPos.y - neckPos.y
        // Upright vector in screen space is (0, -1) => atan2(-1, 0) = -90 deg
        val tiltRaw = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 90f
        val tiltDeg = tiltRaw.coerceIn(-36f, 36f)

        val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = bitmap.height.coerceAtLeast(1).toFloat()
        val drawH = heightPx.coerceAtLeast(4f)
        val drawW = (drawH * (bmpW / bmpH)).coerceAtLeast(4f)
        val filter = if (hurtFlash) hurtTintFilter else colorFilterOverride

        withTransform({
            translate(headPos.x, headPos.y)
            rotate(degrees = tiltDeg, pivot = Offset.Zero)
            scale(scaleX = if (facing < 0f) -1f else 1f, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawImage(
                image = bitmap,
                dstOffset = IntOffset(
                    (-drawW * 0.5f + offsetXLocalPx).roundToInt(),
                    (-drawH * 0.5f + offsetYLocalPx).roundToInt()
                ),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                alpha = alpha.coerceIn(0f, 1f),
                colorFilter = filter,
                filterQuality = FilterQuality.Medium
            )
        }
    }

    /**
     * Draws a full-body Sakuga signature keyframe sprite anchored to the character's ground/root
     * screen position with crisp horizontal facing mirror.
     */
    fun DrawScope.drawKeyframeSprite(
        bitmap: ImageBitmap,
        anchorScreen: Offset,
        facing: Float,
        heightPx: Float,
        verticalLiftPx: Float = 0f,
        forwardShiftPx: Float = 0f,
        alpha: Float = 1.0f,
        hurtFlash: Boolean = false
    ) {
        val bmpW = bitmap.width.coerceAtLeast(1).toFloat()
        val bmpH = bitmap.height.coerceAtLeast(1).toFloat()
        val drawH = heightPx.coerceAtLeast(8f)
        val drawW = (drawH * (bmpW / bmpH)).coerceAtLeast(8f)
        val filter = if (hurtFlash) hurtTintFilter else null

        withTransform({
            translate(anchorScreen.x, anchorScreen.y - verticalLiftPx)
            scale(scaleX = if (facing < 0f) -1f else 1f, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawImage(
                image = bitmap,
                dstOffset = IntOffset(
                    (-drawW * 0.5f + forwardShiftPx).roundToInt(),
                    (-drawH * 0.90f).roundToInt()
                ),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                alpha = alpha.coerceIn(0f, 1f),
                colorFilter = filter,
                filterQuality = FilterQuality.Medium
            )
        }
    }
}
