package com.factory.lexivaultwordgamesolver.solver

/**
 * Finds every dictionary word that can be built from a rack of letters.
 * The rack may contain '?' characters, each of which acts as a blank tile
 * that can stand in for any single letter (as in Scrabble/Crossplay/Capture).
 */
object AnagramSolver {

    data class Filters(
        val minLength: Int = 2,
        val maxLength: Int = 15,
        val startsWith: String = "",
        val contains: String = "",
        val endsWith: String = ""
    )

    fun solve(
        rack: String,
        wordsByLength: Map<Int, List<String>>,
        filters: Filters
    ): List<String> {
        val normalizedRack = rack.lowercase().filter { it.isLetter() || it == '?' }
        if (normalizedRack.isEmpty()) return emptyList()

        val rackCounts = IntArray(26)
        var blanks = 0
        for (c in normalizedRack) {
            if (c == '?') blanks++ else rackCounts[c - 'a']++
        }

        val startsWith = filters.startsWith.lowercase()
        val contains = filters.contains.lowercase()
        val endsWith = filters.endsWith.lowercase()

        // Starts with / Contains / Ends with letters are tiles already on the board,
        // so they are available in addition to the rack.
        val boardLetters = startsWith.length + contains.length + endsWith.length
        val upperBound = minOf(filters.maxLength, normalizedRack.length + boardLetters)
        if (upperBound < filters.minLength) return emptyList()

        val results = mutableListOf<String>()
        for (length in filters.minLength..upperBound) {
            val bucket = wordsByLength[length] ?: continue
            for (word in bucket) {
                if (!word.startsWith(startsWith) || !word.endsWith(endsWith)) continue
                // Prefix and suffix are separate board tiles, so they must not overlap.
                if (startsWith.length + endsWith.length > word.length) continue
                val middle = word.substring(startsWith.length, word.length - endsWith.length)
                if (fitsWithContains(middle, contains, rackCounts, blanks) ||
                    fitsWithOverlappingContains(word, middle, contains, rackCounts, blanks)
                ) {
                    results.add(word)
                }
            }
        }
        return results
    }

    /**
     * True if [middle] (the word minus its board prefix and suffix) can be played by
     * taking one occurrence of [contains] from the board and the rest from the rack.
     * At least one rack tile must be used.
     */
    private fun fitsWithContains(middle: String, contains: String, rackCounts: IntArray, blanks: Int): Boolean {
        if (contains.isEmpty()) return middle.isNotEmpty() && canFormFromRack(middle, rackCounts, blanks)
        var index = middle.indexOf(contains)
        while (index >= 0) {
            val remainder = middle.removeRange(index, index + contains.length)
            if (remainder.isNotEmpty() && canFormFromRack(remainder, rackCounts, blanks)) return true
            index = middle.indexOf(contains, index + 1)
        }
        return false
    }

    /**
     * Fallback for when [contains] overlaps the Starts with / Ends with letters
     * (e.g. Starts with "ca", Contains "a"). Contains then acts as a plain filter on
     * the whole word, and the middle must come entirely from the rack.
     */
    private fun fitsWithOverlappingContains(
        word: String,
        middle: String,
        contains: String,
        rackCounts: IntArray,
        blanks: Int
    ): Boolean = contains.isNotEmpty() && word.contains(contains) &&
        middle.isNotEmpty() && canFormFromRack(middle, rackCounts, blanks)

    private fun canFormFromRack(word: String, rackCounts: IntArray, blanks: Int): Boolean {
        val wordCounts = IntArray(26)
        for (c in word) {
            val index = c - 'a'
            if (index !in 0..25) return false
            wordCounts[index]++
        }
        var blanksNeeded = 0
        for (i in 0..25) {
            val deficit = wordCounts[i] - rackCounts[i]
            if (deficit > 0) {
                blanksNeeded += deficit
                if (blanksNeeded > blanks) return false
            }
        }
        return true
    }
}
