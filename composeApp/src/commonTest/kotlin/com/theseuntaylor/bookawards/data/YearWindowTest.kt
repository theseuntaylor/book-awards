package com.theseuntaylor.bookawards.data

import kotlin.test.Test
import kotlin.test.assertEquals

// How splitting books between Home and the Library can go wrong: an off-by-one at the boundary year, so a
// year shows in both places or in neither; books dated after the device's year disappearing from both; and
// shelves in the wrong order, or a shelf that doesn't put winners first, then group by award.
class YearWindowTest {

    private fun book(year: Int, award: Award = Award.BOOKER, status: NominationStatus = NominationStatus.LONGLIST) =
        Nomination(award, year, "Book $year ${award.name} ${status.name}", "Author", status)

    @Test
    fun homeHoldsTheCurrentYearAndTheTwoBefore() {
        assertEquals(2024, firstHomeYear(2026))
    }

    @Test
    fun everyYearLandsInExactlyOnePlace() {
        val books = (2020..2028).map { book(it) }

        assertEquals(listOf(2024, 2025, 2026, 2027, 2028), books.forHome(2026).map { it.year })
        assertEquals(listOf(2020, 2021, 2022, 2023), books.forLibrary(2026).map { it.year })
    }

    @Test
    fun shelvesRunNewestFirstWithWinnersFirstThenByAward() {
        val pulitzerWinner = book(2020, Award.PULITZER, NominationStatus.WINNER)
        val bookerWinner = book(2020, Award.BOOKER, NominationStatus.WINNER)
        val bookerShortlist = book(2020, Award.BOOKER, NominationStatus.SHORTLIST)
        val nbaFinalist = book(2020, Award.NATIONAL_BOOK_AWARD, NominationStatus.FINALIST)
        val older = book(2019)

        val shelves = listOf(older, bookerShortlist, nbaFinalist, pulitzerWinner, bookerWinner).shelvesByYear()

        assertEquals(listOf(2020, 2019), shelves.map { it.first })
        assertEquals(listOf(bookerWinner, pulitzerWinner, bookerShortlist, nbaFinalist), shelves.first().second)
    }

    @Test
    fun noBooksMeansNoShelves() {
        assertEquals(emptyList(), emptyList<Nomination>().shelvesByYear())
    }
}
