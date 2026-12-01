package app.vela.ui

import android.view.KeyEvent
import androidx.compose.runtime.mutableIntStateOf

/**
 * The two soft keys under a keypad phone's screen. A key no screen used acts here: the left one
 * opens search while the map shows, the right one goes back. A screen that handles either key
 * itself keeps it.
 */
object SoftKeys {
    /** Bumped by the left soft key; the map's search bar arms its field on a change. */
    val searchTick = mutableIntStateOf(0)

    /** True when [keyCode] is a soft key this object acts on. */
    fun isSoftKey(keyCode: Int): Boolean = keyCode == KeyEvent.KEYCODE_SOFT_LEFT || keyCode == KeyEvent.KEYCODE_SOFT_RIGHT

    /**
     * Acts on a soft key nothing else took. Acts on the key's up, and takes its down too so the
     * system does not see half a press. True when the event was a soft key.
     */
    fun handle(event: KeyEvent, back: () -> Unit): Boolean {
        if (!isSoftKey(event.keyCode)) return false
        if (event.action != KeyEvent.ACTION_UP || event.isCanceled) return true
        when (event.keyCode) {
            KeyEvent.KEYCODE_SOFT_LEFT -> if (MapKeys.mapShowing) searchTick.intValue++
            KeyEvent.KEYCODE_SOFT_RIGHT -> back()
        }
        return true
    }
}
