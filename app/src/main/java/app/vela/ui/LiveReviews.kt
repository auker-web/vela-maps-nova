package app.vela.ui

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Whether the place sheet's Reviews tab shows **Google's own live reviews panel** in a visible
 * WebView (fast, auto-pages as you scroll, Google's server-side review search) instead of the
 * background-scraped native list. A process-wide reactive holder (like [Traffic] / [Units]),
 * persisted across launches. ON by default — experimental, one toggle away from the native
 * scrape in Settings if Google's markup shifts under the CSS surgery.
 */
object LiveReviews {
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
