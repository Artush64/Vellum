package com.designviewer.app.ui.components

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInteropFilter

/**
 * Hardware-grade stylus & palm rejection utilities for Samsung Tab S10+ / S Pen.
 */
object PointerInputUtils {

    private const val PALM_DIAMETER_DP = 56f
    private const val STYLUS_COOLDOWN_MS = 250L

    /**
     * Checks whether a raw Android [MotionEvent] looks like a resting palm, cancelled touch,
     * or oversized wrist contact (> [palmMajorPx]).
     */
    fun isHardwarePalmEvent(event: MotionEvent, palmMajorPx: Float): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_CANCEL || (event.flags and MotionEvent.FLAG_CANCELED) != 0) {
            return true
        }
        for (i in 0 until event.pointerCount) {
            val ptTool = event.getToolType(i)
            if (ptTool == MotionEvent.TOOL_TYPE_STYLUS || ptTool == MotionEvent.TOOL_TYPE_ERASER) {
                return false
            }
        }
        for (i in 0 until event.pointerCount) {
            val ptTool = event.getToolType(i)
            if (ptTool == MotionEvent.TOOL_TYPE_FINGER &&
                event.getTouchMajor(i) > palmMajorPx
            ) {
                return true
            }
        }
        return false
    }

    /**
     * Rejects touch contacts inside Compose [PointerEvent] when hardware palm rejection saw a palm
     * recently or while an active stylus hover/stroke happened within 250 ms.
     */
    fun isPalmOrCanceled(
        event: PointerEvent,
        lastStylusEventUptimeMs: Long,
        lastHardwarePalmUptimeMs: Long = 0L
    ): Boolean {
        val hasStylus = event.changes.any {
            it.type == PointerType.Stylus || it.type == PointerType.Eraser
        }
        if (hasStylus) return false

        val hasTouch = event.changes.any { it.type == PointerType.Touch }
        if (!hasTouch) return false

        val now = SystemClock.uptimeMillis()
        if (lastHardwarePalmUptimeMs > 0L && (now - lastHardwarePalmUptimeMs) < 120L) {
            return true
        }
        if (lastStylusEventUptimeMs > 0L && (now - lastStylusEventUptimeMs) < STYLUS_COOLDOWN_MS) {
            return true
        }
        return false
    }

    /**
     * True when the S Pen primary barrel button (secondary pointer button) is held.
     */
    fun isStylusSideButtonPressed(
        event: PointerEvent,
        hardwareSideButtonPressed: Boolean = false
    ): Boolean {
        return hardwareSideButtonPressed || event.buttons.isSecondaryPressed
    }

    fun palmMajorPx(density: Float): Float = PALM_DIAMETER_DP * density
}

/**
 * Consumes accidental palm/wrist touches at the Android View interop layer on floating bars & rails
 * so a resting palm never triggers destructive Clear/Trash or Close buttons.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.rejectPalmTouches(enabled: Boolean = true): Modifier {
    if (!enabled) return this
    return this.pointerInteropFilter { motion ->
        val palmPx = PointerInputUtils.palmMajorPx(
            android.content.res.Resources.getSystem().displayMetrics.density
        )
        PointerInputUtils.isHardwarePalmEvent(motion, palmPx)
    }
}
