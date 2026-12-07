package com.factory.lexivaultwordgamesolver.solver

import org.junit.Assert.assertEquals
import org.junit.Test

class ScrabbleScorerTest {

    @Test
    fun `blank-filled letter scores zero`() {
        assertEquals(5, ScrabbleScorer.score("cat", ScoringSystem.SCRABBLE))
        assertEquals(4, ScrabbleScorer.scoreWithRack("cat", "CA?", ScoringSystem.SCRABBLE))
        assertEquals(setOf(2), ScrabbleScorer.blankIndices("cat", "CA?"))
    }

    @Test
    fun `without blanks scoreWithRack equals score`() {
        for (system in ScoringSystem.values()) {
            for (word in listOf("cat", "act", "tact", "a")) {
                assertEquals(ScrabbleScorer.score(word, system), ScrabbleScorer.scoreWithRack(word, "tacto", system))
            }
        }
        assertEquals(emptySet<Int>(), ScrabbleScorer.blankIndices("tact", "tacto"))
    }

    @Test
    fun `repeated short letter marks last occurrences`() {
        assertEquals(setOf(3), ScrabbleScorer.blankIndices("tact", "tac?"))
        assertEquals(setOf(0, 3), ScrabbleScorer.blankIndices("tact", "ac??"))
        assertEquals(1, ScrabbleScorer.scoreWithRack("quiz", "?i??", ScoringSystem.SCRABBLE))
        assertEquals(21, ScrabbleScorer.scoreWithRack("quiz", "QI?Z", ScoringSystem.SCRABBLE))
    }
}
