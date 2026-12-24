package com.example.game.input

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.game.model.ControlInput
import kotlin.math.abs

private data class ActivePointer(
    val startOffset: Offset,
    val downTimeNanos: Long,
    var swipeTriggered: Boolean = false,
    var swipeInput: ControlInput? = null
)

/**
 * Low-latency combat touch & 4-way cardinal swipe recognizer:
 * - Swipes trigger IMMEDIATELY once finger travel exceeds 26.dp (strictly 4-way: Up/Down/Left/Right, no diagonals).
 * - Keeping the finger held down after swiping maintains hold-to-crouch until pointer UP triggers [onSwipeRelease].
 * - Taps on Left half trigger Parry/Defend with retroactive down-timestamp compensation.
 * - Taps on Right half trigger Attack.
 */
fun Modifier.combatControls(
    enabled: Boolean,
    onLeftParryTap: (latencyCompensationSec: Float) -> Unit,
    onRightAttackTap: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    onSwipeRelease: (ControlInput) -> Unit = {}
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
                                if (dx < 0f) {
                                    ptr.swipeInput = ControlInput.SWIPE_LEFT
                                    onSwipeLeft()
                                } else {
                                    ptr.swipeInput = ControlInput.SWIPE_RIGHT
                                    onSwipeRight()
                                }
                            } else {
                                if (dy < 0f) {
                                    ptr.swipeInput = ControlInput.SWIPE_UP
                                    onSwipeUp()
                                } else {
                                    ptr.swipeInput = ControlInput.SWIPE_DOWN
                                    onSwipeDown()
                                }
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
                    } else {
                        ptr.swipeInput?.let { onSwipeRelease(it) }
                    }
                    change.consume()
                }
            }
        }
    }
}
