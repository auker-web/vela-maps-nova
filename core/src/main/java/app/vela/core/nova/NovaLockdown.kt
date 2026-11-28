package app.vela.core.nova

import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Nova Innovations lockdown build (fork of Vela 0.5.2958, applicationId app.vela.nova).
 *
 * Compile-time switches for features removed from this build. They are `const` so R8 drops the
 * code behind them, and they are not read from any preference, calibration bundle or intent, so
 * nothing at runtime can turn them back on.
 *
 * - [PHOTOS]: no place, business, menu, owner-post or review photos, no gallery request, no
 *   photo WebView.
 * - [REVIEWS]: no Google reviews, no review request, no reviews WebView.
 * - [STREET_VIEW]: no Street View viewer, thumbnail, button, link handling or pano request.
 * - [SELF_UPDATE]: no update check, no update card, no APK download.
 */
object NovaLockdown {
    const val PHOTOS = false
    const val REVIEWS = false
    const val STREET_VIEW = false
    /** GPLv3 source offer: the complete corresponding source of this modified build. */
    const val SOURCE_URL = "https://github.com/auker-web/vela-maps-nova"

    const val SIMILAR_PLACES = false // "People also search for" cards have no category to filter on
    const val SELF_UPDATE = false

    /** Hosts that serve Google place photos, review photos, avatars and Street View imagery. */
    private val BLOCKED_IMAGE_HOSTS = listOf(
        "googleusercontent.com",
        "ggpht.com",
        "streetviewpixels-pa.googleapis.com",
    )

    /** True for an image URL this build must never load. */
    fun blockedImageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { java.net.URI(url.trim()).host?.lowercase() }.getOrNull() ?: return false
        if (BLOCKED_IMAGE_HOSTS.any { host == it || host.endsWith(".$it") }) return true
        val lower = url.lowercase()
        return "/maps/photometa" in lower || "geophotoservice" in lower || "singleimagesearch" in lower
    }

    /** Request URLs of the removed features: the photo gallery RPC, the review RPCs and feed,
     *  and every Street View endpoint. */
    private val BLOCKED_REQUEST_MARKERS = listOf(
        "rpcids=hspqx", // photo gallery (MapsPhotoService.ListEntityPhotos)
        "rpcids=qv9egd", // review feed
        "listentitiesreviews", // old reviews RPC
        "/maps/photometa", // Street View pano by id
        "geophotoservice", // Street View nearest pano
        "singleimagesearch",
        "streetviewpixels",
    )

    /** True for a request this build must never send. */
    fun blockedRequestUrl(url: String): Boolean {
        val lower = url.lowercase()
        return blockedImageUrl(url) || BLOCKED_REQUEST_MARKERS.any { it in lower }
    }

    /**
     * Network backstop, first on the shared client (and so on Coil's image client, which is built
     * from it): a removed feature's request is answered here with a 403 and never leaves the phone.
     */
    val interceptor = okhttp3.Interceptor { chain ->
        val req = chain.request()
        if (blockedRequestUrl(req.url.toString())) {
            okhttp3.Response.Builder()
                .request(req)
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(403)
                .message("Blocked in this build")
                .body(ByteArray(0).toResponseBody(null))
                .build()
        } else {
            chain.proceed(req)
        }
    }
}
