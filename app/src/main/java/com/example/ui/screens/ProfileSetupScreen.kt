package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AcademicStream
import com.example.model.COMPULSORY_ENGLISH
import com.example.model.StudentProfile
import com.example.model.UtmeCatalog

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileSetupScreen(
    existingProfile: StudentProfile?,
    defaultName: String,
    defaultEmail: String,
    isSaving: Boolean,
    errorMessage: String?,
    canNavigateBack: Boolean,
    onBack: () -> Unit,
    onSave: (
        fullName: String,
        email: String,
        course: String,
        stream: AcademicStream,
        electiveSubjects: List<String>
    ) -> Unit
) {
    if (canNavigateBack) {
        BackHandler { onBack() }
    }

    var fullName by remember(existingProfile?.id) {
        mutableStateOf(existingProfile?.fullName?.ifBlank { defaultName } ?: defaultName)
    }
    var email by remember(existingProfile?.id) {
        mutableStateOf(existingProfile?.email?.ifBlank { defaultEmail } ?: defaultEmail)
    }
    var selectedStream by remember(existingProfile?.id) {
        mutableStateOf(existingProfile?.academicStream ?: AcademicStream.SCIENCE)
    }
    var course by remember(existingProfile?.id) {
        mutableStateOf(
            existingProfile?.course?.ifBlank {
                UtmeCatalog.recommendedCourses[AcademicStream.SCIENCE]?.first()?.courseName.orEmpty()
            } ?: UtmeCatalog.recommendedCourses[AcademicStream.SCIENCE]?.first()?.courseName.orEmpty()
        )
    }
    val selectedElectives = remember(existingProfile?.id) {
        mutableStateListOf<String>().apply {
            val initial = existingProfile?.electiveSubjects
            if (!initial.isNullOrEmpty()) {
                addAll(initial.take(3))
            } else {
                addAll(listOf("Physics", "Chemistry", "Biology"))
            }
        }
    }
    var localError by remember { mutableStateOf<String?>(null) }

    val availableSubjects = remember(selectedStream) {
        UtmeCatalog.subjectsForStream(selectedStream)
    }
    val courseSuggestions = remember(selectedStream) {
        UtmeCatalog.recommendedCourses[selectedStream].orEmpty()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (canNavigateBack) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("profile_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (existingProfile == null) "Candidate Registration" else "Edit Profile & Subjects",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Use of English (60) + 3 electives (40 each)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = {
                            localError = null
                            when {
                                fullName.trim().isEmpty() ->
                                    localError = "Please enter your full name."
                                email.trim().length < 3 || !email.contains("@") ->
                                    localError = "Please enter a valid email address."
                                course.trim().isEmpty() ->
                                    localError = "Please enter or pick your target course."
                                selectedElectives.size != 3 ->
                                    localError = "Select exactly 3 elective subjects (currently ${selectedElectives.size}/3)."
                                else -> onSave(
                                    fullName.trim(),
                                    email.trim(),
                                    course.trim(),
                                    selectedStream,
                                    selectedElectives.toList()
                                )
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .height(54.dp)
                            .testTag("save_profile_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Saving Profile...")
                        } else {
                            Text(
                                text = "Save Combination (${selectedElectives.size + 1}/4 Subjects)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                val displayError = localError ?: errorMessage
                if (!displayError.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                // Candidate Details
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Student Details",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("full_name_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email Address") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("email_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                // Stream Selector
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose Your Academic Stream",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AcademicStream.entries.forEach { stream ->
                            val isSelected = stream == selectedStream
                            val icon = when (stream) {
                                AcademicStream.SCIENCE -> Icons.Filled.Science
                                AcademicStream.ARTS -> Icons.Filled.Palette
                                AcademicStream.COMMERCIAL -> Icons.Filled.AccountBalance
                            }
                            Surface(
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stream_${stream.name.lowercase()}")
                                    .clickable {
                                        selectedStream = stream
                                        val firstRec = UtmeCatalog.recommendedCourses[stream]?.firstOrNull()
                                        if (firstRec != null) {
                                            course = firstRec.courseName
                                            selectedElectives.clear()
                                            selectedElectives.addAll(firstRec.defaultElectives)
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = stream.label,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Text(
                                        text = stream.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Target Course
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Intended Course of Study",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    OutlinedTextField(
                        value = course,
                        onValueChange = { course = it },
                        label = { Text("Course (e.g., Medicine & Surgery, Law)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("course_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Text(
                        text = "Quick-pick ${selectedStream.label} courses (auto-fills subjects):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        courseSuggestions.forEach { rec ->
                            val isSelected = course.equals(rec.courseName, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    course = rec.courseName
                                    selectedElectives.clear()
                                    selectedElectives.addAll(rec.defaultElectives)
                                },
                                label = { Text(rec.courseName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            )
                        }
                    }
                }

                // Subject Selector (All Science, Arts & Commercial)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Exam Subject Combination",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Surface(
                            color = if (selectedElectives.size == 3)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "${selectedElectives.size}/3 Electives",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selectedElectives.size == 3)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Locked Compulsory Use of English
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Compulsory subject",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$COMPULSORY_ENGLISH (Compulsory)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "60 Questions • Includes Wounds to Wings novel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Text(
                                text = "100 marks",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text(
                        text = "Pick any 3 subjects across Science, Arts & Commercial (40 questions each = 100 marks each):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableSubjects.forEach { item ->
                            val isSelected = item.name in selectedElectives
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    localError = null
                                    if (isSelected) {
                                        selectedElectives.remove(item.name)
                                    } else if (selectedElectives.size < 3) {
                                        selectedElectives.add(item.name)
                                    } else {
                                        localError = "You can select exactly 3 elective subjects. Tap one selected subject to replace it."
                                    }
                                },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = {
                                    Text("${item.name} (${item.stream.label.take(3)})")
                                },
                                modifier = Modifier.testTag("subject_chip_${UtmeCatalog.normalizeSubjectKey(item.name)}")
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
