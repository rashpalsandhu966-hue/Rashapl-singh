package com.example.agent

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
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

class GeminiVisionBrain {

    companion object {
        private const val TAG = "GeminiVisionBrain"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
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
            "deadline exceeded"
        )
    }

    private val actionItemSchema = Schema.obj(
        properties = mapOf(
            "action" to Schema.enumeration(
                values = ActionType.entries.map { it.wireValue },
                description = "Action type to perform on the Android device"
            ),
            "x" to Schema.integer(description = "Tap X coordinate in actual screen pixels", nullable = true),
            "y" to Schema.integer(description = "Tap Y coordinate in actual screen pixels", nullable = true),
            "x1" to Schema.integer(description = "Swipe start X coordinate in actual screen pixels", nullable = true),
            "y1" to Schema.integer(description = "Swipe start Y coordinate in actual screen pixels", nullable = true),
            "x2" to Schema.integer(description = "Swipe end X coordinate in actual screen pixels", nullable = true),
            "y2" to Schema.integer(description = "Swipe end Y coordinate in actual screen pixels", nullable = true),
            "durationMs" to Schema.integer(description = "Swipe or wait duration in milliseconds", nullable = true),
            "text" to Schema.string(description = "Text to type into the focused input field", nullable = true),
            "app" to Schema.string(description = "App name to open when action is open_app", nullable = true),
            "description" to Schema.string(description = "Short human-readable summary of this action")
        ),
        optionalProperties = listOf("x", "y", "x1", "y1", "x2", "y2", "durationMs", "text", "app")
    )

    private val planSchema = Schema.obj(
        properties = mapOf(
            "thought" to Schema.string(
                description = "Brief visual observation of the current screenshot and reasoning for the next step"
            ),
            "actions" to Schema.array(
                items = actionItemSchema,
                description = "Ordered list of 1 to 3 concrete UI actions for the next step"
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(
            """
            You are VisionPilot, an Android UI navigation agent.
            You inspect a screenshot of the user's phone screen and decide the next 1-3 concrete UI actions to accomplish the user's command.
            Rules:
            - Coordinates MUST match the actual device screen resolution provided in the prompt (0..screenWidth, 0..screenHeight).
            - Scale visually from the screenshot proportions to the exact pixel coordinates.
            - Prefer open_app when the user wants to launch a well-known app and it is not already visible on screen.
            - Use type only after tapping or focusing an editable text box (or include tap then type).
            - If the goal is already visibly completed on the screenshot, return a single action with action="done".
            - Never invent impossible actions; if blocked, explain briefly in thought and return action="done".
            """.trimIndent()
        )
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = planSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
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
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $PRIMARY_MODEL timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $PRIMARY_MODEL hit transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel, FALLBACK_MODEL) }
    }

    suspend fun think(
        command: String,
        screenshot: Bitmap?,
        screenWidth: Int,
        screenHeight: Int,
        stepNumber: Int,
        previousHistory: List<String>
    ): VisionPlan {
        val startMs = SystemClock.elapsedRealtime()
        val historySummary = if (previousHistory.isEmpty()) {
            "None yet (this is step 1)."
        } else {
            previousHistory.joinToString(separator = "\n")
        }

        val promptText = """
            Actual device screen dimensions: ${screenWidth}x${screenHeight} pixels.
            Current loop step: $stepNumber
            User command: "$command"
            Previous actions taken:
            $historySummary

            Analyze the attached screenshot and return the next 1 to 3 actions as JSON.
        """.trimIndent()

        val promptContent = content {
            if (screenshot != null) {
                image(screenshot)
            }
            text(promptText)
        }

        var usedModel = PRIMARY_MODEL
        val rawJson = runWithFallback { model, modelName ->
            usedModel = modelName
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }

        val latencyMs = SystemClock.elapsedRealtime() - startMs
        return parsePlan(rawJson, usedModel, latencyMs)
    }

    private fun parsePlan(rawJson: String, modelUsed: String, latencyMs: Long): VisionPlan {
        val root = JSONObject(rawJson)
        val thought = root.optString("thought", "Visual plan generated.")
        val actionsArray = root.optJSONArray("actions")
        val actions = buildList {
            if (actionsArray != null) {
                for (i in 0 until actionsArray.length()) {
                    val obj = actionsArray.optJSONObject(i) ?: continue
                    val type = ActionType.fromWire(obj.optString("action", "done"))
                    add(
                        AgentAction(
                            type = type,
                            x = obj.optDouble("x", 0.0).toFloat(),
                            y = obj.optDouble("y", 0.0).toFloat(),
                            x1 = obj.optDouble("x1", 0.0).toFloat(),
                            y1 = obj.optDouble("y1", 0.0).toFloat(),
                            x2 = obj.optDouble("x2", 0.0).toFloat(),
                            y2 = obj.optDouble("y2", 0.0).toFloat(),
                            durationMs = obj.optLong("durationMs", 380L).coerceIn(80L, 5000L),
                            text = obj.optString("text", ""),
                            app = obj.optString("app", ""),
                            description = obj.optString("description", type.displayLabel)
                        )
                    )
                }
            }
        }
        return VisionPlan(
            thought = thought,
            actions = if (actions.isEmpty()) {
                listOf(AgentAction(type = ActionType.DONE, description = "No further actions"))
            } else {
                actions
            },
            rawJson = rawJson,
            modelUsed = modelUsed,
            latencyMs = latencyMs
        )
    }
}
