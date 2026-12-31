package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import kotlin.math.roundToInt

const val COMPULSORY_ENGLISH = "Use of English"
const val ENGLISH_QUESTION_COUNT = 60
const val ELECTIVE_QUESTION_COUNT = 40
const val TOTAL_EXAM_QUESTIONS = ENGLISH_QUESTION_COUNT + (ELECTIVE_QUESTION_COUNT * 3) // 180
const val TOTAL_EXAM_MARKS = 400
const val EXAM_DURATION_SECONDS = 2 * 60 * 60 // 7200s (2 hours)

val UTME_EXAM_YEARS = listOf(2020, 2021, 2022, 2023, 2024, 2025, 2026)

enum class AcademicStream(val label: String, val subtitle: String) {
    SCIENCE("Science", "Engineering, Medicine, Computing & Natural Sciences"),
    ARTS("Arts", "Law, Languages, Humanities & Social Media"),
    COMMERCIAL("Commercial", "Accounting, Economics, Finance & Management");

    companion object {
        fun fromRaw(raw: String): AcademicStream =
            entries.firstOrNull { it.name == raw } ?: SCIENCE
    }
}

data class SubjectCatalogItem(
    val name: String,
    val shortCode: String,
    val stream: AcademicStream,
    val isCrossStream: Boolean = false
)

object UtmeCatalog {
    val allSubjects: List<SubjectCatalogItem> = listOf(
        // Science Subjects
        SubjectCatalogItem("Mathematics", "MTH", AcademicStream.SCIENCE, isCrossStream = true),
        SubjectCatalogItem("Physics", "PHY", AcademicStream.SCIENCE),
        SubjectCatalogItem("Chemistry", "CHM", AcademicStream.SCIENCE),
        SubjectCatalogItem("Biology", "BIO", AcademicStream.SCIENCE),
        SubjectCatalogItem("Agricultural Science", "AGR", AcademicStream.SCIENCE),
        SubjectCatalogItem("Further Mathematics", "FMT", AcademicStream.SCIENCE),
        SubjectCatalogItem("Computer Studies", "CMP", AcademicStream.SCIENCE),
        SubjectCatalogItem("Geography", "GEO", AcademicStream.SCIENCE, isCrossStream = true),
        SubjectCatalogItem("Home Economics", "HEC", AcademicStream.SCIENCE),
        SubjectCatalogItem("Physical & Health Edu.", "PHE", AcademicStream.SCIENCE),

        // Arts Subjects
        SubjectCatalogItem("Literature in English", "LIT", AcademicStream.ARTS),
        SubjectCatalogItem("Government", "GOV", AcademicStream.ARTS, isCrossStream = true),
        SubjectCatalogItem("History", "HIS", AcademicStream.ARTS),
        SubjectCatalogItem("CRS", "CRS", AcademicStream.ARTS),
        SubjectCatalogItem("IRS", "IRS", AcademicStream.ARTS),
        SubjectCatalogItem("Fine Art", "ART", AcademicStream.ARTS),
        SubjectCatalogItem("Music", "MUS", AcademicStream.ARTS),
        SubjectCatalogItem("Yoruba", "YOR", AcademicStream.ARTS),
        SubjectCatalogItem("Igbo", "IGB", AcademicStream.ARTS),
        SubjectCatalogItem("Hausa", "HAU", AcademicStream.ARTS),
        SubjectCatalogItem("French", "FRE", AcademicStream.ARTS),
        SubjectCatalogItem("Arabic", "ARA", AcademicStream.ARTS),

        // Commercial Subjects
        SubjectCatalogItem("Economics", "ECO", AcademicStream.COMMERCIAL, isCrossStream = true),
        SubjectCatalogItem("Commerce", "COM", AcademicStream.COMMERCIAL),
        SubjectCatalogItem("Principles of Accounts", "ACC", AcademicStream.COMMERCIAL),
        SubjectCatalogItem("Book Keeping", "BKP", AcademicStream.COMMERCIAL),
        SubjectCatalogItem("Insurance", "INS", AcademicStream.COMMERCIAL),
        SubjectCatalogItem("Marketing", "MKT", AcademicStream.COMMERCIAL),
        SubjectCatalogItem("Office Practice", "OFP", AcademicStream.COMMERCIAL),
        SubjectCatalogItem("Civic Education", "CIV", AcademicStream.COMMERCIAL, isCrossStream = true),
    )

    val recommendedCourses: Map<AcademicStream, List<CourseSuggestion>> = mapOf(
        AcademicStream.SCIENCE to listOf(
            CourseSuggestion("Medicine & Surgery", listOf("Physics", "Chemistry", "Biology")),
            CourseSuggestion("Computer Science", listOf("Mathematics", "Physics", "Chemistry")),
            CourseSuggestion("Pharmacy", listOf("Physics", "Chemistry", "Biology")),
            CourseSuggestion("Nursing Science", listOf("Physics", "Chemistry", "Biology")),
            CourseSuggestion("Civil Engineering", listOf("Mathematics", "Physics", "Chemistry")),
            CourseSuggestion("Electrical Engineering", listOf("Mathematics", "Physics", "Chemistry")),
            CourseSuggestion("Mechanical Engineering", listOf("Mathematics", "Physics", "Chemistry")),
            CourseSuggestion("Biochemistry", listOf("Physics", "Chemistry", "Biology")),
            CourseSuggestion("Microbiology", listOf("Physics", "Chemistry", "Biology")),
            CourseSuggestion("Agricultural Science", listOf("Chemistry", "Biology", "Agricultural Science")),
        ),
        AcademicStream.ARTS to listOf(
            CourseSuggestion("Law", listOf("Literature in English", "Government", "CRS")),
            CourseSuggestion("Mass Communication", listOf("Literature in English", "Government", "Economics")),
            CourseSuggestion("Political Science", listOf("Government", "Economics", "CRS")),
            CourseSuggestion("International Relations", listOf("Government", "Economics", "History")),
            CourseSuggestion("English & Literary Studies", listOf("Literature in English", "Government", "History")),
            CourseSuggestion("Theatre Arts", listOf("Literature in English", "Government", "Fine Art")),
            CourseSuggestion("Sociology", listOf("Government", "Economics", "History")),
            CourseSuggestion("History & Diplomacy", listOf("History", "Government", "Literature in English")),
        ),
        AcademicStream.COMMERCIAL to listOf(
            CourseSuggestion("Accounting", listOf("Mathematics", "Economics", "Principles of Accounts")),
            CourseSuggestion("Business Administration", listOf("Mathematics", "Economics", "Commerce")),
            CourseSuggestion("Banking & Finance", listOf("Mathematics", "Economics", "Principles of Accounts")),
            CourseSuggestion("Economics", listOf("Mathematics", "Economics", "Government")),
            CourseSuggestion("Marketing", listOf("Mathematics", "Economics", "Marketing")),
            CourseSuggestion("Insurance", listOf("Mathematics", "Economics", "Insurance")),
            CourseSuggestion("Public Administration", listOf("Government", "Economics", "Commerce")),
            CourseSuggestion("Actuarial Science", listOf("Mathematics", "Economics", "Principles of Accounts")),
        )
    )

    fun subjectsForStream(stream: AcademicStream): List<SubjectCatalogItem> {
        val primary = allSubjects.filter { it.stream == stream }
        val others = allSubjects.filter { it.stream != stream }
        return primary + others
    }

    fun normalizeSubjectKey(subject: String): String =
        subject.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(60)
}

data class CourseSuggestion(
    val courseName: String,
    val defaultElectives: List<String>
)

@Keep
@IgnoreExtraProperties
data class StudentProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val course: String = "",
    val stream: String = AcademicStream.SCIENCE.name,
    val electiveSubjects: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val allExamSubjects: List<String>
        get() = listOf(COMPULSORY_ENGLISH) + electiveSubjects.take(3)

    val academicStream: AcademicStream
        get() = AcademicStream.fromRaw(stream)
}

data class ExamQuestion(
    val id: String,
    val subject: String,
    val examYear: Int,
    val questionText: String,
    val passageOrContext: String = "",
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val topic: String = ""
) {
    val stemHash: String
        get() {
            val normalized = questionText.lowercase().replace(Regex("\\s+"), " ").trim()
            val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
            return bytes.take(6).joinToString("") { "%02x".format(it) }
        }
}

data class SubjectPaperState(
    val subject: String,
    val examYear: Int,
    val questions: List<ExamQuestion>,
    val selectedAnswers: Map<Int, Int> = emptyMap(),
    val flaggedIndices: Set<Int> = emptySet()
) {
    val expectedCount: Int
        get() = if (subject == COMPULSORY_ENGLISH) ENGLISH_QUESTION_COUNT else ELECTIVE_QUESTION_COUNT

    val answeredCount: Int get() = selectedAnswers.size

    fun computeCorrectCount(): Int =
        questions.indices.count { idx ->
            selectedAnswers[idx] == questions[idx].correctIndex
        }

    fun computeScaledScore(): Int {
        if (questions.isEmpty()) return 0
        return ((computeCorrectCount().toDouble() / questions.size.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    }
}

@Keep
@IgnoreExtraProperties
data class ExamAttemptRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val examYear: Long = 2026L,
    val course: String = "",
    val englishCorrect: Long = 0L,
    val englishScore: Long = 0L,
    val subject2Name: String = "",
    val subject2Correct: Long = 0L,
    val subject2Score: Long = 0L,
    val subject3Name: String = "",
    val subject3Correct: Long = 0L,
    val subject3Score: Long = 0L,
    val subject4Name: String = "",
    val subject4Correct: Long = 0L,
    val subject4Score: Long = 0L,
    val totalCorrect: Long = 0L,
    val totalQuestions: Long = TOTAL_EXAM_QUESTIONS.toLong(),
    val totalScore: Long = 0L,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class AttemptReviewItem(
    val question: String,
    val passageOrContext: String,
    val options: List<String>,
    val correctIndex: Int,
    val selectedIndex: Int, // -1 if unanswered
    val explanation: String,
    val topic: String
)

data class AttemptPaperReview(
    val subject: String,
    val examYear: Int,
    val correctCount: Int,
    val questionCount: Int,
    val score: Int,
    val items: List<AttemptReviewItem>
)

@Keep
@IgnoreExtraProperties
data class SeenQuestionHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subjectKey: String = "",
    val examYear: Long = 2026L,
    val seenHashes: List<String> = emptyList(),
    val recentPrompts: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ExamResultSummary(
    val attemptId: String,
    val examYear: Int,
    val course: String,
    val totalScore: Int,
    val totalCorrect: Int,
    val totalQuestions: Int,
    val durationSeconds: Int,
    val papers: List<AttemptPaperReview>
)

data class GenerationProgress(
    val completedSubjects: Int,
    val totalSubjects: Int,
    val currentSubject: String,
    val statusDetail: String,
    val generatedCount: Int,
    val totalTargetCount: Int = TOTAL_EXAM_QUESTIONS
)
