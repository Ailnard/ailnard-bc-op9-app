package io.github.ailnard.bikecomputer.core

/**
 * Seiten im Kreis wischen (Wunsch Simon): Der Pager bekommt sehr viele virtuelle Seiten,
 * die reihum auf die echten Seiten abgebildet werden. Gestartet wird in der Mitte,
 * damit man in beide Richtungen praktisch unbegrenzt weiterwischen kann.
 */
class PageLoop(val pageCount: Int) {
    init {
        require(pageCount > 0) { "pageCount muss positiv sein" }
    }

    /** Anzahl virtueller Seiten für den Pager. */
    val virtualCount: Int = pageCount * ROUNDS

    /** Echte Seite zu einer virtuellen Seite. */
    fun page(virtual: Int): Int = Math.floorMod(virtual, pageCount)

    /** Virtuelle Startseite in der Mitte, die auf die echte Seite [page] zeigt. */
    fun start(page: Int): Int {
        require(page in 0 until pageCount) { "Seite $page außerhalb 0..${pageCount - 1}" }
        return (ROUNDS / 2) * pageCount + page
    }

    companion object {
        /** 10 000 Runden: Bei 8 Seiten wären das 40 000 Wischer in eine Richtung. */
        const val ROUNDS = 10_000
    }
}
