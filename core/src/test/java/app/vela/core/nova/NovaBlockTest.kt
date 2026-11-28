package app.vela.core.nova

import app.vela.core.data.MockMapDataSource
import app.vela.core.model.LatLng
import app.vela.core.model.Place
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaBlockTest {
    private fun place(name: String, category: String? = null, type: String? = null) =
        Place(id = "t:$name", name = name, location = LatLng(1.0, 2.0), category = category, placeType = type)

    // ---- categories ----------------------------------------------------------------------------

    @Test fun blocksBarCategories() {
        listOf(
            "Bar", "bar", "Pub", "Irish pub", "Gastropub", "Sports bar", "Wine bar", "Cocktail bar", "Dive bar", "Gay bar",
            "Karaoke bar", "Hookah bar", "Piano bar", "Tiki bar", "Rooftop bar", "Hotel bar", "Craft beer bar", "Night club",
            "Nightclub", "Dance club", "Lounge", "Cocktail lounge", "Tavern", "Taproom", "Brewery", "Brewpub", "Beer garden",
            "Biergarten", "Beer hall", "Bar & grill", "Bar and grill", "Speakeasy", "Microbrewery",
        ).forEach { assertTrue("should block '$it'", NovaBlock.blockedCategory(it)) }
    }

    @Test fun blocksAlcoholShops() {
        listOf("Liquor store", "Wine shop", "Wine store", "Bottle shop", "Beer store", "Off licence", "Package store", "Alcohol", "Wine")
            .forEach { assertTrue("should block '$it'", NovaBlock.blockedCategory(it)) }
    }

    @Test fun blocksAdultCategories() {
        listOf(
            "Adult entertainment", "Adult entertainment club", "Strip club", "Stripclub", "Gentlemen's club", "Gentlemens club",
            "Sex shop", "Adult store", "Adult book store", "Adult video store", "Adult movie theater", "Adult cinema", "Erotic",
            "Erotic massage", "Brothel", "Swingers club", "Swingerclub", "Escort service", "Escort agency", "Love hotel", "Burlesque club",
            "Cabaret club", "Peep show",
        ).forEach { assertTrue("should block '$it'", NovaBlock.blockedCategory(it)) }
    }

    @Test fun blocksOsmAndOvertureCategoryForms() {
        // OSM values come capitalised with underscores turned to spaces; Overture's are snake_case.
        listOf("Nightclub", "Biergarten", "Stripclub", "Swingerclub", "Love hotel", "night_club", "cocktail_bar", "wine_bar", "beer_garden",
            "liquor_store", "adult_entertainment", "strip_club", "sex_shop", "irish_pub", "sports_bar", "hookah_bar")
            .forEach { assertTrue("should block '$it'", NovaBlock.blockedCategory(it)) }
    }

    @Test fun blocksLocalisedCategories() {
        listOf("Boîte de nuit", "Bar à vin", "Cave à vin", "Club nocturno", "Licorería", "Nachtclub", "Weinbar", "Discoteca", "Enoteca",
            "Casa noturna", "Klub nocny", "Ночной клуб", "Slijterij", "Nattklubb", "Brauerei")
            .forEach { assertTrue("should block '$it'", NovaBlock.blockedCategory(it)) }
    }

    @Test fun keepsInnocentCategories() {
        listOf(
            "Restaurant", "Sushi bar", "Salad bar", "Juice bar", "Coffee bar", "Oyster bar", "Snack bar", "Tapas bar", "Milk bar",
            "Candy store", "Barber shop", "Barbershop", "Public library", "Publisher", "Cafe",
            "Grocery store", "Supermarket", "Convenience store", "Hotel", "Gas station", "Pharmacy", "Adult day care center",
            "Adult education school", "Bar association", "Barrister", "Bartending school", "Furniture store",
            "Winery", "Vineyard", "Distillery", "Casino", "Tobacco shop", "Cannabis store", "Hair salon", "Coffee shop", "Bakery",
            "Airport", "Park", "Hospital", "Church", "Bank", "Night market", "Photographer",
            "Exotic pet store", "Diner",
        ).forEach { assertFalse("should keep '$it'", NovaBlock.blockedCategory(it)) }
    }

    @Test fun nullAndBlankCategoriesAreKept() {
        assertFalse(NovaBlock.blockedCategory(null))
        assertFalse(NovaBlock.blockedCategory(""))
        assertFalse(NovaBlock.blockedCategory("   "))
    }

    // ---- Google place types ---------------------------------------------------------------------

    @Test fun blocksGooglePlaceTypes() {
        listOf(
            "SearchResult.TYPE_BAR", "SearchResult.TYPE_NIGHT_CLUB", "SearchResult.TYPE_LIQUOR_STORE", "SearchResult.TYPE_PUB",
            "SearchResult.TYPE_STRIP_CLUB", "SearchResult.TYPE_ADULT_ENTERTAINMENT", "SearchResult.TYPE_WINE_BAR", "TYPE_BREWERY", "TYPE_SEX_SHOP",
        ).forEach { assertTrue("should block '$it'", NovaBlock.blockedPlaceType(it)) }
    }

    @Test fun keepsOtherGoogleTypes() {
        listOf("SearchResult.TYPE_GAS_STATION", "SearchResult.TYPE_RESTAURANT", "SearchResult.TYPE_PUBLIC_LIBRARY", "SearchResult.TYPE_CAFE",
            "SearchResult.TYPE_BARBER_SHOP", "SearchResult.TYPE_HOTEL", null, "")
            .forEach { assertFalse("should keep '$it'", NovaBlock.blockedPlaceType(it)) }
    }

    // ---- places: type first, then category, name only as a last resort ------------------------

    @Test fun placeTypeWinsEvenWithAnInnocentCategory() {
        assertTrue(NovaBlock.blocked(place("Somewhere", category = "Restaurant", type = "SearchResult.TYPE_BAR")))
    }

    @Test fun placeCategoryBlocks() {
        assertTrue(NovaBlock.blocked(place("Joe's", category = "Night club")))
        assertTrue(NovaBlock.blocked(place("Total Wine & More", category = "Liquor store")))
    }

    @Test fun nameNeverBlocksAPlaceThatHasACategory() {
        assertFalse(NovaBlock.blocked(place("The Pub Restaurant Supply", category = "Restaurant supply store")))
        assertFalse(NovaBlock.blocked(place("Strip Mall Dental", category = "Dentist")))
        assertFalse(NovaBlock.blocked(place("Bar Harbor Inn", category = "Hotel")))
        assertFalse(NovaBlock.blocked(place("Salad Bar Cafe", category = "Restaurant")))
        assertFalse(NovaBlock.blocked(place("Tavern Road Elementary", category = "School")))
    }

    @Test fun nameFallbackOnlyForPlacesWithoutACategory() {
        assertTrue(NovaBlock.blocked(place("The Red Lion Pub")))
        assertTrue(NovaBlock.blocked(place("Rosie's Tavern")))
        assertTrue(NovaBlock.blocked(place("Pink Pony Strip Club")))
        assertTrue(NovaBlock.blocked(place("Joe's Liquor Store", category = "Establishment")))
        assertTrue(NovaBlock.blocked(place("Club 21 Nightclub")))
        assertTrue(NovaBlock.blocked(place("Adult Entertainment Depot")))
    }

    @Test fun nameFallbackSparesInnocentNames() {
        listOf(
            "Bar Harbor", "Bar Harbor Whale Watch", "Barber Shop", "Barbers", "Salad Bar", "Barbara's", "Barnes & Noble", "Barcelona Tapas",
            "Public Library", "Publix", "Pub Lane", "Tavern Road", "10 Pub Street", "Barcode Labs", "Embark", "Crowbar Hardware",
            "Strip Mall", "Stripe Inc", "Escort Auto Parts", "Adult Day Care",
        ).forEach { assertFalse("should keep '$it'", NovaBlock.blocked(place(it))) }
    }

    @Test fun filterDropsOnlyBlockedPlaces() {
        val keep = place("Cafe Uno", "Cafe")
        val list = listOf(place("A", "Bar"), keep, place("B", "Strip club"), place("C", null, "SearchResult.TYPE_NIGHT_CLUB"))
        assertEquals(listOf(keep), NovaBlock.filter(list))
    }

    // ---- queries ------------------------------------------------------------------------------

    @Test fun blocksCategoryQueries() {
        listOf(
            "Bars", "bars", "bar", "Pubs", "pub", "nightclubs", "night clubs", "strip clubs", "strip club near me", "bars near me", "bars in chicago",
            "best bars near me", "wine bars", "sports bar", "cocktail bars downtown", "liquor store", "liquor stores near me", "wine shop",
            "beer garden", "breweries", "brewery near me", "adult store", "sex shop", "adult entertainment", "gentlemen's club", "brothel",
            "swingers club", "escort services", "happy hour", "nightlife", "navigate to the nearest bar", "take me to a pub", "find me a liquor store",
            "BARS", "  Bars  ", "Bars & clubs", "taverns", "taprooms near me", "dive bar open now",
        ).forEach { assertTrue("should block query '$it'", NovaBlock.blockedQuery(it)) }
    }

    @Test fun keepsInnocentQueries() {
        listOf(
            "Bar Harbor", "Bar Harbor Maine", "barber", "barber shop near me", "salad bar", "sushi bar", "juice bar", "restaurants",
            "Restaurants", "Coffee", "Gas station", "Groceries", "Hotels", "Pharmacy", "Parking", "Bar exam prep", "public library", "libraries",
            "Barbados", "Barnes and Noble", "Escort Ford", "adult education", "adult day care", "alcohol rehab", "wine", "NYC", "1600 Pennsylvania Ave",
            "Things to do", "EV charging station", "ATMs", "Post office", "Campgrounds", "Hospitals", "Banks", "Parks", "cafe",
        ).forEach { assertFalse("should keep query '$it'", NovaBlock.blockedQuery(it)) }
        assertFalse(NovaBlock.blockedQuery(null))
        assertFalse(NovaBlock.blockedQuery(""))
    }

    // ---- map filter lists agree with the text rules -------------------------------------------

    @Test fun everyMapPlaceClassIsAlsoABlockedCategory() {
        NovaBlock.MAP_PLACE_CLASSES.forEach { assertTrue("map class '$it' must be a blocked category", NovaBlock.blockedCategory(it)) }
    }

    @Test fun mapListsAreNotEmptyAndLowercase() {
        listOf(NovaBlock.MAP_PLACE_CLASSES, NovaBlock.MAP_OSM_CLASSES, NovaBlock.MAP_OSM_SUBCLASSES).forEach { l ->
            assertTrue(l.isNotEmpty()); l.forEach { assertEquals(it.lowercase(), it) }
        }
        assertTrue("bar" in NovaBlock.MAP_OSM_SUBCLASSES && "nightclub" in NovaBlock.MAP_OSM_SUBCLASSES && "stripclub" in NovaBlock.MAP_OSM_SUBCLASSES)
        assertFalse("restaurant" in NovaBlock.MAP_PLACE_CLASSES || "cafe" in NovaBlock.MAP_PLACE_CLASSES)
    }

    // ---- the data-source wrapper ---------------------------------------------------------------

    @Test fun wrapperAnswersNothingForABlockedQueryAndPassesOthers() = runBlocking {
        val ds = NovaFilteredDataSource(MockMapDataSource())
        val blocked = ds.search("bars near me", LatLng(1.0, 2.0))
        assertTrue(blocked.places.isEmpty())
        assertTrue(ds.searchOnce("strip clubs", LatLng(1.0, 2.0)).isEmpty())
        assertTrue(ds.searchMore("pubs", null, null, null, 1).isEmpty())
        val sug = ds.suggest("liquor store", LatLng(1.0, 2.0))
        assertTrue(sug.places.isEmpty() && sug.queries.isEmpty())
        val plain = ds.search("coffee", LatLng(1.0, 2.0))
        assertTrue(plain.places.none(NovaBlock::blocked))
    }
}
