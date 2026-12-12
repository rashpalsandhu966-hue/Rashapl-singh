package com.example.agent

import android.graphics.Bitmap

enum class ActionType(val wireValue: String, val displayLabel: String) {
    TAP("tap", "Tap"),
    SWIPE("swipe", "Swipe"),
    SCROLL_DOWN("scroll_down", "Scroll Down"),
    SCROLL_UP("scroll_up", "Scroll Up"),
    TYPE("type", "Type Text"),
    BACK("back", "Back"),
    HOME("home", "Home"),
    OPEN_APP("open_app", "Open App"),
    WAIT("wait", "Wait"),
    DONE("done", "Task Complete");

    companion object {
        fun fromWire(value: String): ActionType =
            entries.firstOrNull { it.wireValue.equals(value.trim(), ignoreCase = true) } ?: DONE
    }
}

data class AgentAction(
    val type: ActionType,
    val x: Float = 0f,
    val y: Float = 0f,
    val x1: Float = 0f,
    val y1: Float = 0f,
    val x2: Float = 0f,
    val y2: Float = 0f,
    val durationMs: Long = 380L,
    val text: String = "",
    val app: String = "",
    val description: String = ""
) {
    fun formatSignature(): String = when (type) {
        ActionType.TAP -> "tap(${x.toInt()}, ${y.toInt()})"
        ActionType.SWIPE -> "swipe(${x1.toInt()},${y1.toInt()} → ${x2.toInt()},${y2.toInt()})"
        ActionType.SCROLL_DOWN -> "scroll_down()"
        ActionType.SCROLL_UP -> "scroll_up()"
        ActionType.TYPE -> "type(\"${text.take(28)}\")"
        ActionType.BACK -> "back()"
        ActionType.HOME -> "home()"
        ActionType.OPEN_APP -> "open_app(\"$app\")"
        ActionType.WAIT -> "wait(${durationMs}ms)"
        ActionType.DONE -> "done()"
    }
}

data class VisionPlan(
    val thought: String,
    val actions: List<AgentAction>,
    val rawJson: String,
    val modelUsed: String,
    val latencyMs: Long
)

enum class LoopPhase(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    WAITING_PROJECTION("Requesting Screen Access"),
    OBSERVING("Observing Screen"),
    THINKING("Gemini Thinking"),
    ACTING("Executing Action"),
    COMPLETED("Task Complete"),
    STOPPED("Stopped"),
    ERROR("Attention Needed")
}

data class AgentStepLog(
    val stepNumber: Int,
    val thought: String,
    val actions: List<AgentAction>,
    val modelUsed: String,
    val latencyMs: Long,
    val previewBitmap: Bitmap?,
    val screenWidth: Int,
    val screenHeight: Int,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class VoiceLocale(val code: String, val label: String) {
    ENGLISH_IN("en-IN", "English (IN)"),
    HINGLISH_HI("hi-IN", "Hindi / Hinglish"),
    ENGLISH_US("en-US", "English (US)")
}
