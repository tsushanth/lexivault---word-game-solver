package com.factory.lexivaultwordgamesolver.ui.components

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.factory.lexivaultwordgamesolver.solver.ScoringSystem
import com.factory.lexivaultwordgamesolver.solver.ScrabbleScorer

@Composable
fun WordResultRow(
    word: String,
    scoringSystem: ScoringSystem,
    isSaved: Boolean,
    onToggleSaved: () -> Unit,
    modifier: Modifier = Modifier,
    rack: String? = null
) {
    val blanks = remember(word, rack) { rack?.let { ScrabbleScorer.blankIndices(word, it) } ?: emptySet() }
    val score = remember(word, scoringSystem, rack) {
        if (rack != null) ScrabbleScorer.scoreWithRack(word, rack, scoringSystem) else ScrabbleScorer.score(word, scoringSystem)
    }
    val blankColor = MaterialTheme.colorScheme.error
    val upper = word.uppercase()
    val wordText = remember(upper, blanks, blankColor) {
        buildAnnotatedString {
            upper.forEachIndexed { i, c ->
                if (i in blanks) withStyle(SpanStyle(color = blankColor)) { append(c) } else append(c)
            }
        }
    }
    val wordDescription = if (blanks.isEmpty()) upper else
        "$upper, blank used for " + blanks.sorted().joinToString(", ") { upper[it].toString() }
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copyWord = {
        clipboard.setText(AnnotatedString(upper))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        // Android 13+ shows its own clipboard confirmation, so only toast on older versions.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, "Copied $upper", Toast.LENGTH_SHORT).show()
        }
    }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(upper) { detectTapGestures(onLongPress = { copyWord() }) }
            .semantics(mergeDescendants = true) {
                onLongClick(label = "Copy word") { copyWord(); true }
            },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = wordText,
                    modifier = Modifier.semantics { contentDescription = wordDescription },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${word.length} letters · $score pts",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggleSaved()
            }) {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (isSaved) "Remove from saved words" else "Save word",
                    tint = if (isSaved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
