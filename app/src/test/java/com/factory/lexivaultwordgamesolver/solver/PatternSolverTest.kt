package com.factory.lexivaultwordgamesolver.solver

import org.junit.Assert.assertEquals
import org.junit.Test

class PatternSolverTest {

    private val words = mapOf(3 to listOf("cat", "zip", "dog", "zoo", "fez"))

    @Test
    fun `empty filters return all pattern matches`() {
        assertEquals(words[3], PatternSolver.solve("???", words))
    }

    @Test
    fun `excluded letters drop words containing them`() {
        assertEquals(listOf("zip", "dog", "zoo", "fez"), PatternSolver.solve("???", words, excluded = "A"))
    }

    @Test
    fun `required letters keep only words containing all of them`() {
        assertEquals(listOf("zip", "zoo", "fez"), PatternSolver.solve("???", words, required = "Z"))
        assertEquals(listOf("zoo"), PatternSolver.solve("???", words, excluded = "e", required = "zo"))
    }
}
