package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AttemptReviewItem
import com.example.model.ExamResultSummary
import com.example.ui.theme.CorrectGreen
import com.example.ui.theme.CorrectGreenContainer
import com.example.ui.theme.FlagAmber
import com.example.ui.theme.FlagAmberContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.WrongRed
import com.example.ui.theme.WrongRedContainer

private enum class ReviewFilter(val label: String) {
    ALL("All"),
    CORRECT("Correct"),
    WRONG("Wrong"),
    SKIPPED("Skipped")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsReviewScreen(
    result: ExamResultSummary?,
    isLoading: Boolean,
    warningMessage: String?,
    onRetakeYear: (Int) -> Unit,
    onBackHome: () -> Unit
) {
    BackHandler { onBackHome() }

    var selectedPaperIdx by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(ReviewFilter.ALL) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBackHome, modifier = Modifier.testTag("results_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard"
                        )
                    }
                },
                title = {
                    Text(
                        text = if (result != null) "${result.examYear} Score & Answers" else "Exam Results",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Loading full question & answer review...")
                    }
                }
                result == null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = warningMessage ?: "No result available.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Button(onClick = onBackHome) { Text("Back to Dashboard") }
                    }
                }
                else -> {
                    val activePaper = result.papers.getOrNull(selectedPaperIdx.coerceIn(0, (result.papers.size - 1).coerceAtLeast(0)))
                    val filteredItems = remember(activePaper, filter) {
                        activePaper?.items?.mapIndexed { idx, item -> idx to item }
                            ?.filter { (_, item) ->
                                when (filter) {
                                    ReviewFilter.ALL -> true
                                    ReviewFilter.CORRECT -> item.selectedIndex == item.correctIndex
                                    ReviewFilter.WRONG -> item.selectedIndex != -1 && item.selectedIndex != item.correctIndex
                                    ReviewFilter.SKIPPED -> item.selectedIndex == -1
                                }
                            }.orEmpty()
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (!warningMessage.isNullOrBlank()) {
                            item {
                                Surface(
                                    color = FlagAmberContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = warningMessage,
                                        color = FlagAmber,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        // Aggregate 400-Mark Hero Card
                        item {
                            val readinessText = when {
                                result.totalScore >= 300 -> "Outstanding — Highly Competitive!"
                                result.totalScore >= 250 -> "Strong Performance — Merit Ready!"
                                result.totalScore >= 200 -> "Good Foundation — Keep Pushing!"
                                else -> "Keep Practising — You Can Beat This!"
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(24.dp),
                                tonalElevation = 2.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("results_hero_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                                ) {
                                    ScoreRingGauge(
                                        score = result.totalScore,
                                        maxScore = 400,
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${result.examYear} UTME RESULT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = readinessText,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${result.totalCorrect}/${result.totalQuestions} correct • Time used ${formatDurationHms(result.durationSeconds)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = result.course,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }

                        // Per-Subject Breakdown (400 = 4 × 100)
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Subject Score Breakdown",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                result.papers.forEach { paper ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(14.dp),
                                        tonalElevation = 1.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = paper.subject,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${paper.correctCount}/${paper.questionCount}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = "${paper.score}/100",
                                                        fontFamily = MonoFontFamily,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                            LinearProgressIndicator(
                                                progress = { (paper.score / 100f).coerceIn(0f, 1f) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(7.dp)
                                                    .clip(RoundedCornerShape(50)),
                                                color = when {
                                                    paper.score >= 70 -> CorrectGreen
                                                    paper.score >= 50 -> FlagAmber
                                                    else -> WrongRed
                                                },
                                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Action Buttons
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onBackHome,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("results_home_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Dashboard")
                                }
                                Button(
                                    onClick = { onRetakeYear(result.examYear) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("retake_fresh_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retake Fresh")
                                }
                            }
                        }

                        // Full Answers & Explanations Header
                        if (result.papers.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "All Questions, Answers & Explanations",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    ScrollableTabRow(
                                        selectedTabIndex = selectedPaperIdx.coerceIn(0, result.papers.lastIndex),
                                        edgePadding = 0.dp,
                                        containerColor = MaterialTheme.colorScheme.background
                                    ) {
                                        result.papers.forEachIndexed { idx, p ->
                                            Tab(
                                                selected = idx == selectedPaperIdx,
                                                onClick = { selectedPaperIdx = idx },
                                                text = { Text("${p.subject} (${p.score})") }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ReviewFilter.entries.forEach { rf ->
                                            FilterChip(
                                                selected = filter == rf,
                                                onClick = { filter = rf },
                                                label = { Text(rf.label) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (filteredItems.isEmpty()) {
                                item {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "No questions match the '${filter.label}' filter for this subject.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(filteredItems) { _, (origIdx, item) ->
                                    ReviewQuestionCard(questionNumber = origIdx + 1, item = item)
                                }
                            }
                        }

                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreRingGauge(
    score: Int,
    maxScore: Int,
    accentColor: Color,
    trackColor: Color
) {
    val sweep = ((score.toFloat() / maxScore.toFloat()).coerceIn(0f, 1f)) * 360f
    Box(
        modifier = Modifier.size(104.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                fontFamily = MonoFontFamily,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "/ $maxScore",
                fontFamily = MonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReviewQuestionCard(
    questionNumber: Int,
    item: AttemptReviewItem
) {
    val isCorrect = item.selectedIndex == item.correctIndex
    val isSkipped = item.selectedIndex == -1
    val letters = listOf("A", "B", "C", "D")

    val statusColor = when {
        isCorrect -> CorrectGreen
        isSkipped -> FlagAmber
        else -> WrongRed
    }
    val statusBg = when {
        isCorrect -> CorrectGreenContainer
        isSkipped -> FlagAmberContainer
        else -> WrongRedContainer
    }
    val statusIcon = when {
        isCorrect -> Icons.Filled.CheckCircle
        isSkipped -> Icons.Filled.RemoveCircleOutline
        else -> Icons.Filled.Cancel
    }
    val statusLabel = when {
        isCorrect -> "Correct"
        isSkipped -> "Unanswered"
        else -> "Incorrect"
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Q$questionNumber • ${item.topic}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(color = statusBg, shape = RoundedCornerShape(50)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = statusLabel,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (item.passageOrContext.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.passageOrContext,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Text(
                text = item.question,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            item.options.forEachIndexed { optIdx, text ->
                val isAnswer = optIdx == item.correctIndex
                val isUserPick = optIdx == item.selectedIndex
                val bg = when {
                    isAnswer -> CorrectGreenContainer
                    isUserPick && !isAnswer -> WrongRedContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                }
                val fg = when {
                    isAnswer -> CorrectGreen
                    isUserPick && !isAnswer -> WrongRed
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Surface(
                    color = bg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${letters.getOrElse(optIdx) { "?" }}.",
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = text,
                            color = fg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAnswer) {
                            Text(
                                text = "Answer",
                                style = MaterialTheme.typography.labelSmall,
                                color = CorrectGreen,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (isUserPick) {
                            Text(
                                text = "Yours",
                                style = MaterialTheme.typography.labelSmall,
                                color = WrongRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Explanation Box
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Explanation",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}
