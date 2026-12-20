package com.designviewer.app.ui.canvas

import android.view.KeyEvent

enum class StudioShortcutAction {
    TOOL_PAN,
    TOOL_ANNOTATE,
    TOOL_MEASURE,
    TOOL_EYEDROPPER,
    TOOL_COMPARE,
    TOOL_REVIEW_PINS,
    UNDO,
    REDO,
    TOGGLE_PANEL,
    TOGGLE_GRID,
    TOGGLE_PRESENTATION,
    FIT_TO_SCREEN,
    PREV_PAGE,
    NEXT_PAGE,
    OPEN_VERSION_HISTORY,
    OPEN_GUIDE,
    ESCAPE
}

/**
 * Pure-Kotlin hardware keyboard shortcut resolver for Samsung DeX, Book Cover Keyboards,
 * and Bluetooth studio keyboards. Returns null when no studio shortcut matches.
 */
fun resolveStudioShortcut(
    keyCode: Int,
    isCtrlPressed: Boolean,
    isShiftPressed: Boolean,
    isAltPressed: Boolean,
    hasDocument: Boolean,
    isVisualDoc: Boolean,
    isPresentationMode: Boolean
): StudioShortcutAction? {
    if (!hasDocument || isAltPressed) return null

    if (isPresentationMode) {
        return when (keyCode) {
            KeyEvent.KEYCODE_ESCAPE -> StudioShortcutAction.ESCAPE
            KeyEvent.KEYCODE_F -> if (!isCtrlPressed && !isShiftPressed) StudioShortcutAction.TOGGLE_PRESENTATION else null
            else -> null
        }
    }

    if (isCtrlPressed) {
        return when (keyCode) {
            KeyEvent.KEYCODE_Z -> if (isShiftPressed) StudioShortcutAction.REDO else StudioShortcutAction.UNDO
            KeyEvent.KEYCODE_Y -> if (!isShiftPressed) StudioShortcutAction.REDO else null
            KeyEvent.KEYCODE_H -> if (!isShiftPressed) StudioShortcutAction.OPEN_VERSION_HISTORY else null
            KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> if (isVisualDoc) StudioShortcutAction.FIT_TO_SCREEN else null
            else -> null
        }
    }

    if (isShiftPressed) {
        return when (keyCode) {
            KeyEvent.KEYCODE_SLASH -> StudioShortcutAction.OPEN_GUIDE
            else -> null
        }
    }

    return when (keyCode) {
        KeyEvent.KEYCODE_ESCAPE -> StudioShortcutAction.ESCAPE
        KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> if (isVisualDoc) StudioShortcutAction.TOOL_PAN else null
        KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> if (isVisualDoc) StudioShortcutAction.TOOL_ANNOTATE else null
        KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> if (isVisualDoc) StudioShortcutAction.TOOL_MEASURE else null
        KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> if (isVisualDoc) StudioShortcutAction.TOOL_EYEDROPPER else null
        KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> if (isVisualDoc) StudioShortcutAction.TOOL_COMPARE else null
        KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> if (isVisualDoc) StudioShortcutAction.TOOL_REVIEW_PINS else null
        KeyEvent.KEYCODE_L -> StudioShortcutAction.TOGGLE_PANEL
        KeyEvent.KEYCODE_G -> StudioShortcutAction.TOGGLE_GRID
        KeyEvent.KEYCODE_F -> StudioShortcutAction.TOGGLE_PRESENTATION
        KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> if (isVisualDoc) StudioShortcutAction.FIT_TO_SCREEN else null
        KeyEvent.KEYCODE_V -> StudioShortcutAction.OPEN_VERSION_HISTORY
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_PAGE_UP -> StudioShortcutAction.PREV_PAGE
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_DOWN -> StudioShortcutAction.NEXT_PAGE
        KeyEvent.KEYCODE_F1 -> StudioShortcutAction.OPEN_GUIDE
        else -> null
    }
}
