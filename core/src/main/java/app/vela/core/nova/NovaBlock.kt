package app.vela.core.nova

import app.vela.core.model.Place

/**
 * Nova build: adult venues and bars are locked out, hard-coded. There is no setting, preference,
 * remote calibration or intent that turns this off (it is plain code, like [NovaLockdown]).
 *
 * Blocked: bars, pubs, taverns, taprooms, nightclubs, lounges, beer gardens, breweries/brewpubs,
 * wine/cocktail/sports/etc. bars, alcohol-focused shops (liquor stores, wine shops, bottle shops)
 * and adult venues (strip clubs, adult entertainment, sex/erotic shops, adult cinemas/video,
 * brothels, swingers clubs, escort services).
 *
 * NOT blocked (out of scope, decisions in the release notes): casinos/gambling, tobacco/vape/
 * cannabis shops, wineries/vineyards/distilleries, restaurants, cafes and food "bars" (sushi, salad,
 * juice, coffee, oyster, snack, tapas), grocery stores that merely sell alcohol.
 *
 * Matching order: (1) Google's language-independent place type, (2) the category text (Google's,
 * OSM's, Overture's), (3) ONLY when a place has no usable category, a strict whole-phrase match on
 * its name. A bare "bar" in a name never blocks anything ("Bar Harbor", "Barber", "Salad Bar").
 */
object NovaBlock {
    /** Shown instead of details for a blocked place. */
    const val NOT_AVAILABLE = "Not available"

    // ---- category text -------------------------------------------------------------------------

    /** The whole (normalised) category equals one of these. */
    private val EXACT = setOf(
        // bars and pubs
        "bar", "pub", "gastropub", "tavern", "taproom", "tap room", "taphouse", "tap house",
        "alehouse", "ale house", "saloon", "lounge", "cocktail lounge", "lounge bar",
        "night club", "nightclub", "dance club", "disco", "discotheque", "nightlife",
        "brewery", "brewpub", "brew pub", "microbrewery", "micro brewery", "craft brewery",
        "beer garden", "biergarten", "beer hall", "beerhall", "bar and grill", "pub and grill",
        "bar and restaurant", "pub and restaurant", "bar restaurant",
        // alcohol-focused retail
        "liquor store", "liquor", "alcohol", "wine", "wine shop", "wine store", "wine merchant",
        "bottle shop", "beer store", "off license", "off licence", "package store", "spirits shop",
        "alcohol shop", "alcohol store",
        // adult
        "adult entertainment", "adult store", "adult shop", "strip club", "stripclub", "brothel",
        "swingerclub", "swinger club", "swingers club", "erotic", "love hotel", "sex shop",
        "gentlemens club", "gentlemen s club",
        // other languages: standalone words
        "bár", "бар", "барь", "kneipe", "diskothek", "nachtclub", "discoteca", "discothèque", "discotheque",
        "boîte de nuit", "club nocturno", "boate", "casa noturna", "klub nocny", "dyskoteka",
        "ночной клуб", "нічний клуб", "nattklubb", "pub irlandais", "cerveceria", "cervecería", "birreria", "brasserie artisanale",
    )

    /** A word before " bar" that makes it an alcohol bar (so "sushi bar", "salad bar", "juice bar",
     *  "coffee bar", "oyster bar", "snack bar", "tapas bar" stay allowed). */
    private val BAR_PREFIXES = setOf(
        "wine", "cocktail", "sports", "sport", "beer", "dive", "gay", "lesbian", "hookah", "hooka", "shisha",
        "piano", "karaoke", "tiki", "whisky", "whiskey", "cigar", "rooftop", "roof top", "craft beer",
        "craft cocktail", "jazz", "blues", "live music", "irish", "pool", "hotel", "speakeasy", "champagne",
        "tequila", "rum", "vodka", "gin", "sake", "mead", "cider", "ale", "beach", "nightclub", "night club",
        "dance", "go go", "gogo", "topless", "strip", "neighborhood", "neighbourhood", "local", "english",
        "scottish", "german", "country", "western", "biker", "sing along", "pub", "lounge", "bottle", "mixology",
        "swingers", "adult", "gentlemens", "after hours", "all night", "late night", "happy hour",
    )

    /** The category CONTAINS one of these specific phrases. */
    private val PHRASE = listOf(
        // bars / nightlife
        "wine bar", "cocktail bar", "sports bar", "beer bar", "dive bar", "gay bar", "hookah bar", "piano bar",
        "karaoke bar", "tiki bar", "whisky bar", "whiskey bar", "cigar bar", "rooftop bar", "jazz bar",
        "night club", "nightclub", "dance club", "cocktail lounge", "hookah lounge", "shisha lounge",
        "beer garden", "beer hall", "biergarten", "brewpub", "brew pub", "brewery", "brewing company",
        "taproom", "tap room", "taphouse", "tap house", "gastropub", "irish pub", "sports pub", "tavern",
        "speakeasy", "bar and grill", "pub and grill", "go go bar", "gogo bar", "topless bar",
        // alcohol-focused retail
        "liquor store", "liquor shop", "wine shop", "wine store", "wine merchant", "bottle shop", "beer store",
        "off licence", "off license", "package store", "spirits shop", "alcohol shop", "alcohol store",
        // adult
        "adult entertainment", "adult store", "adult shop", "adult book", "adult video", "adult dvd",
        "adult movie", "adult cinema", "adult theater", "adult theatre", "adult toy", "adult club",
        "sex shop", "sex store", "sex toy", "sexy shop", "erotic", "strip club", "stripclub", "strip joint",
        "strip bar", "gentlemens club", "gentlemen s club", "gentleman s club", "peep show", "lap dance",
        "burlesque", "cabaret club", "cabaret bar", "swinger", "brothel", "bordello", "escort service",
        "escort agency", "love hotel", "fetish", "bdsm", "hostess club", "host club",
        // French
        "boîte de nuit", "discothèque", "bar à vin", "bar à cocktails", "débit de boissons", "cave à vin", "caviste",
        "club de striptease", "sex-shop", "boutique érotique", "maison close",
        // Spanish
        "club nocturno", "bar de copas", "coctelería", "licorería", "vinatería", "cervecería", "club de estriptis",
        "tienda erótica", "sala de fiestas",
        // German
        "nachtclub", "nachtbar", "weinbar", "cocktailbar", "spirituosen", "weinhandlung", "brauerei", "erotik", "bordell",
        "shisha bar",
        // Italian
        "discoteca", "enoteca", "vineria", "birreria", "birrificio", "sexy shop", "locale notturno",
        // Portuguese
        "casa noturna", "boate", "adega", "loja de bebidas", "cervejaria", "sex shop",
        // Dutch
        "wijnbar", "slijterij", "brouwerij", "seksshop",
        // Polish
        "klub nocny", "winiarnia", "sklep monopolowy", "browar", "sklep erotyczny", "nocny klub",
        // Russian / Ukrainian
        "ночной клуб", "винный бар", "кальян бар", "магазин алкоголя", "магазин алкоголю", "пивоварня", "секс шоп", "стриптиз",
        "нічний клуб", "винний бар",
        // Swedish
        "nattklubb", "vinbar", "systembolaget", "spritbutik", "bryggeri", "sexbutik",
    )

    /** Lowercase, accents kept, `_ - & ' .` turned into spaces / "and", whitespace collapsed. */
    internal fun norm(s: String): String = s.lowercase()
        .replace("&", " and ")
        .replace('_', ' ').replace('-', ' ').replace('\'', ' ').replace('’', ' ').replace('.', ' ').replace(',', ' ')
        .replace(Regex("\\s+"), " ").trim()

    /** True when a category string (Google, OSM or Overture) is an adult / bar / alcohol-retail one. */
    fun blockedCategory(category: String?): Boolean {
        val c = norm(category ?: return false)
        if (c.isEmpty()) return false
        if (c in EXACT) return true
        if (PHRASE.any { it in c }) return true
        // "<alcohol word> bar" and "<x> pub": only known prefixes, so "sushi bar" / "salad bar" pass.
        if (c.endsWith(" bar")) {
            val pre = c.removeSuffix(" bar").trim()
            if (pre in BAR_PREFIXES || BAR_PREFIXES.any { pre.endsWith(" $it") }) return true
        }
        if (c.endsWith(" pub") || c.endsWith(" pubs")) return true
        return false
    }

    // ---- Google place type ---------------------------------------------------------------------

    private val TYPE_EXACT = setOf(
        "BAR", "PUB", "NIGHT_CLUB", "NIGHTCLUB", "LIQUOR_STORE", "WINE_BAR", "COCKTAIL_BAR", "SPORTS_BAR", "BEER_GARDEN",
        "BREWERY", "BREWPUB", "TAVERN", "LOUNGE", "STRIP_CLUB", "ADULT_ENTERTAINMENT", "SEX_SHOP", "ADULT_STORE",
        "BOTTLE_SHOP", "WINE_STORE", "WINE_SHOP", "TAPROOM", "DANCE_CLUB", "GAY_BAR", "KARAOKE_BAR", "HOOKAH_BAR",
        "BAR_AND_GRILL", "DISCOTHEQUE", "BREWING_COMPANY", "BEER_HALL", "BIERGARTEN", "BROTHEL", "SWINGERS_CLUB",
    )
    private val TYPE_TOKENS = setOf("PUB", "TAVERN", "NIGHTCLUB", "BREWERY", "BREWPUB", "TAPROOM", "BROTHEL", "BDSM")
    private val TYPE_SUBSTRINGS = listOf("STRIP_CLUB", "SEX_SHOP", "NIGHT_CLUB", "LIQUOR_STORE", "ADULT_ENTERTAINMENT", "ADULT_STORE", "ADULT_VIDEO", "WINE_BAR", "COCKTAIL_BAR", "SPORTS_BAR")

    /** Google's language-independent type from the search reply ("SearchResult.TYPE_BAR"). */
    fun blockedPlaceType(type: String?): Boolean {
        val t = (type ?: return false).substringAfterLast('.').removePrefix("TYPE_").uppercase().trim()
        if (t.isEmpty()) return false
        if (t in TYPE_EXACT) return true
        if (t.split('_').any { it in TYPE_TOKENS }) return true
        return TYPE_SUBSTRINGS.any { it in t }
    }

    // ---- name fallback (only for places with no usable category) ------------------------------

    private val GENERIC_CATEGORIES = setOf(
        "", "establishment", "point of interest", "business", "poi", "unknown", "shop", "store",
    )
    private val NAME_PHRASES = listOf(
        "strip club", "stripclub", "gentlemens club", "gentlemen s club", "gentleman s club", "adult entertainment",
        "adult store", "adult bookstore", "adult book store", "adult video", "sex shop", "sexy shop", "nightclub", "night club",
        "liquor store", "liquors", "wine bar", "cocktail bar", "sports bar", "dive bar", "tiki bar", "beer garden",
        "brewpub", "taproom", "tap room", "taphouse", "tap house", "swingers club", "brothel", "bottle shop",
    )
    private val NAME_REGEX = Regex("(^| )(" + NAME_PHRASES.joinToString("|") { Regex.escape(it) } + ")( |$)")
    /** "The Red Lion Pub" / "Rosie's Tavern": the word must END the name, so "Pub Lane" and "Tavern Road" (streets) pass. */
    private val NAME_END_REGEX = Regex("(^| )(pub|pubs|tavern)$")

    /** Name match, whole words only: "Bar Harbor", "Barber", "Salad Bar" never match; "The Red Pub" does. */
    fun blockedName(name: String?): Boolean {
        val n = norm(name ?: return false)
        if (n.isEmpty() || n.first().isDigit()) return false // "10 Pub Lane" is an address, not a venue
        return NAME_REGEX.containsMatchIn(n) || NAME_END_REGEX.containsMatchIn(n)
    }

    // ---- places --------------------------------------------------------------------------------

    /** True when [p] must not be shown or opened. Type first, then category, then (only without a category) name. */
    fun blocked(p: Place): Boolean {
        if (blockedPlaceType(p.placeType)) return true
        if (blockedCategory(p.category)) return true
        val cat = norm(p.category ?: "")
        if (cat in GENERIC_CATEGORIES && p.placeType.isNullOrBlank() && blockedName(p.name)) return true
        return false
    }

    fun filter(places: List<Place>): List<Place> = if (places.isEmpty()) places else places.filterNot(::blocked)

    // ---- queries (chips, typed text, voice) ----------------------------------------------------

    private const val FILLER = "(?:the|a|an|best|top|good|great|cheap|nearest|closest|local|popular|nearby|open|late night|24 hour|24 hours|find|show me|show|where is|where are|take me to|navigate to|directions to|go to|search for|search|look for|locate|me|some|any)"
    private const val TERM = "(?:" +
        "bars?|pubs?|taverns?|taprooms?|tap rooms?|tap houses?|taphouses?|ale ?houses?|saloons?|night ?clubs?|dance clubs?|discos?|discotheques?|" +
        "nightlife|night life|happy hours?|cocktails? lounges?|cocktail bars?|wine bars?|sports? bars?|beer bars?|dive bars?|gay bars?|lesbian bars?|" +
        "karaoke bars?|piano bars?|tiki bars?|whisk(?:e)?y bars?|rooftop bars?|jazz bars?|hookah bars?|shisha bars?|irish pubs?|speakeasys?|speakeasies|" +
        "breweries|brewery|micro ?breweries|craft breweries|brew ?pubs?|beer gardens?|biergartens?|beer halls?|" +
        "bars and clubs|bars and pubs|bars and restaurants|bars and grills?|bar and grills?|pub and grills?|" +
        "liquor stores?|liquor shops?|liquors?|package stores?|bottle shops?|wine shops?|wine stores?|wine merchants?|beer stores?|off ?licen[cs]es?|" +
        "alcohol|booze|wine and spirits|beer and wine|spirits shops?|" +
        "strip clubs?|stripclubs?|strippers?|strip joints?|gentlemen s clubs?|gentleman s clubs?|gentlemens clubs?|" +
        "adult entertainment|adult stores?|adult shops?|adult book ?stores?|adult videos?|adult dvds?|adult toys?|adult movies?|adult theat(?:er|re)s?|adult cinemas?|adult clubs?|" +
        "sex shops?|sex stores?|sex toys?|sexy shops?|erotic[a-z ]*|brothels?|bordellos?|swingers? clubs?|swingers|escorts?|escort services?|escort agenc(?:y|ies)|" +
        "lap dances?|peep shows?|love hotels?|fetish clubs?|porn|pornography|xxx|" +
        "boîte de nuit|discothèque|bar à vin|club nocturno|discoteca|nachtclub|kneipe" +
        ")"
    private const val TAIL = "(?:\\s+(?:in|near|nearby|around|close to|by|at|within|open|now|late|tonight|downtown|here|close|open now|near me|around me)\\b.*)?"
    private val QUERY_REGEX = Regex("^(?:$FILLER\\s+)*($TERM)$TAIL$")

    /** True when a search query is just an adult/bar category ("bars", "strip clubs near me",
     *  "liquor store", "navigate to the nearest pub"). Whole-query shape only, so "Bar Harbor",
     *  "barber", "salad bar", "Bar Louie Chicago" are not blocked here (their results are judged by category). */
    fun blockedQuery(query: String?): Boolean {
        val q = norm(query ?: return false)
        if (q.isEmpty()) return false
        return QUERY_REGEX.matches(q)
    }

    // ---- map (vector tile) filters --------------------------------------------------------------

    /** Overture / places-archive `class` values (underscored) hidden from the map's open-places layers. */
    val MAP_PLACE_CLASSES: List<String> = listOf(
        "bar", "pub", "night_club", "nightclub", "dance_club", "cocktail_bar", "wine_bar", "sports_bar", "beer_bar", "beer_garden",
        "dive_bar", "gay_bar", "hookah_bar", "karaoke_bar", "piano_bar", "tiki_bar", "whiskey_bar", "irish_pub", "gastropub",
        "brewery", "brewpub", "microbrewery", "beer_hall", "taproom", "tavern", "lounge", "cocktail_lounge", "hotel_bar",
        "rooftop_bar", "jazz_bar", "speakeasy", "bar_and_grill", "pub_and_grill", "liquor_store", "wine_shop", "wine_store",
        "beer_store", "bottle_shop", "package_store", "adult_entertainment", "adult_store", "strip_club", "stripclub", "sex_shop",
        "swingers_club", "brothel", "escort_service", "erotic", "love_hotel", "alcohol", "wine", "biergarten", "disco", "discotheque",
    )

    /** OpenMapTiles basemap `poi` classes that are bars only. */
    val MAP_OSM_CLASSES: List<String> = listOf("bar", "beer")

    /** OpenMapTiles basemap `poi` subclasses hidden (bars, pubs, clubs, adult, alcohol shops). */
    val MAP_OSM_SUBCLASSES: List<String> = listOf(
        "bar", "pub", "nightclub", "biergarten", "stripclub", "brothel", "swingerclub", "erotic", "adult", "alcohol", "wine",
        "brewery", "love_hotel", "hookah_lounge",
    )
}
