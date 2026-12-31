package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiQuestionGenerator
import com.example.data.FirestoreRepository
import com.example.model.AcademicStream
import com.example.model.COMPULSORY_ENGLISH
import com.example.model.EXAM_DURATION_SECONDS
import com.example.model.ExamAttemptRecord
import com.example.model.ExamResultSummary
import com.example.model.GenerationProgress
import com.example.model.StudentProfile
import com.example.model.SubjectPaperState
import com.example.model.TOTAL_EXAM_QUESTIONS
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface AppScreen {
    data object Dashboard : AppScreen
    data object ProfileSetup : AppScreen
    data object NovelGuide : AppScreen
    data class ExamLoading(val examYear: Int) : AppScreen
    data object ActiveExam : AppScreen
    data object ResultsReview : AppScreen
    data object History : AppScreen
}

data class ActiveExamUiState(
    val examYear: Int = 2026,
    val course: String = "",
    val papers: List<SubjectPaperState> = emptyList(),
    val activeSubjectIndex: Int = 0,
    val activeQuestionIndex: Int = 0,
    val remainingSeconds: Int = EXAM_DURATION_SECONDS,
    val isSubmitting: Boolean = false,
    val submitError: String? = null
) {
    val activePaper: SubjectPaperState?
        get() = papers.getOrNull(activeSubjectIndex)

    val totalAnswered: Int
        get() = papers.sumOf { it.answeredCount }

    val totalQuestions: Int
        get() = papers.sumOf { it.questions.size }.coerceAtLeast(TOTAL_EXAM_QUESTIONS)
}

class MainViewModel(
    private val repository: FirestoreRepository,
    private val aiGenerator: AiQuestionGenerator,
    val currentUserId: String,
    val authEmail: String,
    val authDisplayName: String
) : ViewModel() {

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val profileState: StateFlow<DataUiState<StudentProfile?>> =
        repository.observeProfile(currentUserId)
            .map<StudentProfile?, DataUiState<StudentProfile?>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Profile observation failed", root)
                emit(DataUiState.Error(root.message ?: "Unable to load student profile."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = DataUiState.Loading
            )

    val attemptsState: StateFlow<DataUiState<List<ExamAttemptRecord>>> =
        repository.observeAttempts(currentUserId)
            .map<List<ExamAttemptRecord>, DataUiState<List<ExamAttemptRecord>>> {
                DataUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Attempts observation failed", root)
                emit(DataUiState.Error(root.message ?: "Unable to load exam history."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = DataUiState.Loading
            )

    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Dashboard)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedYear = MutableStateFlow(2026)
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _profileError = MutableStateFlow<String?>(null)
    val profileError: StateFlow<String?> = _profileError.asStateFlow()

    private val _generationProgress = MutableStateFlow(
        GenerationProgress(0, 4, COMPULSORY_ENGLISH, "Connecting to curriculum generator...", 0)
    )
    val generationProgress: StateFlow<GenerationProgress> = _generationProgress.asStateFlow()

    private val _generationError = MutableStateFlow<String?>(null)
    val generationError: StateFlow<String?> = _generationError.asStateFlow()

    private val _activeExam = MutableStateFlow(ActiveExamUiState())
    val activeExam: StateFlow<ActiveExamUiState> = _activeExam.asStateFlow()

    private val _resultSummary = MutableStateFlow<ExamResultSummary?>(null)
    val resultSummary: StateFlow<ExamResultSummary?> = _resultSummary.asStateFlow()

    private val _isLoadingResult = MutableStateFlow(false)
    val isLoadingResult: StateFlow<Boolean> = _isLoadingResult.asStateFlow()

    private val _resultError = MutableStateFlow<String?>(null)
    val resultError: StateFlow<String?> = _resultError.asStateFlow()

    private var timerJob: Job? = null
    private var generationJob: Job? = null

    fun selectYear(year: Int) {
        _selectedYear.value = year.coerceIn(2020, 2026)
    }

    fun navigateTo(screen: AppScreen) {
        _currentScreen.value = screen
    }

    fun navigateBackToDashboard() {
        generationJob?.cancel()
        _generationError.value = null
        _resultError.value = null
        _currentScreen.value = AppScreen.Dashboard
    }

    fun clearProfileError() {
        _profileError.value = null
    }

    fun saveStudentProfile(
        fullName: String,
        email: String,
        course: String,
        stream: AcademicStream,
        electiveSubjects: List<String>,
        isExisting: Boolean,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            _isSavingProfile.value = true
            _profileError.value = null
            val result = repository.saveProfile(
                fullName = fullName,
                email = email,
                course = course,
                stream = stream,
                electiveSubjects = electiveSubjects,
                isExisting = isExisting
            )
            _isSavingProfile.value = false
            result.fold(
                onSuccess = {
                    _currentScreen.value = AppScreen.Dashboard
                    onSaved()
                },
                onFailure = { err ->
                    _profileError.value = err.message ?: "Could not save profile. Please try again."
                }
            )
        }
    }

    fun startExam(profile: StudentProfile, examYear: Int) {
        generationJob?.cancel()
        _generationError.value = null
        _selectedYear.value = examYear
        _currentScreen.value = AppScreen.ExamLoading(examYear)

        val subjects = profile.allExamSubjects
        if (subjects.size != 4) {
            _generationError.value = "Please select 3 elective subjects in your profile before starting."
            return
        }

        generationJob = viewModelScope.launch {
            val papers = mutableListOf<SubjectPaperState>()
            var totalGenerated = 0

            for ((idx, subject) in subjects.withIndex()) {
                val seenHistory = repository.getSeenHistory(subject, examYear)
                val recentPrompts = seenHistory?.recentPrompts.orEmpty()
                val seenHashes = seenHistory?.seenHashes.orEmpty().toSet()

                val res = aiGenerator.generateSubjectPaper(
                    subject = subject,
                    examYear = examYear,
                    recentPromptsToAvoid = recentPrompts,
                    seenHashes = seenHashes,
                    alreadyGeneratedGlobal = totalGenerated,
                    completedSubjects = idx,
                    onProgress = { progress ->
                        _generationProgress.value = progress
                    }
                )

                val questions = res.getOrElse { err ->
                    _generationError.value = err.message
                        ?: "Failed to prepare $subject ($examYear) questions. Please retry."
                    return@launch
                }

                // Persist newly served stems/hashes so next sitting serves different questions
                repository.recordSeenQuestions(
                    subject = subject,
                    examYear = examYear,
                    newHashes = questions.map { it.stemHash },
                    newPromptSummaries = questions.map { "${it.topic}: ${it.questionText.take(70)}" }
                )

                totalGenerated += questions.size
                papers.add(
                    SubjectPaperState(
                        subject = subject,
                        examYear = examYear,
                        questions = questions
                    )
                )
            }

            _activeExam.value = ActiveExamUiState(
                examYear = examYear,
                course = profile.course,
                papers = papers,
                activeSubjectIndex = 0,
                activeQuestionIndex = 0,
                remainingSeconds = EXAM_DURATION_SECONDS,
                isSubmitting = false,
                submitError = null
            )
            _currentScreen.value = AppScreen.ActiveExam
            startCountdownTimer()
        }
    }

    private fun startCountdownTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_activeExam.value.remainingSeconds > 0 && !_activeExam.value.isSubmitting) {
                delay(1000L)
                val next = (_activeExam.value.remainingSeconds - 1).coerceAtLeast(0)
                _activeExam.value = _activeExam.value.copy(remainingSeconds = next)
                if (next == 0) {
                    submitCurrentExam()
                    break
                }
            }
        }
    }

    fun switchExamSubject(subjectIndex: Int) {
        val current = _activeExam.value
        if (subjectIndex !in current.papers.indices) return
        _activeExam.value = current.copy(
            activeSubjectIndex = subjectIndex,
            activeQuestionIndex = 0
        )
    }

    fun jumpToQuestion(questionIndex: Int) {
        val current = _activeExam.value
        val paper = current.activePaper ?: return
        if (questionIndex !in paper.questions.indices) return
        _activeExam.value = current.copy(activeQuestionIndex = questionIndex)
    }

    fun nextQuestion() {
        val current = _activeExam.value
        val paper = current.activePaper ?: return
        if (current.activeQuestionIndex + 1 < paper.questions.size) {
            _activeExam.value = current.copy(activeQuestionIndex = current.activeQuestionIndex + 1)
        } else if (current.activeSubjectIndex + 1 < current.papers.size) {
            _activeExam.value = current.copy(
                activeSubjectIndex = current.activeSubjectIndex + 1,
                activeQuestionIndex = 0
            )
        }
    }

    fun previousQuestion() {
        val current = _activeExam.value
        if (current.activeQuestionIndex > 0) {
            _activeExam.value = current.copy(activeQuestionIndex = current.activeQuestionIndex - 1)
        } else if (current.activeSubjectIndex > 0) {
            val prevPaper = current.papers[current.activeSubjectIndex - 1]
            _activeExam.value = current.copy(
                activeSubjectIndex = current.activeSubjectIndex - 1,
                activeQuestionIndex = (prevPaper.questions.size - 1).coerceAtLeast(0)
            )
        }
    }

    fun selectAnswer(optionIndex: Int) {
        val current = _activeExam.value
        val paper = current.activePaper ?: return
        val qIdx = current.activeQuestionIndex
        val updatedPapers = current.papers.toMutableList()
        val updatedAnswers = paper.selectedAnswers.toMutableMap().apply {
            put(qIdx, optionIndex)
        }
        updatedPapers[current.activeSubjectIndex] = paper.copy(selectedAnswers = updatedAnswers)
        _activeExam.value = current.copy(papers = updatedPapers)
    }

    fun toggleFlagCurrentQuestion() {
        val current = _activeExam.value
        val paper = current.activePaper ?: return
        val qIdx = current.activeQuestionIndex
        val updatedFlags = paper.flaggedIndices.toMutableSet().apply {
            if (!add(qIdx)) remove(qIdx)
        }
        val updatedPapers = current.papers.toMutableList()
        updatedPapers[current.activeSubjectIndex] = paper.copy(flaggedIndices = updatedFlags)
        _activeExam.value = current.copy(papers = updatedPapers)
    }

    fun submitCurrentExam() {
        val current = _activeExam.value
        if (current.isSubmitting || current.papers.size != 4) return
        timerJob?.cancel()
        _activeExam.value = current.copy(isSubmitting = true, submitError = null)

        val timeSpent = (EXAM_DURATION_SECONDS - current.remainingSeconds).coerceIn(0, EXAM_DURATION_SECONDS)
        viewModelScope.launch {
            val result = repository.saveCompletedExam(
                examYear = current.examYear,
                course = current.course,
                durationSeconds = timeSpent,
                papers = current.papers
            )
            result.fold(
                onSuccess = { summary ->
                    _resultSummary.value = summary
                    _activeExam.value = ActiveExamUiState()
                    _currentScreen.value = AppScreen.ResultsReview
                },
                onFailure = { err ->
                    // Still allow viewing full computed results locally while showing cloud sync warning
                    val localReviews = current.papers.map { paper ->
                        com.example.model.AttemptPaperReview(
                            subject = paper.subject,
                            examYear = paper.examYear,
                            correctCount = paper.computeCorrectCount(),
                            questionCount = paper.questions.size,
                            score = paper.computeScaledScore(),
                            items = paper.questions.mapIndexed { idx, q ->
                                com.example.model.AttemptReviewItem(
                                    question = q.questionText,
                                    passageOrContext = q.passageOrContext,
                                    options = q.options,
                                    correctIndex = q.correctIndex,
                                    selectedIndex = paper.selectedAnswers[idx] ?: -1,
                                    explanation = q.explanation,
                                    topic = q.topic
                                )
                            }
                        )
                    }
                    val totalCorrect = localReviews.sumOf { it.correctCount }
                    val totalScore = localReviews.sumOf { it.score }.coerceIn(0, 400)
                    _resultSummary.value = ExamResultSummary(
                        attemptId = "",
                        examYear = current.examYear,
                        course = current.course,
                        totalScore = totalScore,
                        totalCorrect = totalCorrect,
                        totalQuestions = localReviews.sumOf { it.questionCount },
                        durationSeconds = timeSpent,
                        papers = localReviews
                    )
                    _resultError.value = "Results calculated! Cloud backup failed: ${err.message}"
                    _activeExam.value = ActiveExamUiState()
                    _currentScreen.value = AppScreen.ResultsReview
                }
            )
        }
    }

    fun abandonExam() {
        timerJob?.cancel()
        _activeExam.value = ActiveExamUiState()
        _currentScreen.value = AppScreen.Dashboard
    }

    fun openPastAttempt(attempt: ExamAttemptRecord) {
        viewModelScope.launch {
            _isLoadingResult.value = true
            _resultError.value = null
            _currentScreen.value = AppScreen.ResultsReview
            val res = repository.loadAttemptResult(attempt)
            _isLoadingResult.value = false
            res.fold(
                onSuccess = { summary -> _resultSummary.value = summary },
                onFailure = { err ->
                    _resultError.value = err.message ?: "Unable to load detailed answers for this attempt."
                }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        generationJob?.cancel()
    }
}
