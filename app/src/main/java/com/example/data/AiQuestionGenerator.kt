package com.example.data

import android.util.Log
import com.example.model.COMPULSORY_ENGLISH
import com.example.model.ExamQuestion
import com.example.model.GenerationProgress
import com.example.model.TOTAL_EXAM_QUESTIONS
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "AiQuestionGen"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private data class BatchSpec(
    val label: String,
    val count: Int,
    val sectionFocus: String
)

class AiQuestionGenerator {

    private val questionBatchSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "topic" to Schema.string(description = "Short UTME syllabus topic name"),
                        "passage" to Schema.string(description = "Optional short reading passage or context, empty string if standalone"),
                        "question" to Schema.string(description = "Clear official UTME multiple-choice question stem"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 distinct answer choices without A/B/C/D prefixes"
                        ),
                        "correctIndex" to Schema.integer(description = "0-based index (0, 1, 2, or 3) of the single correct option"),
                        "explanation" to Schema.string(description = "Concise step-by-step official solution or justification")
                    ),
                    optionalProperties = listOf("passage")
                ),
                description = "List of generated UTME objective questions"
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(
            "You are a senior Nigerian UTME (JAMB) chief examiner crafting authentic, " +
                "curriculum-aligned objective examination questions. Every question MUST follow " +
                "the current NERDC/UTME official syllabus, have EXACTLY 4 distinct options " +
                "(no leading 'A.', 'B.', 'C.', 'D.' letters), exactly one unambiguous correct answer " +
                "indicated by correctIndex (0-3), and a clear, concise explanation teaching the student why. " +
                "Always vary question structure, numbers, contexts, and distractors so candidates " +
                "receive fresh non-repeating practice every sitting. Avoid markdown formatting inside fields."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = questionBatchSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateSubjectPaper(
        subject: String,
        examYear: Int,
        recentPromptsToAvoid: List<String>,
        seenHashes: Set<String>,
        alreadyGeneratedGlobal: Int,
        completedSubjects: Int,
        onProgress: (GenerationProgress) -> Unit
    ): Result<List<ExamQuestion>> {
        val batches = batchesForSubject(subject)
        val collected = mutableListOf<ExamQuestion>()
        val localHashes = seenHashes.toMutableSet()
        val sessionSeed = UUID.randomUUID().toString().take(8)

        return try {
            for ((batchIdx, batch) in batches.withIndex()) {
                currentCoroutineContext().ensureActive()
                onProgress(
                    GenerationProgress(
                        completedSubjects = completedSubjects,
                        totalSubjects = 4,
                        currentSubject = subject,
                        statusDetail = "$examYear • ${batch.label} (${collected.size}/${batches.sumOf { it.count }})",
                        generatedCount = alreadyGeneratedGlobal + collected.size,
                        totalTargetCount = TOTAL_EXAM_QUESTIONS
                    )
                )

                val prompt = buildBatchPrompt(
                    subject = subject,
                    examYear = examYear,
                    batch = batch,
                    batchIndex = batchIdx + 1,
                    totalBatches = batches.size,
                    sessionSeed = "$sessionSeed-$batchIdx-${System.currentTimeMillis() % 10000}",
                    avoidStems = (recentPromptsToAvoid + collected.map { it.questionText.take(80) })
                        .distinct()
                        .takeLast(40)
                )

                val jsonString = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (jsonString.isBlank()) {
                    throw IllegalStateException("Empty response received for $subject (${batch.label}).")
                }

                val parsedBatch = parseQuestionsJson(
                    jsonString = jsonString,
                    subject = subject,
                    examYear = examYear,
                    batchIndex = batchIdx
                )

                if (parsedBatch.isEmpty()) {
                    throw IllegalStateException("No valid questions returned for $subject (${batch.label}).")
                }

                for (q in parsedBatch) {
                    val hash = q.stemHash
                    if (hash !in localHashes) {
                        localHashes.add(hash)
                        collected.add(q)
                    } else if (collected.size < batches.sumOf { it.count }) {
                        // Keep only if strictly needed to avoid short paper count
                        collected.add(q)
                    }
                }
            }

            val targetCount = batches.sumOf { it.count }
            Result.success(collected.take(targetCount))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timed out generating $subject for $examYear", e)
            Result.failure(
                IllegalStateException("Timed out generating $subject ($examYear). Please check your connection and try again.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate $subject ($examYear)", e)
            Result.failure(e)
        }
    }

    private fun batchesForSubject(subject: String): List<BatchSpec> {
        if (subject == COMPULSORY_ENGLISH) {
            return listOf(
                BatchSpec(
                    label = "Wounds to Wings Novel & Comprehension",
                    count = 20,
                    sectionFocus = "First 10 questions MUST be strictly based on the prescribed novel " +
                        "'Wounds to Wings: A Journey of Reclamation and Rise' by Samuel Adekoya " +
                        "(characters: Ade Deji narrator who scored 8 A's and 1 B in WAEC, late father Mr. Mike " +
                        "who died of sudden seizure/laryngospasm after the celebratory zoo trip, Uncle Deji, " +
                        "harsh lawyer/trader Mrs. Deji who forced Ade into street hawking and later lost her sight, " +
                        "loyal cousin Similoluwa/Simi who smuggled medical books, mentors Mr. Fredrick the counselor " +
                        "and Mr. Gideon, cousin David who got a scholarship abroad, Ade's dream of becoming an " +
                        "ophthalmologist, themes of resilience, mentorship, forgiveness, and reclamation). " +
                        "Next 10 questions MUST include a concise original 150-word passage in the 'passage' field " +
                        "followed by 5 comprehension inference/vocabulary questions and 5 cloze/register fill-in-the-blank items."
                ),
                BatchSpec(
                    label = "Lexis & Structure",
                    count = 20,
                    sectionFocus = "Official UTME Lexis & Structure: 5 nearest-in-meaning (synonyms), " +
                        "5 opposite-in-meaning (antonyms), 5 sentence interpretations/idiomatic expressions, " +
                        "and 5 sentence completion/concord/tenses/prepositions/phrasal verbs questions."
                ),
                BatchSpec(
                    label = "Oral English & Speech Forms",
                    count = 20,
                    sectionFocus = "Official UTME Oral English: 5 vowel sound identification (same sound as underlined), " +
                        "5 consonant sound identification, 4 rhyming words, 3 primary word stress (show stressed " +
                        "syllable in CAPITAL LETTERS e.g. pho-TO-gra-phy), and 3 emphatic stress questions " +
                        "(show emphasized word in CAPITAL LETTERS)."
                )
            )
        }

        val (partA, partB) = syllabusFocusForSubject(subject)
        return listOf(
            BatchSpec(
                label = "Part 1 (Q1–Q20)",
                count = 20,
                sectionFocus = partA
            ),
            BatchSpec(
                label = "Part 2 (Q21–Q40)",
                count = 20,
                sectionFocus = partB
            )
        )
    }

    private fun syllabusFocusForSubject(subject: String): Pair<String, String> = when (subject) {
        "Mathematics" -> Pair(
            "Number bases, indices, logarithms, surds, sets, polynomials, quadratic/simultaneous equations, variation, sequences & series (AP/GP), inequalities, matrices & determinants.",
            "Plane geometry, circle theorems, mensuration, coordinate geometry, trigonometry (identities/bearings/angles of elevation), differentiation & integration, permutations/combinations, probability, and statistics."
        )
        "Physics" -> Pair(
            "Units & dimensions, scalars/vectors, kinematics, Newton's laws, momentum, work/energy/power, circular motion, gravitation, elasticity, fluid statics/pressure, heat & thermodynamics.",
            "Waves & sound, reflection/refraction & optical instruments, electrostatics, current electricity & circuits, magnetism, electromagnetic induction, AC circuits, radioactivity, photoelectric effect & semiconductors."
        )
        "Chemistry" -> Pair(
            "Separation techniques, atomic structure, periodicity, chemical bonding, stoichiometry/mole concept, gas laws, kinetic theory, acids/bases/salts, chemical equilibrium & reaction rates.",
            "Energetics/enthalpy, redox & electrochemistry, metals & non-metals (halogens, sulphur, nitrogen, carbon), air/water pollution, alkanes/alkenes/alkynes, alcohols, carboxylic acids, esters, polymers & biomolecules."
        )
        "Biology" -> Pair(
            "Cell structure & function, living organisms classification, nutrition, transport in plants & animals, respiration, excretion, homeostasis, coordination & sense organs.",
            "Reproduction in plants & animals, growth, genetics & Mendelian inheritance, DNA/variation, evolution, ecology (food webs, succession, biomes, conservation), microorganisms & diseases."
        )
        "Economics" -> Pair(
            "Basic economic concepts, PPF, demand & supply, elasticity, utility & consumer choice, production & cost curves, market structures (perfect competition, monopoly, oligopoly).",
            "National income accounting, money & banking, inflation & deflation, public finance & taxation, international trade & balance of payments, economic development, ECOWAS/OPEC/IMF, population & agriculture."
        )
        "Government" -> Pair(
            "Basic concepts (power, authority, sovereignty, democracy, federalism), constitutions, organs of government, political parties, pressure groups, public opinion, electoral systems & civil service.",
            "Pre-colonial Nigerian systems (Hausa-Fulani, Yoruba, Igbo), colonial administration, nationalism, Nigerian constitutional development (1922–1999), military rule, foreign policy, AU, ECOWAS, UN & Commonwealth."
        )
        "Literature in English" -> Pair(
            "Literary terms & figures of speech, prose comprehension, unseen poetry analysis, elements of drama and characterization following the current UTME Literature syllabus.",
            "African & Non-African prose, drama, and poetry themes, narrative techniques, tone, mood, diction, dramatic irony, tragedy/comedy conventions, and literary appreciation."
        )
        "Commerce" -> Pair(
            "Evolution of commerce, occupation, production, home trade (retail/wholesale), foreign trade, documents in commerce, customs & excise, business units (sole prop, partnership, companies).",
            "Banking, insurance principles, warehousing, transportation, communication, advertising & sales promotion, consumer protection, capital markets/Nigerian Stock Exchange & business environment."
        )
        "Principles of Accounts" -> Pair(
            "Accounting concepts/conventions, double-entry bookkeeping, books of original entry, cash book & petty cash, bank reconciliation, trial balance, correction of errors & suspense account.",
            "Final accounts of sole trader (adjustments, accruals, depreciation, bad debts), control accounts, incomplete records, partnership accounts, non-profit receipts & payments, manufacturing accounts, company shares & ratios."
        )
        "CRS" -> Pair(
            "Old Testament: Creation, Covenant (Abraham, Moses), Sovereignty of God, Leadership (Joseph, Joshua, Deborah, Gideon, Samuel, Saul, David, Solomon), Division of Kingdom & Prophets (Elijah, Amos, Hosea, Isaiah, Jeremiah).",
            "New Testament: Birth/baptism/temptation of Jesus, miracles, parables, Sermon on the Mount, crucifixion & resurrection, Pentecost, early church in Acts, Pauline epistles (justification, love, civic duties, spiritual gifts)."
        )
        "IRS" -> Pair(
            "Quranic revelation & compilation, selected Surahs/Tafsir, Tawhid & articles of faith, Hadith collections (An-Nawawi), Islamic jurisprudence (Fiqh) & pillars of Islam.",
            "Seerah (life of Prophet Muhammad SAW in Makkah & Madinah), Rightly Guided Caliphs, Islamic moral values, family & inheritance law, jihad/peace, and Islam in West Africa."
        )
        else -> Pair(
            "Core foundational principles, terminology, classifications, historical context, and analytical problem-solving strictly aligned to the first half of the current official UTME syllabus for $subject.",
            "Applied concepts, real-world Nigerian/global scenarios, calculations/interpretations where relevant, and advanced topics from the second half of the current official UTME syllabus for $subject."
        )
    }

    private fun buildBatchPrompt(
        subject: String,
        examYear: Int,
        batch: BatchSpec,
        batchIndex: Int,
        totalBatches: Int,
        sessionSeed: String,
        avoidStems: List<String>
    ): String {
        val avoidBlock = if (avoidStems.isEmpty()) {
            "No previous questions yet for this student."
        } else {
            "CRITICAL — Do NOT repeat or paraphrase any of these previously answered questions:\n" +
                avoidStems.joinToString(separator = "\n") { "- $it" }
        }

        return """
Generate EXACTLY ${batch.count} fresh, official UTME (JAMB) multiple-choice questions.
Subject: $subject
Exam Year Edition: $examYear UTME (keep this year's paper distinct from other years)
Batch: $batchIndex of $totalBatches — ${batch.label}
Unique Freshness Seed: $sessionSeed

Curriculum Focus:
${batch.sectionFocus}

Rules:
1. Return EXACTLY ${batch.count} items in the "questions" array.
2. Each question must have 4 distinct plausible options in "options" without A/B/C/D labels.
3. "correctIndex" must be an integer 0, 1, 2, or 3 matching the single unambiguously correct option.
4. Keep "passage" as "" for standalone questions (only populate for reading/cloze passages).
5. Provide a clear teaching "explanation" for every question.
6. Ensure questions match the academic rigour of the $examYear UTME exam and Nigerian secondary school curriculum.

$avoidBlock
        """.trimIndent()
    }

    private fun parseQuestionsJson(
        jsonString: String,
        subject: String,
        examYear: Int,
        batchIndex: Int
    ): List<ExamQuestion> {
        val root = JSONObject(jsonString)
        val array = root.optJSONArray("questions") ?: return emptyList()
        val results = mutableListOf<ExamQuestion>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val questionText = obj.optString("question").trim()
            val optsArray = obj.optJSONArray("options") ?: continue
            val options = mutableListOf<String>()
            for (j in 0 until optsArray.length()) {
                val opt = optsArray.optString(j).trim()
                if (opt.isNotEmpty()) options.add(opt)
            }
            if (questionText.isBlank() || options.size < 4) continue
            val correctIndex = obj.optInt("correctIndex", 0).coerceIn(0, 3)
            val explanation = obj.optString("explanation").trim()
                .ifBlank { "Review this syllabus concept carefully for the UTME exam." }
            val passage = obj.optString("passage").trim()
            val topic = obj.optString("topic").trim().ifBlank { subject }

            results.add(
                ExamQuestion(
                    id = "${subject}_${examYear}_b${batchIndex}_q$i",
                    subject = subject,
                    examYear = examYear,
                    questionText = questionText,
                    passageOrContext = passage,
                    options = options.take(4),
                    correctIndex = correctIndex,
                    explanation = explanation,
                    topic = topic
                )
            )
        }
        return results
    }
}
