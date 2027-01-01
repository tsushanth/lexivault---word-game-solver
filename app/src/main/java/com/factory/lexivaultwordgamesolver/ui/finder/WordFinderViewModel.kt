package com.factory.lexivaultwordgamesolver.ui.finder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.factory.lexivaultwordgamesolver.billing.PremiumLimits
import com.factory.lexivaultwordgamesolver.billing.PremiumManager
import com.factory.lexivaultwordgamesolver.data.WordRepository
import com.factory.lexivaultwordgamesolver.solver.AnagramSolver
import com.factory.lexivaultwordgamesolver.solver.ScoringSystem
import com.factory.lexivaultwordgamesolver.solver.ScrabbleScorer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class SortOrder(val label: String) {
    SCORE_DESC("Highest score"),
    LENGTH_DESC("Longest first"),
    ALPHABETICAL("A to Z")
}

data class WordFinderUiState(
    val rack: String = "",
    val startsWith: String = "",
    val contains: String = "",
    val endsWith: String = "",
    val minLength: Int = 2,
    val maxLength: Int = 15,
    val sortOrder: SortOrder = SortOrder.SCORE_DESC,
    val scoringSystem: ScoringSystem = ScoringSystem.SCRABBLE,
    val results: List<String> = emptyList(),
    /** The rack used for the last search; results are scored against it. */
    val searchedRack: String = "",
    val savedWords: Set<String> = emptySet(),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val isPremium: Boolean = false,
    val error: String? = null
) {
    val visibleResults: List<String>
        get() = if (isPremium) results else results.take(PremiumLimits.FREE_RESULT_LIMIT)

    val canSaveMoreWords: Boolean
        get() = isPremium || savedWords.size < PremiumLimits.FREE_SAVED_WORDS_LIMIT
}

class WordFinderViewModel(
    private val repository: WordRepository,
    private val premiumManager: PremiumManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(WordFinderUiState())
    val uiState: StateFlow<WordFinderUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeSavedWordSet().collectLatest { saved ->
                _uiState.value = _uiState.value.copy(savedWords = saved)
            }
        }
        viewModelScope.launch {
            premiumManager.isPremiumFlow.collectLatest { isPremium ->
                _uiState.value = _uiState.value.copy(isPremium = isPremium)
            }
        }
    }

    fun onRackChanged(value: String) {
        // '*' is a common alias for a blank tile; spaces are stripped, not treated as blanks.
        val rack = value.map { if (it == '*') '?' else it }
            .filter { it.isLetter() || it == '?' }
            .joinToString("")
            .take(20)
        _uiState.value = _uiState.value.copy(rack = rack)
    }

    fun onStartsWithChanged(value: String) {
        if (!_uiState.value.isPremium) return
        _uiState.value = _uiState.value.copy(startsWith = value.filter { it.isLetter() }.take(15))
    }

    fun onContainsChanged(value: String) {
        if (!_uiState.value.isPremium) return
        _uiState.value = _uiState.value.copy(contains = value.filter { it.isLetter() }.take(15))
    }

    fun onEndsWithChanged(value: String) {
        if (!_uiState.value.isPremium) return
        _uiState.value = _uiState.value.copy(endsWith = value.filter { it.isLetter() }.take(15))
    }

    fun onLengthRangeChanged(min: Int, max: Int) {
        _uiState.value = _uiState.value.copy(minLength = min, maxLength = max)
    }

    fun onSortOrderChanged(order: SortOrder) {
        if (!_uiState.value.isPremium && order != SortOrder.SCORE_DESC) return
        val state = _uiState.value
        _uiState.value = state.copy(
            sortOrder = order,
            results = sortResults(state.results, order, state.searchedRack, state.scoringSystem)
        )
    }

    fun onScoringSystemChanged(system: ScoringSystem) {
        val state = _uiState.value
        if (!state.isPremium && system == ScoringSystem.WORDS_WITH_FRIENDS) return
        _uiState.value = state.copy(
            scoringSystem = system,
            results = sortResults(state.results, state.sortOrder, state.searchedRack, system)
        )
    }

    fun search() {
        val state = _uiState.value
        if (state.rack.isBlank()) return
        // Cancel any in-flight search so a slower, stale one can't overwrite newer results.
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSearching = true, error = null)
            val filters = AnagramSolver.Filters(
                minLength = state.minLength,
                maxLength = state.maxLength,
                startsWith = state.startsWith,
                contains = state.contains,
                endsWith = state.endsWith
            )
            try {
                val found = repository.findWordsFromLetters(state.rack, filters)
                // Filter letters are board tiles: score them as real letters, not blanks.
                val scoringRack = state.rack + state.startsWith + state.contains + state.endsWith
                _uiState.value = _uiState.value.copy(
                    results = sortResults(found, _uiState.value.sortOrder, scoringRack, _uiState.value.scoringSystem),
                    searchedRack = scoringRack,
                    isSearching = false,
                    hasSearched = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSearching = false,
                    hasSearched = true,
                    error = "Couldn't load the dictionary. Please try again."
                )
            }
        }
    }

    /** Returns false (without saving) if a free user has hit the saved-words cap and the word isn't already saved. */
    fun toggleSaved(word: String): Boolean {
        val state = _uiState.value
        if (!state.savedWords.contains(word) && !state.canSaveMoreWords) return false
        viewModelScope.launch { repository.toggleSaved(word) }
        return true
    }

    private fun sortResults(words: List<String>, order: SortOrder, rack: String, system: ScoringSystem): List<String> {
        return when (order) {
            SortOrder.SCORE_DESC -> words.sortedWith(
                compareByDescending<String> { ScrabbleScorer.scoreWithRack(it, rack, system) }
                    .thenByDescending { it.length }
            )
            SortOrder.LENGTH_DESC -> words.sortedWith(compareByDescending<String> { it.length }.thenBy { it })
            SortOrder.ALPHABETICAL -> words.sorted()
        }
    }
}
