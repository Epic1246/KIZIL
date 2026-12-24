package com.example.game.input

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.hypot

private data class ActivePointer(
    val startOffset: Offset,
    val downTimeNanos: Long,
    var swipeTriggered: Boolean = false
)

/**
 * Low-latency combat touch & 4-way swipe recognizer:
 * - Swipes trigger IMMEDIATELY once finger travel exceeds 26.dp (no waiting for finger lift).
 * - Taps on Left half trigger Parry/Defend with retroactive down-timestamp compensation
 *   so the -125ms/+125ms parry window feels instantaneous.
 * - Taps on Right half trigger Attack.
 */
fun Modifier.combatControls(
    enabled: Boolean,
    onLeftParryTap: (latencyCompensationSec: Float) -> Unit,
    onRightAttackTap: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit
): Modifier = this.pointerInput(enabled) {
    if (!enabled) return@pointerInput
    val swipeThresholdPx = 26.dp.toPx()
    val swipeThresholdSq = swipeThresholdPx * swipeThresholdPx
    val tracked = HashMap<PointerId, ActivePointer>()

    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val halfWidth = size.width * 0.5f

            for (change in event.changes) {
                val id = change.id
                if (change.pressed && !change.previousPressed) {
                    // Pointer DOWN
                    tracked[id] = ActivePointer(
                        startOffset = change.position,
                        downTimeNanos = System.nanoTime()
                    )
                    change.consume()
                } else if (change.pressed && change.previousPressed) {
                    // Pointer MOVE
                    val ptr = tracked[id] ?: continue
                    if (!ptr.swipeTriggered) {
                        val dx = change.position.x - ptr.startOffset.x
                        val dy = change.position.y - ptr.startOffset.y
                        if (dx * dx + dy * dy >= swipeThresholdSq) {
                            ptr.swipeTriggered = true
                            if (abs(dx) > abs(dy)) {
                                if (dx < 0f) onSwipeLeft() else onSwipeRight()
                            } else {
                                if (dy < 0f) onSwipeUp() else onSwipeDown()
                            }
                            change.consume()
                        }
                    }
                } else if (!change.pressed && change.previousPressed) {
                    // Pointer UP
                    val ptr = tracked.remove(id) ?: continue
                    if (!ptr.swipeTriggered) {
                        val elapsedSec = ((System.nanoTime() - ptr.downTimeNanos) / 1_000_000_000.0)
                            .toFloat()
                            .coerceIn(0f, 0.065f)
                        if (ptr.startOffset.x < halfWidth) {
                            onLeftParryTap(elapsedSec)
                        } else {
                            onRightAttackTap()
                        }
                    }
                    change.consume()
                }
            }
        }
    }
}
