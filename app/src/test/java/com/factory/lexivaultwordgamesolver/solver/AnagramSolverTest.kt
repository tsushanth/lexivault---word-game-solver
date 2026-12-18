package com.factory.lexivaultwordgamesolver.solver

import org.junit.Assert.assertEquals
import org.junit.Test

class AnagramSolverTest {

    private val words = mapOf(
        2 to listOf("at", "ta"),
        3 to listOf("cat", "act", "tac"),
        4 to listOf("tact", "cact")
    )

    private fun solve(rack: String, filters: AnagramSolver.Filters) = AnagramSolver.solve(rack, words, filters)

    @Test
    fun `no filters only uses rack tiles`() {
        assertEquals(listOf("at", "ta"), solve("at", AnagramSolver.Filters()))
    }

    @Test
    fun `contains letter is a board tile`() {
        assertEquals(listOf("cat", "act", "tac"), solve("at", AnagramSolver.Filters(contains = "C")))
    }

    @Test
    fun `starts with letter is a board tile`() {
        assertEquals(listOf("cat"), solve("at", AnagramSolver.Filters(startsWith = "c")))
    }

    @Test
    fun `ends with letter is a board tile and is not counted twice`() {
        // "cact" would need a second C from the rack.
        assertEquals(listOf("tac"), solve("at", AnagramSolver.Filters(endsWith = "c")))
    }

    @Test
    fun `contains tries each occurrence of the substring`() {
        // "tact" with board T: removing the first T leaves "act" (formable), so it matches.
        assertEquals(listOf("tact"), solve("act", AnagramSolver.Filters(minLength = 4, contains = "t")))
    }

    @Test
    fun `overlapping prefix and suffix do not share a tile`() {
        assertEquals(emptyList<String>(), solve("a", AnagramSolver.Filters(startsWith = "ca", endsWith = "at")))
        assertEquals(listOf("cat"), solve("a", AnagramSolver.Filters(startsWith = "c", endsWith = "t")))
    }

    @Test
    fun `at least one rack tile must be used`() {
        assertEquals(emptyList<String>(), solve("z", AnagramSolver.Filters(contains = "cat")))
    }

    @Test
    fun `contains that overlaps starts with or ends with still matches`() {
        // CACT: board "ca", rack supplies "ct".
        assertEquals(listOf("cat", "cact"), solve("cat", AnagramSolver.Filters(startsWith = "ca", contains = "a")))
        assertEquals(listOf("cat"), solve("at", AnagramSolver.Filters(startsWith = "c", contains = "ca")))
        assertEquals(listOf("tac"), solve("ta", AnagramSolver.Filters(endsWith = "c", contains = "ac")))
    }

    @Test
    fun `blanks cover the remainder`() {
        assertEquals(listOf("cact"), solve("a?", AnagramSolver.Filters(minLength = 4, startsWith = "c", endsWith = "t")))
    }
}
