package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.AiQuestionGenerator
import com.example.data.FirestoreRepository
import com.example.ui.AppScreen
import com.example.ui.DataUiState
import com.example.ui.MainViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.screens.ActiveExamScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExamLoadingScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.NovelGuideScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.ResultsReviewScreen
import com.example.ui.theme.UtmeCbtTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge rendering
        enableEdgeToEdge()

        setContent {
            UtmeCbtTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
private fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener drives navigation */ })
    } else {
        key(user.uid) {
            AuthenticatedAppContent(
                userId = user.uid,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedAppContent(
    userId: String,
    userEmail: String,
    userDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: MainViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    repository = FirestoreRepository(db),
                    aiGenerator = AiQuestionGenerator(),
                    currentUserId = userId,
                    authEmail = userEmail,
                    authDisplayName = userDisplayName
                )
            }
        }
    )

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val attemptsState by vm.attemptsState.collectAsStateWithLifecycle()
    val currentScreen by vm.currentScreen.collectAsStateWithLifecycle()
    val selectedYear by vm.selectedYear.collectAsStateWithLifecycle()
    val isSavingProfile by vm.isSavingProfile.collectAsStateWithLifecycle()
    val profileError by vm.profileError.collectAsStateWithLifecycle()
    val generationProgress by vm.generationProgress.collectAsStateWithLifecycle()
    val generationError by vm.generationError.collectAsStateWithLifecycle()
    val activeExam by vm.activeExam.collectAsStateWithLifecycle()
    val resultSummary by vm.resultSummary.collectAsStateWithLifecycle()
    val isLoadingResult by vm.isLoadingResult.collectAsStateWithLifecycle()
    val resultError by vm.resultError.collectAsStateWithLifecycle()

    when (val pState = profileState) {
        DataUiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Loading candidate profile...")
                }
            }
        }

        is DataUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = pState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { signOut(credentialManager, scope) }) {
                        Text("Sign Out & Retry")
                    }
                }
            }
        }

        is DataUiState.Success -> {
            val profile = pState.data
            val attempts = (attemptsState as? DataUiState.Success)?.data.orEmpty()

            // Force first-time candidate registration if profile hasn't been created yet
            if (profile == null) {
                ProfileSetupScreen(
                    existingProfile = null,
                    defaultName = userDisplayName,
                    defaultEmail = userEmail,
                    isSaving = isSavingProfile,
                    errorMessage = profileError,
                    canNavigateBack = false,
                    onBack = {},
                    onSave = { name, email, course, stream, electives ->
                        vm.saveStudentProfile(
                            fullName = name,
                            email = email,
                            course = course,
                            stream = stream,
                            electiveSubjects = electives,
                            isExisting = false,
                            onSaved = {}
                        )
                    }
                )
            } else {
                when (val screen = currentScreen) {
                    AppScreen.Dashboard -> DashboardScreen(
                        profile = profile,
                        selectedYear = selectedYear,
                        recentAttempts = attempts,
                        onSelectYear = vm::selectYear,
                        onStartExam = { year -> vm.startExam(profile, year) },
                        onOpenNovelGuide = { vm.navigateTo(AppScreen.NovelGuide) },
                        onOpenHistory = { vm.navigateTo(AppScreen.History) },
                        onEditProfile = {
                            vm.clearProfileError()
                            vm.navigateTo(AppScreen.ProfileSetup)
                        },
                        onOpenAttempt = vm::openPastAttempt,
                        onSignOut = { signOut(credentialManager, scope) }
                    )

                    AppScreen.ProfileSetup -> ProfileSetupScreen(
                        existingProfile = profile,
                        defaultName = userDisplayName,
                        defaultEmail = userEmail,
                        isSaving = isSavingProfile,
                        errorMessage = profileError,
                        canNavigateBack = true,
                        onBack = vm::navigateBackToDashboard,
                        onSave = { name, email, course, stream, electives ->
                            vm.saveStudentProfile(
                                fullName = name,
                                email = email,
                                course = course,
                                stream = stream,
                                electiveSubjects = electives,
                                isExisting = true,
                                onSaved = {}
                            )
                        }
                    )

                    AppScreen.NovelGuide -> NovelGuideScreen(
                        selectedYear = selectedYear,
                        onStartPractice = { vm.startExam(profile, selectedYear) },
                        onBack = vm::navigateBackToDashboard
                    )

                    is AppScreen.ExamLoading -> ExamLoadingScreen(
                        examYear = screen.examYear,
                        progress = generationProgress,
                        errorMessage = generationError,
                        onRetry = { vm.startExam(profile, screen.examYear) },
                        onCancel = vm::navigateBackToDashboard
                    )

                    AppScreen.ActiveExam -> ActiveExamScreen(
                        state = activeExam,
                        onSelectSubject = vm::switchExamSubject,
                        onSelectAnswer = vm::selectAnswer,
                        onToggleFlag = vm::toggleFlagCurrentQuestion,
                        onPrevious = vm::previousQuestion,
                        onNext = vm::nextQuestion,
                        onJumpToQuestion = vm::jumpToQuestion,
                        onSubmit = vm::submitCurrentExam,
                        onAbandon = vm::abandonExam
                    )

                    AppScreen.ResultsReview -> ResultsReviewScreen(
                        result = resultSummary,
                        isLoading = isLoadingResult,
                        warningMessage = resultError,
                        onRetakeYear = { year -> vm.startExam(profile, year) },
                        onBackHome = vm::navigateBackToDashboard
                    )

                    AppScreen.History -> HistoryScreen(
                        attempts = attempts,
                        onOpenAttempt = vm::openPastAttempt,
                        onStartFirstExam = { vm.startExam(profile, selectedYear) },
                        onBack = vm::navigateBackToDashboard
                    )
                }
            }
        }
    }
}
