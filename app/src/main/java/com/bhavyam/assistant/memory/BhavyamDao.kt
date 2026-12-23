package com.bhavyam.assistant.memory

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BhavyamDao {

    // Tasks
    @Query("SELECT * FROM tasks ORDER BY priority ASC, createdAtMillis DESC")
    fun observeTasks(): Flow<List<TaskRecord>>

    @Query("SELECT * FROM tasks ORDER BY createdAtMillis DESC")
    suspend fun getAllTasks(): List<TaskRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskRecord): Long

    @Update
    suspend fun updateTask(task: TaskRecord)

    @Delete
    suspend fun deleteTask(task: TaskRecord)

    // Memory
    @Query("SELECT * FROM memories ORDER BY updatedAtMillis DESC")
    fun observeMemories(): Flow<List<MemoryRecord>>

    @Query("SELECT * FROM memories ORDER BY updatedAtMillis DESC")
    suspend fun getAllMemories(): List<MemoryRecord>

    @Query("SELECT * FROM memories WHERE supersededById IS NULL AND (title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR relatedEntity LIKE '%' || :query || '%') ORDER BY updatedAtMillis DESC")
    suspend fun searchActiveMemories(query: String): List<MemoryRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(memory: MemoryRecord): Long

    @Update
    suspend fun updateMemory(memory: MemoryRecord)

    @Delete
    suspend fun deleteMemory(memory: MemoryRecord)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY timestampMillis DESC LIMIT 200")
    fun observeAuditLogs(): Flow<List<AuditRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAudit(audit: AuditRecord): Long

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()

    // Creator Videos
    @Query("SELECT * FROM creator_videos ORDER BY updatedAtMillis DESC")
    fun observeVideos(): Flow<List<CreatorVideoRecord>>

    @Query("SELECT * FROM creator_videos")
    suspend fun getAllVideos(): List<CreatorVideoRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: CreatorVideoRecord): Long

    @Update
    suspend fun updateVideo(video: CreatorVideoRecord)

    @Delete
    suspend fun deleteVideo(video: CreatorVideoRecord)

    // Sponsors
    @Query("SELECT * FROM sponsors ORDER BY updatedAtMillis DESC")
    fun observeSponsors(): Flow<List<SponsorRecord>>

    @Query("SELECT * FROM sponsors")
    suspend fun getAllSponsors(): List<SponsorRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSponsor(sponsor: SponsorRecord): Long

    @Update
    suspend fun updateSponsor(sponsor: SponsorRecord)

    @Delete
    suspend fun deleteSponsor(sponsor: SponsorRecord)

    // Research Ideas
    @Query("SELECT * FROM research_ideas ORDER BY createdAtMillis DESC")
    fun observeResearchIdeas(): Flow<List<ResearchIdeaRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResearchIdea(idea: ResearchIdeaRecord): Long

    @Delete
    suspend fun deleteResearchIdea(idea: ResearchIdeaRecord)

    // Workflows
    @Query("SELECT * FROM workflows ORDER BY updatedAtMillis DESC")
    fun observeWorkflows(): Flow<List<WorkflowRecord>>

    @Query("SELECT * FROM workflows")
    suspend fun getAllWorkflows(): List<WorkflowRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkflow(workflow: WorkflowRecord): Long

    @Update
    suspend fun updateWorkflow(workflow: WorkflowRecord)

    @Delete
    suspend fun deleteWorkflow(workflow: WorkflowRecord)

    // Pronunciations
    @Query("SELECT * FROM pronunciations ORDER BY term ASC")
    fun observePronunciations(): Flow<List<PronunciationEntry>>

    @Query("SELECT * FROM pronunciations")
    suspend fun getAllPronunciations(): List<PronunciationEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPronunciation(entry: PronunciationEntry): Long

    @Delete
    suspend fun deletePronunciation(entry: PronunciationEntry)

    // Cloud Sync Outbox
    @Query("SELECT * FROM sync_outbox ORDER BY createdAtMillis DESC")
    fun observeSyncOutbox(): Flow<List<SyncOutboxRecord>>

    @Query("SELECT * FROM sync_outbox WHERE status = 'PENDING' ORDER BY createdAtMillis ASC")
    suspend fun getPendingOutbox(): List<SyncOutboxRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOutbox(record: SyncOutboxRecord): Long

    @Update
    suspend fun updateOutbox(record: SyncOutboxRecord)

    @Query("DELETE FROM sync_outbox WHERE status = 'SYNCED'")
    suspend fun clearSyncedOutbox()

    // Latency Samples
    @Query("SELECT * FROM latency_samples ORDER BY timestampMillis DESC LIMIT 100")
    fun observeLatencySamples(): Flow<List<LatencySampleRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLatencySample(sample: LatencySampleRecord): Long

    @Query("DELETE FROM latency_samples")
    suspend fun clearLatencySamples()

    // Focus Analytics Events (Local Room storage only)
    @Query("SELECT * FROM focus_usage_events WHERE dateIso = :dateIso ORDER BY timestampMillis DESC LIMIT 500")
    fun observeUsageEventsForDate(dateIso: String): Flow<List<FocusUsageEventEntity>>

    @Query("SELECT * FROM focus_usage_events ORDER BY timestampMillis DESC LIMIT 300")
    fun observeRecentUsageEvents(): Flow<List<FocusUsageEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsageEvent(event: FocusUsageEventEntity): Long
}

