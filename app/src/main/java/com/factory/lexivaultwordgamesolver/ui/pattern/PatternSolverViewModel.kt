package com.factory.lexivaultwordgamesolver.ui.pattern

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.factory.lexivaultwordgamesolver.billing.PremiumLimits
import com.factory.lexivaultwordgamesolver.billing.PremiumManager
import com.factory.lexivaultwordgamesolver.data.WordRepository
import com.factory.lexivaultwordgamesolver.solver.ScoringSystem
import com.factory.lexivaultwordgamesolver.solver.ScrabbleScorer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class PatternSolverUiState(
    val pattern: String = "",
    val excluded: String = "",
    val required: String = "",
    val scoringSystem: ScoringSystem = ScoringSystem.SCRABBLE,
    val results: List<String> = emptyList(),
    val savedWords: Set<String> = emptySet(),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val isPremium: Boolean = false,
    val error: String? = null,
    /** Set instead of [results] when the searched pattern had no ? wildcards. */
    val wordCheck: WordCheck? = null
) {
    val visibleResults: List<String>
        get() = if (isPremium) results else results.take(PremiumLimits.FREE_RESULT_LIMIT)

    val canSaveMoreWords: Boolean
        get() = isPremium || savedWords.size < PremiumLimits.FREE_SAVED_WORDS_LIMIT
}

data class WordCheck(val word: String, val isValid: Boolean)

class PatternSolverViewModel(
    private val repository: WordRepository,
    private val premiumManager: PremiumManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(PatternSolverUiState())
    val uiState: StateFlow<PatternSolverUiState> = _uiState.asStateFlow()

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

    fun onPatternChanged(value: String) {
        _uiState.value = _uiState.value.copy(
            pattern = value
                .map { if (it in WILDCARD_ALIASES) '?' else it }
                .filter { it.isLetter() || it == '?' }
                .joinToString("")
                .take(15)
        )
    }

    private companion object {
        /** Characters users commonly type for a single unknown letter; shown as '?'. */
        const val WILDCARD_ALIASES = "._*"
    }

    fun onExcludedChanged(value: String) {
        _uiState.value = _uiState.value.copy(excluded = normalizeLetters(value))
    }

    fun onRequiredChanged(value: String) {
        _uiState.value = _uiState.value.copy(required = normalizeLetters(value))
    }

    private fun normalizeLetters(value: String): String =
        value.lowercase().filter { it in 'a'..'z' }.toSet().joinToString("")

    fun onScoringSystemChanged(system: ScoringSystem) {
        if (!_uiState.value.isPremium && system == ScoringSystem.WORDS_WITH_FRIENDS) return
        _uiState.value = _uiState.value.copy(
            scoringSystem = system,
            results = sortByScore(_uiState.value.results, system)
        )
    }

    fun search() {
        val state = _uiState.value
        val pattern = state.pattern
        if (pattern.isBlank()) return
        // Cancel any in-flight search so a slower, stale one can't overwrite newer results.
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSearching = true, error = null)
            try {
                if ('?' !in pattern) {
                    val word = pattern.lowercase()
                    val isValid = repository.isValidWord(word)
                    _uiState.value = _uiState.value.copy(
                        results = emptyList(),
                        wordCheck = WordCheck(word, isValid),
                        isSearching = false,
                        hasSearched = true
                    )
                    return@launch
                }
                val found = sortByScore(
                    repository.findWordsFromPattern(pattern, state.excluded, state.required),
                    _uiState.value.scoringSystem
                )
                _uiState.value = _uiState.value.copy(
                    results = found,
                    wordCheck = null,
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

    private fun sortByScore(words: List<String>, system: ScoringSystem): List<String> =
        words.sortedWith(compareByDescending<String> { ScrabbleScorer.score(it, system) }.thenBy { it })
}
