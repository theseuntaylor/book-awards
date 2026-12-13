package com.theseuntaylor.bookawards.data

fun List<Nomination>.filterByAwards(selected: Set<Award>): List<Nomination> =
    filter { it.award in selected }
        .sortedWith(compareByDescending<Nomination> { it.year }.thenBy { it.award.displayName })

fun Set<Award>.toggle(award: Award): Set<Award> =
    if (award in this) this - award else this + award

/** One award's books within a year, for the award headings on Home. */
data class AwardGroup(val award: Award, val nominations: List<Nomination>)

/** Splits a year's nominations by award, keeping the list's order (filterByAwards sorts by award name). */
fun List<Nomination>.groupByAward(): List<AwardGroup> =
    groupBy { it.award }.map { (award, nominations) -> AwardGroup(award, nominations) }
