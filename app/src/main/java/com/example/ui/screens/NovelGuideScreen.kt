package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R

private data class CharacterNote(val name: String, val role: String)

private val novelCharacters = listOf(
    CharacterNote("Ade Deji", "Narrator & protagonist. Scores 8 A's and 1 B in WAEC, dreams of becoming an ophthalmologist, and overcomes grief and street hawking through discipline and integrity."),
    CharacterNote("Mr. Mike", "Ade's devoted single father and company secretary. His sudden death from a seizure and laryngospasm after the celebratory zoo trip sets Ade's trials in motion."),
    CharacterNote("Mrs. Deji", "Stern lawyer and trader married to Uncle Deji. Exploits Ade by forcing him into full-time street hawking and seizing his earnings; later loses her sight and receives Ade's forgiveness."),
    CharacterNote("Uncle Deji", "Ade's guardian who remains passive beside his wife and later struggles with vices and deep regret over Ade's mistreatment."),
    CharacterNote("Similoluwa (Simi)", "Uncle and Mrs. Deji's empathetic young daughter who secretly smuggles study and medical books to encourage Ade."),
    CharacterNote("Mr. Fredrick & Mr. Gideon", "Mentors who guide Ade in goal-setting, resilience, time management, and keeping hope alive during his hardest years."),
    CharacterNote("David", "Ade's proud cousin who initially shows hostility before earning a scholarship to study abroad.")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelGuideScreen(
    selectedYear: Int,
    onStartPractice: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_banner_novel_1798755499211)
    } else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("novel_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = "Wounds to Wings",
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AsyncImage(
                    model = R.drawable.img_banner_novel_1798755499211,
                    contentDescription = "Wounds to Wings novel artwork",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(20.dp))
                )

                Column {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "COMPULSORY ENGLISH NOVEL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Wounds to Wings: A Journey of Reclamation and Rise",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "By Samuel Adekoya",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Plot Overview", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "After celebrating an outstanding WAEC result (8 A's and 1 B) at the zoo with his father Mr. Mike, brilliant teenager Ade Deji loses his father suddenly to a seizure and laryngospasm. Placed under Uncle Deji and his harsh wife Mrs. Deji, Ade is forced off graphic design training into grueling street hawking while dreaming of becoming an ophthalmologist. Supported secretly by cousin Simi and mentored by Mr. Fredrick and Mr. Gideon, Ade refuses crime, rises through grit and education, and ultimately chooses forgiveness and reclamation when he reunites with his former tormentors.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Key Characters", style = MaterialTheme.typography.titleMedium)
                        novelCharacters.forEach { character ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = character.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = character.role,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Major Themes to Watch in UTME",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        listOf(
                            "Resilience & turning trauma ('wounds') into elevation ('wings').",
                            "Education & mentorship as tools for social liberation.",
                            "Forgiveness & reconciliation over bitterness.",
                            "Extended family exploitation & domestic injustice.",
                            "Moral integrity despite economic desperation."
                        ).forEach { theme ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("•", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Text(
                                    text = theme,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onStartPractice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("novel_practice_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Start $selectedYear CBT Exam (Includes Novel Qs)",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
