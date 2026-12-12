package io.github.libretv.libretv.core.match

import java.text.Normalizer

/**
 * The word folding ([fold]) and sport-category check the Radar's kind filter needs:
 * [isSportCategory] is true when one programme's categories name a sport and none says film or series.
 */
object SportsDetector {

    // Declared before the word lists: they are folded with these.
    private val MARKS = Regex("""\p{Mn}+""")
    private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")
    private val LETTER_DIGIT = Regex("""(?<=\p{L})(?=\p{N})|(?<=\p{N})(?=\p{L})""")

    private val SPORTS = words(
        "sport", "sports", "football", "soccer", "fussball", "futbol", "calcio", "voetbal", "futebol",
        "deporte", "deportes", "esporte", "esportes", "desporto", "spor", "спорт", "футбол", "رياضة",
        "cricket", "tennis", "rugby", "hockey", "basketball", "baseball", "nfl", "nba", "nhl", "mlb", "motorsport", "motorsports",
        "f1", "motogp", "boxing", "mma", "ufc", "wrestling", "golf", "cycling", "darts", "snooker",
    )
    private val LEAGUES = words(
        "nfl", "nba", "nhl", "mlb", "ufc", "f1", "formula 1", "motogp", "darts", "premier league", "laliga", "la liga",
        "serie a", "bundesliga", "ligue 1", "champions league", "ipl",
    )
    private val FILMS = words("film", "films", "movie", "movies", "cinema", "serie", "series")
    private val SERIE_A = fold("serie a")

    /** True when one programme's [categories] name a sport and none says film or series. */
    fun isSportCategory(categories: List<String>): Boolean = categories.map(::fold).let { c -> c.none(::saysFilm) && c.any(::namesSport) }

    private fun namesSport(category: String) = SPORTS.foundIn(category) || LEAGUES.foundIn(category)

    // "Serie A" is a league, not a series.
    private fun saysFilm(category: String) = FILMS.foundIn(category.replace(SERIE_A, " "))

    /** " espn 2 fussball ": lower case, no accents, ß as ss, digits apart from letters, spaced for whole-word checks. */
    internal fun fold(text: String): String {
        val plain = MARKS.replace(Normalizer.normalize(text.lowercase().replace("ß", "ss"), Normalizer.Form.NFD), "")
        return " " + LETTER_DIGIT.replace(NON_WORD.replace(plain, " ").trim(), " ") + " "
    }

    private fun words(vararg list: String) = list.map(::fold)

    private fun List<String>.foundIn(folded: String) = any { folded.contains(it) }
}
