package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AcademicStream
import com.example.model.AttemptPaperReview
import com.example.model.AttemptReviewItem
import com.example.model.ExamAttemptRecord
import com.example.model.ExamResultSummary
import com.example.model.SeenQuestionHistory
import com.example.model.StudentProfile
import com.example.model.SubjectPaperState
import com.example.model.TOTAL_EXAM_QUESTIONS
import com.example.model.UtmeCatalog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Candidate must sign in with Google before accessing cloud data.")

    fun observeProfile(userId: String): Flow<StudentProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        StudentProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProfile(
        fullName: String,
        email: String,
        course: String,
        stream: AcademicStream,
        electiveSubjects: List<String>,
        isExisting: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = fullName.trim().take(100)
            val cleanEmail = email.trim().take(150)
            val cleanCourse = course.trim().take(100)
            require(cleanName.isNotEmpty()) { "Please enter your full name." }
            require(cleanEmail.length >= 3 && cleanEmail.contains("@")) {
                "Please enter a valid email address."
            }
            require(cleanCourse.isNotEmpty()) { "Please enter your target course." }
            require(electiveSubjects.size == 3) {
                "Please select exactly 3 elective subjects alongside Use of English."
            }

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val existingSnap = if (isExisting) docRef.get().await() else null
            if (existingSnap != null && existingSnap.exists()) {
                val updateMap = mapOf(
                    "fullName" to cleanName,
                    "email" to cleanEmail,
                    "course" to cleanCourse,
                    "stream" to stream.name,
                    "electiveSubjects" to electiveSubjects.take(3),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            } else {
                val createMap = mapOf(
                    "userId" to uid,
                    "fullName" to cleanName,
                    "email" to cleanEmail,
                    "course" to cleanCourse,
                    "stream" to stream.name,
                    "electiveSubjects" to electiveSubjects.take(3),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeAttempts(userId: String): Flow<List<ExamAttemptRecord>> = flow {
        val path = "users/$userId/attempts"
        emitAll(
            db.collection("users").document(userId).collection("attempts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExamAttemptRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveCompletedExam(
        examYear: Int,
        course: String,
        durationSeconds: Int,
        papers: List<SubjectPaperState>
    ): Result<ExamResultSummary> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attempts"
        return try {
            val uid = requireUserId()
            require(papers.size == 4) { "UTME exam must contain 4 subjects." }

            val p0 = papers[0]
            val p1 = papers[1]
            val p2 = papers[2]
            val p3 = papers[3]

            val englishCorrect = p0.computeCorrectCount()
            val englishScore = p0.computeScaledScore()
            val s2Correct = p1.computeCorrectCount()
            val s2Score = p1.computeScaledScore()
            val s3Correct = p2.computeCorrectCount()
            val s3Score = p2.computeScaledScore()
            val s4Correct = p3.computeCorrectCount()
            val s4Score = p3.computeScaledScore()

            val totalCorrect = englishCorrect + s2Correct + s3Correct + s4Correct
            val totalScore = (englishScore + s2Score + s3Score + s4Score).coerceIn(0, 400)
            val safeDuration = durationSeconds.coerceIn(0, 7200)

            val attemptRef = db.collection("users").document(uid)
                .collection("attempts").document()
            docPath = attemptRef.path

            val attemptPayload = mapOf(
                "userId" to uid,
                "examYear" to examYear.coerceIn(2020, 2026),
                "course" to course.trim().take(100).ifEmpty { "General Studies" },
                "englishCorrect" to englishCorrect.coerceIn(0, 60),
                "englishScore" to englishScore,
                "subject2Name" to p1.subject.take(80),
                "subject2Correct" to s2Correct.coerceIn(0, 40),
                "subject2Score" to s2Score,
                "subject3Name" to p2.subject.take(80),
                "subject3Correct" to s3Correct.coerceIn(0, 40),
                "subject3Score" to s3Score,
                "subject4Name" to p3.subject.take(80),
                "subject4Correct" to s4Correct.coerceIn(0, 40),
                "subject4Score" to s4Score,
                "totalCorrect" to totalCorrect.coerceIn(0, 180),
                "totalQuestions" to TOTAL_EXAM_QUESTIONS,
                "totalScore" to totalScore,
                "durationSeconds" to safeDuration,
                "createdAt" to FieldValue.serverTimestamp()
            )
            attemptRef.set(attemptPayload).await()

            val reviews = mutableListOf<AttemptPaperReview>()
            val batch = db.batch()
            papers.forEachIndexed { index, paper ->
                val reviewItems = paper.questions.mapIndexed { qIdx, q ->
                    AttemptReviewItem(
                        question = q.questionText,
                        passageOrContext = q.passageOrContext,
                        options = q.options,
                        correctIndex = q.correctIndex,
                        selectedIndex = paper.selectedAnswers[qIdx] ?: -1,
                        explanation = q.explanation,
                        topic = q.topic
                    )
                }
                val reviewMapItems = reviewItems.map { item ->
                    mapOf(
                        "question" to item.question.take(800),
                        "passageOrContext" to item.passageOrContext.take(1600),
                        "options" to item.options.take(4).map { it.take(300) },
                        "correctIndex" to item.correctIndex.coerceIn(0, 3),
                        "selectedIndex" to item.selectedIndex.coerceIn(-1, 3),
                        "explanation" to item.explanation.take(900),
                        "topic" to item.topic.take(80)
                    )
                }
                val paperRef = attemptRef.collection("papers").document("paper_$index")
                batch.set(
                    paperRef,
                    mapOf(
                        "userId" to uid,
                        "subject" to paper.subject.take(80),
                        "examYear" to examYear.coerceIn(2020, 2026),
                        "correctCount" to paper.computeCorrectCount().coerceIn(0, 60),
                        "questionCount" to paper.questions.size.coerceIn(1, 60),
                        "score" to paper.computeScaledScore(),
                        "items" to reviewMapItems,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                reviews.add(
                    AttemptPaperReview(
                        subject = paper.subject,
                        examYear = examYear,
                        correctCount = paper.computeCorrectCount(),
                        questionCount = paper.questions.size,
                        score = paper.computeScaledScore(),
                        items = reviewItems
                    )
                )
            }
            batch.commit().await()

            Result.success(
                ExamResultSummary(
                    attemptId = attemptRef.id,
                    examYear = examYear,
                    course = course,
                    totalScore = totalScore,
                    totalCorrect = totalCorrect,
                    totalQuestions = TOTAL_EXAM_QUESTIONS,
                    durationSeconds = safeDuration,
                    papers = reviews
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadAttemptResult(attempt: ExamAttemptRecord): Result<ExamResultSummary> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attempts/${attempt.id}/papers"
        return try {
            val uid = requireUserId()
            require(attempt.id.isNotBlank()) { "Attempt ID missing." }
            val papersCol = db.collection("users").document(uid)
                .collection("attempts").document(attempt.id)
                .collection("papers")
            docPath = papersCol.path
            val snapshot = papersCol.get().await()

            val orderedDocs = snapshot.documents.sortedBy { it.id }
            val reviews = orderedDocs.map { doc ->
                val rawItems = (doc.get("items") as? List<*>) ?: emptyList<Any>()
                val parsedItems = rawItems.mapNotNull { entry ->
                    val map = entry as? Map<*, *> ?: return@mapNotNull null
                    val opts = (map["options"] as? List<*>)?.map { it.toString() } ?: emptyList()
                    AttemptReviewItem(
                        question = map["question"]?.toString().orEmpty(),
                        passageOrContext = map["passageOrContext"]?.toString().orEmpty(),
                        options = opts,
                        correctIndex = (map["correctIndex"] as? Number)?.toInt() ?: 0,
                        selectedIndex = (map["selectedIndex"] as? Number)?.toInt() ?: -1,
                        explanation = map["explanation"]?.toString().orEmpty(),
                        topic = map["topic"]?.toString().orEmpty()
                    )
                }
                AttemptPaperReview(
                    subject = doc.getString("subject").orEmpty(),
                    examYear = (doc.getLong("examYear") ?: attempt.examYear).toInt(),
                    correctCount = (doc.getLong("correctCount") ?: 0L).toInt(),
                    questionCount = (doc.getLong("questionCount") ?: parsedItems.size.toLong()).toInt(),
                    score = (doc.getLong("score") ?: 0L).toInt(),
                    items = parsedItems
                )
            }

            Result.success(
                ExamResultSummary(
                    attemptId = attempt.id,
                    examYear = attempt.examYear.toInt(),
                    course = attempt.course,
                    totalScore = attempt.totalScore.toInt(),
                    totalCorrect = attempt.totalCorrect.toInt(),
                    totalQuestions = attempt.totalQuestions.toInt(),
                    durationSeconds = attempt.durationSeconds.toInt(),
                    papers = reviews
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun getSeenHistory(subject: String, examYear: Int): SeenQuestionHistory? {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/seenQuestions"
        return try {
            val uid = requireUserId()
            val subjectKey = UtmeCatalog.normalizeSubjectKey(subject)
            val historyKey = "${subjectKey}_$examYear"
            val docRef = db.collection("users").document(uid)
                .collection("seenQuestions").document(historyKey)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) null
            else snap.toObject(
                SeenQuestionHistory::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            null
        }
    }

    suspend fun recordSeenQuestions(
        subject: String,
        examYear: Int,
        newHashes: List<String>,
        newPromptSummaries: List<String>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/seenQuestions"
        return try {
            val uid = requireUserId()
            val subjectKey = UtmeCatalog.normalizeSubjectKey(subject)
            val historyKey = "${subjectKey}_$examYear"
            val docRef = db.collection("users").document(uid)
                .collection("seenQuestions").document(historyKey)
            docPath = docRef.path

            val snap = docRef.get().await()
            val existingHashes = (snap.get("seenHashes") as? List<*>)
                ?.map { it.toString() } ?: emptyList()
            val existingPrompts = (snap.get("recentPrompts") as? List<*>)
                ?.map { it.toString() } ?: emptyList()

            val mergedHashes = (existingHashes + newHashes).distinct().takeLast(300)
            val mergedPrompts = (existingPrompts + newPromptSummaries.map { it.take(120) })
                .distinct()
                .takeLast(40)

            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "seenHashes" to mergedHashes,
                        "recentPrompts" to mergedPrompts,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "subjectKey" to subjectKey,
                        "examYear" to examYear.coerceIn(2020, 2026),
                        "seenHashes" to mergedHashes,
                        "recentPrompts" to mergedPrompts,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
