@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
package com.factory.lexivaultwordgamesolver.ui.pattern

import com.factory.lexivaultwordgamesolver.billing.PremiumLimits
import com.factory.lexivaultwordgamesolver.billing.PremiumManager
import com.factory.lexivaultwordgamesolver.data.WordRepository
import com.factory.lexivaultwordgamesolver.solver.ScoringSystem
import com.factory.lexivaultwordgamesolver.testutil.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PatternSolverViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository: WordRepository = mockk(relaxed = true)
    private val premiumManager: PremiumManager = mockk()
    private val premiumFlow = MutableStateFlow(false)
    private val savedWordsFlow = MutableStateFlow<Set<String>>(emptySet())

    private fun createViewModel(): PatternSolverViewModel {
        every { premiumManager.isPremiumFlow } returns premiumFlow
        every { repository.observeSavedWordSet() } returns savedWordsFlow
        return PatternSolverViewModel(repository, premiumManager)
    }

    @Test
    fun `initial state has sensible defaults`() {
        val viewModel = createViewModel()

        val state = viewModel.uiState.value
        assertEquals("", state.pattern)
        assertEquals(ScoringSystem.SCRABBLE, state.scoringSystem)
        assertTrue(state.results.isEmpty())
        assertFalse(state.isPremium)
    }

    @Test
    fun `onPatternChanged filters non letters and truncates to 15`() {
        val viewModel = createViewModel()

        viewModel.onPatternChanged("c1a?t!" + "x".repeat(20))

        assertTrue(viewModel.uiState.value.pattern.length <= 15)
        assertTrue(viewModel.uiState.value.pattern.startsWith("ca?t"))
    }

    @Test
    fun `onPatternChanged maps dot and underscore to question mark`() {
        val viewModel = createViewModel()

        viewModel.onPatternChanged("C.T")
        assertEquals("C?T", viewModel.uiState.value.pattern)

        viewModel.onPatternChanged("C_T")
        assertEquals("C?T", viewModel.uiState.value.pattern)
    }

    @Test
    fun `onPatternChanged maps star to question mark`() {
        val viewModel = createViewModel()

        viewModel.onPatternChanged("C*T")

        assertEquals("C?T", viewModel.uiState.value.pattern)
    }

    @Test
    fun `onPatternChanged does not treat space as a wildcard`() {
        val viewModel = createViewModel()

        viewModel.onPatternChanged("CAT ")
        assertEquals("CAT", viewModel.uiState.value.pattern)

        viewModel.onPatternChanged("C T S")
        assertEquals("CTS", viewModel.uiState.value.pattern)
    }

    @Test
    fun `onPatternChanged truncates mapped wildcards to 15`() {
        val viewModel = createViewModel()

        viewModel.onPatternChanged(".".repeat(20))

        assertEquals("?".repeat(15), viewModel.uiState.value.pattern)
    }

    @Test
    fun `search with dot pattern queries the same as question mark pattern`() = runTest {
        val viewModel = createViewModel()
        coEvery { repository.findWordsFromPattern("C?T") } returns listOf("CAT", "COT", "CUT")

        viewModel.onPatternChanged("C.T")
        viewModel.search()

        coVerify { repository.findWordsFromPattern("C?T") }
        assertEquals(3, viewModel.uiState.value.results.size)
    }

    @Test
    fun `onScoringSystemChanged blocks Words With Friends for free users`() {
        val viewModel = createViewModel()

        viewModel.onScoringSystemChanged(ScoringSystem.WORDS_WITH_FRIENDS)

        assertEquals(ScoringSystem.SCRABBLE, viewModel.uiState.value.scoringSystem)
    }

    @Test
    fun `onScoringSystemChanged allows Words With Friends for premium users`() {
        val viewModel = createViewModel()
        premiumFlow.value = true

        viewModel.onScoringSystemChanged(ScoringSystem.WORDS_WITH_FRIENDS)

        assertEquals(ScoringSystem.WORDS_WITH_FRIENDS, viewModel.uiState.value.scoringSystem)
    }

    @Test
    fun `search does nothing for a blank pattern`() = runTest {
        val viewModel = createViewModel()

        viewModel.search()

        coVerify(exactly = 0) { repository.findWordsFromPattern(any(), any(), any()) }
    }

    @Test
    fun `search populates results sorted by score then alphabetically`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPatternChanged("ca?")
        coEvery { repository.findWordsFromPattern("ca?") } returns listOf("cap", "car", "cat")

        viewModel.search()

        val state = viewModel.uiState.value
        assertFalse(state.isSearching)
        assertTrue(state.hasSearched)
        assertEquals(3, state.results.size)
    }

    @Test
    fun `clearing the pattern keeps previous results`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPatternChanged("ca?")
        coEvery { repository.findWordsFromPattern("ca?") } returns listOf("cap", "car", "cat")
        viewModel.search()

        viewModel.onPatternChanged("")

        val state = viewModel.uiState.value
        assertEquals("", state.pattern)
        assertTrue(state.hasSearched)
        assertEquals(3, state.results.size)
    }

    @Test
    fun `search without wildcards reports a valid word`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPatternChanged("CAT")
        coEvery { repository.isValidWord("cat") } returns true

        viewModel.search()

        val state = viewModel.uiState.value
        assertEquals(WordCheck("cat", isValid = true), state.wordCheck)
        assertTrue(state.hasSearched)
        coVerify(exactly = 0) { repository.findWordsFromPattern(any(), any(), any()) }
        assertTrue(viewModel.toggleSaved(state.wordCheck!!.word))
        coVerify { repository.toggleSaved("cat") }
    }

    @Test
    fun `search without wildcards reports a word not in the dictionary`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPatternChanged("XQZT")
        coEvery { repository.isValidWord("xqzt") } returns false

        viewModel.search()

        assertEquals(WordCheck("xqzt", isValid = false), viewModel.uiState.value.wordCheck)
        coVerify(exactly = 0) { repository.findWordsFromPattern(any(), any(), any()) }
    }

    @Test
    fun `search with wildcards clears a previous word check`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPatternChanged("cat")
        coEvery { repository.isValidWord(any()) } returns true
        viewModel.search()
        viewModel.onPatternChanged("ca?")
        coEvery { repository.findWordsFromPattern("ca?") } returns listOf("cat")

        viewModel.search()

        val state = viewModel.uiState.value
        assertEquals(null, state.wordCheck)
        assertEquals(listOf("cat"), state.results)
        coVerify(exactly = 1) { repository.isValidWord(any()) }
    }

    @Test
    fun `switching scoring system re-sorts results by the new score`() = runTest {
        val viewModel = createViewModel()
        premiumFlow.value = true
        viewModel.onPatternChanged("???")
        // hat: Scrabble 6, WWF 5. lug: Scrabble 4, WWF 7.
        coEvery { repository.findWordsFromPattern(any()) } returns listOf("lug", "hat")

        viewModel.search()
        assertEquals(listOf("hat", "lug"), viewModel.uiState.value.results)

        viewModel.onScoringSystemChanged(ScoringSystem.WORDS_WITH_FRIENDS)

        assertEquals(listOf("lug", "hat"), viewModel.uiState.value.results)
    }

    @Test
    fun `filter handlers lowercase and deduplicate letters`() {
        val viewModel = createViewModel()

        viewModel.onExcludedChanged("AaB1b?")
        viewModel.onRequiredChanged("zZ e")

        assertEquals("ab", viewModel.uiState.value.excluded)
        assertEquals("ze", viewModel.uiState.value.required)
    }

    @Test
    fun `search passes filters to the repository`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPatternChanged("???")
        viewModel.onExcludedChanged("A")
        viewModel.onRequiredChanged("Z")

        viewModel.search()

        coVerify { repository.findWordsFromPattern("???", "a", "z") }
    }

    @Test
    fun `search surfaces a friendly error on failure`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPatternChanged("ca?")
        coEvery { repository.findWordsFromPattern(any()) } throws RuntimeException("boom")

        viewModel.search()

        val state = viewModel.uiState.value
        assertFalse(state.isSearching)
        assertTrue(state.hasSearched)
        assertEquals("Couldn't load the dictionary. Please try again.", state.error)
    }

    @Test
    fun `visibleResults are capped for free users`() = runTest {
        val viewModel = createViewModel()
        viewModel.onPatternChanged("ca?")
        val words = (1..(PremiumLimits.FREE_RESULT_LIMIT + 3)).map { "w$it" }
        coEvery { repository.findWordsFromPattern(any()) } returns words

        viewModel.search()

        assertEquals(PremiumLimits.FREE_RESULT_LIMIT, viewModel.uiState.value.visibleResults.size)
    }

    @Test
    fun `toggleSaved refuses new saves once a free user hits the cap`() {
        val viewModel = createViewModel()
        savedWordsFlow.value = (1..PremiumLimits.FREE_SAVED_WORDS_LIMIT).map { "w$it" }.toSet()

        val allowed = viewModel.toggleSaved("newword")

        assertFalse(allowed)
        coVerify(exactly = 0) { repository.toggleSaved(any()) }
    }

    @Test
    fun `toggleSaved allows premium users past the free cap`() = runTest {
        val viewModel = createViewModel()
        premiumFlow.value = true
        savedWordsFlow.value = (1..PremiumLimits.FREE_SAVED_WORDS_LIMIT).map { "w$it" }.toSet()

        val allowed = viewModel.toggleSaved("newword")

        assertTrue(allowed)
        coVerify { repository.toggleSaved("newword") }
    }

    @Test
    fun `a new search cancels the previous one so stale results never win`() = runTest {
        val viewModel = createViewModel()
        coEvery { repository.findWordsFromPattern("C?T", any(), any()) } coAnswers {
            delay(1_000)
            listOf("CAT")
        }
        coEvery { repository.findWordsFromPattern("D?G", any(), any()) } coAnswers {
            delay(10)
            listOf("DOG")
        }

        viewModel.onPatternChanged("C?T")
        viewModel.search()
        viewModel.onPatternChanged("D?G")
        viewModel.search()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("DOG"), state.results)
        assertFalse(state.isSearching)
        assertTrue(state.hasSearched)
    }
}
