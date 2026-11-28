package app.vela.ui

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Settings > Performance > "Load all photos and reviews" (pref `place_full_load`, 2026-09-23, off).
 * Off: a place tap takes the first few photos and the first page of reviews and stops; "More
 * photos" and the All reviews page fetch the rest. On: the old behavior, the whole gallery walk and
 * up to 50 reviews on every tap. Each tap used to cost several hundred requests to Google across
 * three hidden pages, and that volume is what puts a network into Google's limited view.
 */
object FullPlaceLoad {
    // Nova build: locked off, no Settings row, set() is a no-op (app.vela.core.nova.NovaLockdown).
    val on = mutableStateOf(false)

    @Suppress("UNUSED_PARAMETER")
    fun init(context: Context) {
        on.value = false
    }

    @Suppress("UNUSED_PARAMETER")
    fun set(context: Context, value: Boolean) {
        on.value = false
    }
}
