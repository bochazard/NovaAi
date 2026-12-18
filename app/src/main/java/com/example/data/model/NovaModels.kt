package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProjectPlatform(val label: String, val badge: String) {
    ROBLOX_STUDIO("Roblox Studio", "Luau / Studio"),
    MCP_ECOSYSTEM("MCP Ecosystem", "Model Context Protocol"),
    FULLSTACK_APP("Full-Stack App", "Multi-Language"),
    SYSTEMS_MATH("Math & Systems", "STEM / Architecture");

    companion object {
        fun safeValueOf(raw: String): ProjectPlatform =
            entries.firstOrNull { it.name == raw } ?: ROBLOX_STUDIO
    }
}

enum class ReasoningMode(
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val modelId: String,
    val modelDisplayName: String,
    val priorityFocus: String,
) {
    ARCHITECT(
        label = "General AI",
        shortLabel = "General",
        subtitle = "Everyday help, coding & design",
        modelId = "gemini-3.5-flash-lite",
        modelDisplayName = "Gemini 3.5 Flash-Lite",
        priorityFocus = "Faster replies",
    ),
    MCP_ORCHESTRATOR(
        label = "MCP Agent",
        shortLabel = "MCP",
        subtitle = "Tool orchestration & external clients",
        modelId = "gemini-3.5-flash-lite",
        modelDisplayName = "Gemini 3.5 Flash-Lite",
        priorityFocus = "Faster responses",
    ),
    STUDIO_BUILDER(
        label = "Roblox Studio",
        shortLabel = "Studio",
        subtitle = "Luau, Workspace, GUI & game systems",
        modelId = "gemini-4-hydrogen",
        modelDisplayName = "Gemini 4 Hydrogen",
        priorityFocus = "Strong coding",
    ),
    DEEP_REASONING(
        label = "Deep Reasoning",
        shortLabel = "Reasoning",
        subtitle = "Math, physics, algorithms & proof",
        modelId = "gemini-4-hydrogen",
        modelDisplayName = "Gemini 4 Hydrogen",
        priorityFocus = "Complex reasoning",
    );

    companion object {
        fun safeValueOf(raw: String): ReasoningMode =
            entries.firstOrNull { it.name == raw } ?: ARCHITECT
    }
}

enum class AuditChannel {
    NOVA_ENGINE,
    NOVA_CONNECT,
    NOVA_MCP,
    SECURITY,
}

enum class AuditStatus {
    PENDING,
    SUCCESS,
    ERROR,
    BLOCKED,
}

@Keep
@IgnoreExtraProperties
data class NovaProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val platform: String = ProjectPlatform.ROBLOX_STUDIO.name,
    val description: String = "",
    val contextSummary: String = "",
    val backendUrl: String = DEFAULT_NOVA_BACKEND_URL,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NovaMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val role: String = "USER",
    val mode: String = ReasoningMode.ARCHITECT.name,
    val content: String = "",
    val planSummary: String = "",
    val codeSnippet: String = "",
    val codeLanguage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NovaAuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val channel: String = AuditChannel.NOVA_ENGINE.name,
    val action: String = "",
    val target: String = "",
    val status: String = AuditStatus.SUCCESS.name,
    val detail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class AutonomousPlanStep(
    val stepNumber: Int,
    val title: String,
    val targetPlatform: String,
    val actionType: String,
    val targetPath: String,
    val payloadPreview: String,
    val verificationCheck: String,
    val requiresConfirmation: Boolean,
)

data class AutonomousPlan(
    val goal: String,
    val reasoningSummary: String,
    val architectureNotes: String,
    val steps: List<AutonomousPlanStep>,
)

data class McpToolSpec(
    val name: String,
    val category: String,
    val description: String,
    val requiredParams: List<String>,
    val samplePayloadJson: String,
    val destructive: Boolean = false,
)

const val DEFAULT_NOVA_BACKEND_URL =
    "https://ais-dev-wanrl4gwqmootdklp3lsgw-946114284863.asia-east1.run.app"
