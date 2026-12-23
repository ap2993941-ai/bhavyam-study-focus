package com.bhavyam.assistant.memory

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class TaskState {
    QUEUED,
    PLANNED,
    WAITING_FOR_APPROVAL,
    RUNNING,
    VERIFYING,
    SUCCEEDED,
    BLOCKED,
    FAILED,
    CANCELLED
}

enum class ConfirmationStatus {
    CONFIRMED,
    ESTIMATE,
    SUGGESTED,
    HYPOTHESIS
}

enum class VideoStage(val label: String) {
    IDEA("Idea"),
    RESEARCH("Research"),
    SCRIPT("Script"),
    RECORDING("Recording"),
    EDITING("Editing"),
    THUMBNAIL("Thumbnail"),
    SEO("SEO"),
    APPROVAL("Approval"),
    SCHEDULED("Scheduled"),
    PUBLISHED("Published"),
    ANALYSIS("Analysis")
}

enum class InvoiceStatus {
    NONE, DRAFT, SENT, OVERDUE
}

enum class PaymentStatus {
    UNPAID, PROMISED, PARTIAL, CONFIRMED_PAID
}

@Serializable
@Entity(tableName = "tasks")
data class TaskRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val correlationId: String,
    val objective: String,
    val triggerSource: String,
    val priority: Int = 2, // 1=High, 2=Normal, 3=Low
    val state: String = TaskState.QUEUED.name,
    val routePath: String = "FAST", // FAST or DEEP
    val approvalRequired: Boolean = false,
    val verificationMethod: String = "manual",
    val resultEvidence: String = "",
    val errorDetail: String = "",
    val dueAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "memories")
data class MemoryRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String, // project, video, sponsor, person, decision, preference, conversation, file
    val title: String,
    val content: String,
    val source: String, // owner, import:chatgpt, import:claude, screen, connector
    val timezone: String = "Asia/Kolkata",
    val confidence: Float = 1.0f,
    val confirmationStatus: String = ConfirmationStatus.CONFIRMED.name,
    val relatedEntity: String = "",
    val supersededById: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "audit_logs")
data class AuditRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val correlationId: String,
    val module: String, // GUARDIAN, VOICE, CONTROL, NEXUS, DISCIPLINE, CORTEX
    val action: String,
    val target: String,
    val decision: String, // ALLOW, REQUIRE_CONFIRMATION, BLOCK
    val ruleId: String,
    val result: String,
    val evidence: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "creator_videos")
data class CreatorVideoRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val stage: String = VideoStage.IDEA.name,
    val sponsorId: Long? = null,
    val publishTargetMillis: Long? = null,
    val estimatedHours: Float = 6f,
    val actualHours: Float = 0f,
    val thumbnailReady: Boolean = false,
    val seoReady: Boolean = false,
    val approvalStatus: String = "PENDING",
    val scriptNotes: String = "",
    val isBlocked: Boolean = false,
    val blockerReason: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "sponsors")
data class SponsorRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val brandName: String,
    val contactEmail: String = "",
    val collaborationTitle: String,
    val deliverables: String,
    val deadlineMillis: Long? = null,
    val invoiceAmountInr: Int = 0,
    val invoiceStatus: String = InvoiceStatus.NONE.name,
    val paymentStatus: String = PaymentStatus.UNPAID.name,
    val expectedPaymentNote: String = "",
    val pendingReply: Boolean = false,
    val confirmationStatus: String = ConfirmationStatus.SUGGESTED.name,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "research_ideas")
data class ResearchIdeaRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val angle: String,
    val viewerPayoff: String,
    val evidence: String,
    val productionEffort: String, // Low, Medium, High
    val sponsorFit: String,
    val risks: String,
    val nextAction: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "workflows")
data class WorkflowRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val objective: String,
    val preconditions: String,
    val stepsJson: String,
    val version: Int = 1,
    val approvedForReuse: Boolean = false,
    val lastRunResult: String = "Never run",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "pronunciations")
data class PronunciationEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    val spokenForm: String,
    val language: String = "en-IN"
)

@Serializable
@Entity(tableName = "sync_outbox")
data class SyncOutboxRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val idempotencyKey: String,
    val payloadType: String,
    val payloadJson: String,
    val status: String = "PENDING", // PENDING, SYNCED, FAILED
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "latency_samples")
data class LatencySampleRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val commandLabel: String,
    val routePath: String,
    val detectionMs: Long,
    val routingMs: Long,
    val firstAudioMs: Long,
    val actionStartMs: Long,
    val totalMs: Long,
    val testCondition: String = "local-device",
    val timestampMillis: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "focus_usage_events")
data class FocusUsageEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateIso: String,
    val eventType: String, // APP_LAUNCH, SCREEN_UNLOCK, BROWSING_HIT, BLOCK_HIT
    val packageName: String,
    val label: String,
    val durationSeconds: Int = 0,
    val timestampMillis: Long = System.currentTimeMillis()
)

