package app.vela.core.nova

import app.vela.core.data.MapDataSource
import app.vela.core.data.SuggestResult
import app.vela.core.model.LatLng
import app.vela.core.model.Place
import app.vela.core.model.SearchResult

/** Thrown by [NovaFilteredDataSource.placeDetails] for a blocked place: callers treat it as "no details". */
class NovaBlockedException : RuntimeException(NovaBlock.NOT_AVAILABLE)

/**
 * Nova build: every place the app can ask a source for goes through here, so adult venues and bars
 * never reach a result list, the ambient map dots, suggestions, voice results or a place sheet
 * ([NovaBlock]). A search whose QUERY is just a blocked category ("bars", "strip clubs near me")
 * returns nothing without asking the network.
 */
class NovaFilteredDataSource(val inner: MapDataSource) : MapDataSource by inner {

    private fun empty(query: String) = SearchResult(query, emptyList())

    private fun SearchResult.clean(): SearchResult {
        val dropFocus = focus?.let(NovaBlock::blocked) == true
        return copy(
            places = NovaBlock.filter(places),
            focus = if (dropFocus) null else focus,
            focusedSingle = focusedSingle && !dropFocus,
        )
    }

    override suspend fun search(query: String, near: LatLng?, spanMeters: Double?, rankFrom: LatLng?, lang: String?): SearchResult =
        if (NovaBlock.blockedQuery(query)) empty(query) else inner.search(query, near, spanMeters, rankFrom, lang).clean()

    override suspend fun searchBranches(
        query: String, focus: Place, current: List<Place>, near: LatLng?, spanMeters: Double?, rankFrom: LatLng?, lang: String?, stripped: Boolean,
    ): List<Place> =
        if (NovaBlock.blockedQuery(query) || NovaBlock.blocked(focus)) NovaBlock.filter(current)
        else NovaBlock.filter(inner.searchBranches(query, focus, current, near, spanMeters, rankFrom, lang, stripped))

    override suspend fun searchMore(query: String, near: LatLng?, spanMeters: Double?, rankFrom: LatLng?, fromPage: Int, pages: Int): List<Place> =
        if (NovaBlock.blockedQuery(query)) emptyList() else NovaBlock.filter(inner.searchMore(query, near, spanMeters, rankFrom, fromPage, pages))

    override suspend fun searchOnce(query: String, near: LatLng, lang: String?): List<Place> =
        if (NovaBlock.blockedQuery(query)) emptyList() else NovaBlock.filter(inner.searchOnce(query, near, lang))

    override suspend fun suggest(query: String, near: LatLng?, spanMeters: Double?, lang: String?): SuggestResult {
        if (NovaBlock.blockedQuery(query)) return SuggestResult(emptyList(), emptyList())
        val r = inner.suggest(query, near, spanMeters, lang)
        return SuggestResult(NovaBlock.filter(r.places), r.queries.filterNot(NovaBlock::blockedQuery))
    }

    override suspend fun nearbyPlaces(center: LatLng, spanMeters: Double, onPartial: ((List<Place>) -> Unit)?): List<Place> =
        NovaBlock.filter(
            inner.nearbyPlaces(center, spanMeters, onPartial?.let { cb -> { partial: List<Place> -> cb(NovaBlock.filter(partial)) } }),
        )

    override suspend fun placeDetails(id: String): Place =
        inner.placeDetails(id).also { if (NovaBlock.blocked(it)) throw NovaBlockedException() }

    override suspend fun reverseGeocode(location: LatLng): Place? =
        inner.reverseGeocode(location)?.takeUnless(NovaBlock::blocked)
}
