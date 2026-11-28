package app.vela.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The basemap style's own POI layers drop bars and adult venues, so they never draw before the
 *  runtime filters (VelaMapView.applyPoiTierFilters) have run. */
class NovaMapFilterTest {
    private val style = File("src/main/assets/styles/liberty-roboto.json").readText()

    @Test fun `all three basemap poi tiers carry the class and subclass exclusions`() {
        val cls = """["!",["match",["coalesce",["get","class"],""],["bar","beer"],true,false]]"""
        assertEquals(3, Regex(Regex.escape(cls)).findAll(style).count())
        val sub = Regex("""\["!",\["match",\["coalesce",\["get","subclass"],""],\[([^\]]*)],true,false]]""").findAll(style).toList()
        assertEquals(3, sub.size)
        sub.forEach { m ->
            val v = m.groupValues[1]
            listOf("bar", "pub", "nightclub", "biergarten", "stripclub", "brothel", "swingerclub", "alcohol",
                "casino", "gambling", "tobacco", "winery", "distillery", "vineyard", "cannabis").forEach {
                assertTrue("subclass list lacks $it", "\"$it\"" in v)
            }
        }
    }
}
