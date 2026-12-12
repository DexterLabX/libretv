package io.github.libretv.libretv.core.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsDetectorTest {

    @Test
    fun sportCategoriesInManyLanguages() {
        for (category in listOf("Fußball", "Fussball", "Deportes", "Спорт", "Fútbol", "Sports", "Motorsport", "Serie A")) {
            assertTrue(category, SportsDetector.isSportCategory(listOf(category)))
        }
        assertFalse("whole words only", SportsDetector.isSportCategory(listOf("Transport")))
    }

    @Test
    fun filmsAndSeriesAreNotSportCategories() {
        assertFalse(SportsDetector.isSportCategory(listOf("Movie")))
        assertFalse(SportsDetector.isSportCategory(listOf("Film", "Football")))
        assertFalse("one category saying both", SportsDetector.isSportCategory(listOf("Sports film")))
    }

    @Test
    fun foldNormalisesTextForWholeWordChecks() {
        assertEquals(" espn 2 fussball ", SportsDetector.fold("ESPN-2 Fußball!"))
        assertEquals(" serie a ", SportsDetector.fold("Serie A"))
    }
}
