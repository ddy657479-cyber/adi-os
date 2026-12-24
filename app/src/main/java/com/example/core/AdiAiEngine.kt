package com.example.core

import android.util.Log
import com.example.data.CreativeMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AdiAiEngine"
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

sealed interface AiStreamEvent {
    data object Loading : AiStreamEvent
    data class Chunk(val accumulatedText: String) : AiStreamEvent
    data class Completed(val fullText: String) : AiStreamEvent
    data class Failed(val message: String) : AiStreamEvent
}

class AdiAiEngine {
    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemPrompt) },
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val creativeSystemPrompt = """
        أنت محرك الإبداع داخل نظام ADI OS السينمائي المستقبلي.
        تكتب باللغة العربية الفصيحة الحديثة بأسلوب عميق، مبدع، منظم، وواضح.
        تجنب المقدمات الفارغة وابدأ مباشرة بمحتوى قيّم وملهم قابل للتنفيذ أو الاستخدام الإبداعي.
    """.trimIndent()

    private val oracleSystemPrompt = """
        أنت الأوراكل التفاعلي داخل المختبر السري (SECRET LAB) في نظام ADI OS.
        أجب باللغة العربية بنبرة غامضة، تحليلية، ذكية ومختصرة.
        حلّل أسئلة المستخدم وفرضياته وألغازه بأسلوب سينمائي منطقي يثير الفضول، بدون ادعاء قدرات خارقة حقيقية.
    """.trimIndent()

    private val creativePrimary by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW, creativeSystemPrompt)
    }
    private val creativeFallback by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, creativeSystemPrompt)
    }

    private val oraclePrimary by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW, oracleSystemPrompt)
    }
    private val oracleFallback by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, oracleSystemPrompt)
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
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamCreative(mode: CreativeMode, userPrompt: String): Flow<AiStreamEvent> {
        val directive = when (mode) {
            CreativeMode.IDEA -> "ابتكر 3 أفكار رقمية أو مشاريع إبداعية غير تقليدية مع عنوان وجوهر وقيمة مضافة لكل فكرة بناءً على:"
            CreativeMode.STORY -> "اكتب مشهداً أو قصة قصيرة سينمائية غامضة وجذابة باللغة العربية مستوحاة من:"
            CreativeMode.STRATEGY -> "ضع خطة استراتيجية مركزة وعملية من 4 خطوات واضحة لتحقيق:"
            CreativeMode.CONCEPT -> "صمم مفهوماً إبداعياً متكاملاً (الاسم، الرؤية، التجربة البصرية، والعناصر الرئيسية) لـ:"
        }
        return streamWithModels(
            primary = creativePrimary,
            fallback = creativeFallback,
            prompt = "$directive\n$userPrompt"
        )
    }

    fun streamOracle(command: String): Flow<AiStreamEvent> = streamWithModels(
        primary = oraclePrimary,
        fallback = oracleFallback,
        prompt = "تحليل المختبر السري:\n$command"
    )

    private fun streamWithModels(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): Flow<AiStreamEvent> = flow {
        emit(AiStreamEvent.Loading)
        try {
            val fullText = runWithFallback(primary, fallback) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(AiStreamEvent.Chunk(buffer.toString()))
                    }
                }
                buffer.toString()
            }
            if (fullText.isNotBlank()) {
                emit(AiStreamEvent.Completed(fullText.trim()))
            } else {
                emit(AiStreamEvent.Failed("لم يُرجع النموذج أي محتوى. حاول صياغة الطلب بشكل أوضح."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI streaming timed out", e)
            emit(AiStreamEvent.Failed("انتهت مهلة الاستجابة. تحقق من الاتصال وحاول مجدداً."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI generation failed", e)
            emit(AiStreamEvent.Failed(e.localizedMessage ?: "تعذر الاتصال بمحرك الذكاء الاصطناعي."))
        }
    }
}
