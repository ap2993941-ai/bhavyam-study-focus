package com.bhavyam.assistant.extra

import com.bhavyam.assistant.memory.BhavyamDao
import com.bhavyam.assistant.memory.CreatorVideoRecord
import com.bhavyam.assistant.memory.MemoryRecord
import com.bhavyam.assistant.memory.PronunciationEntry
import com.bhavyam.assistant.memory.SponsorRecord
import com.bhavyam.assistant.memory.TaskRecord
import com.bhavyam.assistant.memory.WorkflowRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BhavyamBackupBundle(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val note: String = "Secrets & API keys are strictly excluded from backups.",
    val tasks: List<TaskRecord> = emptyList(),
    val memories: List<MemoryRecord> = emptyList(),
    val videos: List<CreatorVideoRecord> = emptyList(),
    val sponsors: List<SponsorRecord> = emptyList(),
    val workflows: List<WorkflowRecord> = emptyList(),
    val pronunciations: List<PronunciationEntry> = emptyList()
)

/**
 * Extra Feature: Full JSON Backup & Restore (explicitly excludes EncryptedSharedPreferences secrets).
 */
object BackupManager {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    suspend fun exportJson(dao: BhavyamDao): String {
        val bundle = BhavyamBackupBundle(
            tasks = dao.getAllTasks(),
            memories = dao.getAllMemories(),
            videos = dao.getAllVideos(),
            sponsors = dao.getAllSponsors(),
            workflows = dao.getAllWorkflows(),
            pronunciations = dao.getAllPronunciations()
        )
        return json.encodeToString(bundle)
    }

    suspend fun importJson(raw: String, dao: BhavyamDao): Result<Int> = runCatching {
        val bundle = json.decodeFromString<BhavyamBackupBundle>(raw)
        var count = 0
        bundle.tasks.forEach { dao.insertTask(it.copy(id = 0)); count++ }
        bundle.memories.forEach { dao.insertMemory(it.copy(id = 0)); count++ }
        bundle.videos.forEach { dao.insertVideo(it.copy(id = 0)); count++ }
        bundle.sponsors.forEach { dao.insertSponsor(it.copy(id = 0)); count++ }
        bundle.workflows.forEach { dao.insertWorkflow(it.copy(id = 0)); count++ }
        bundle.pronunciations.forEach { dao.insertPronunciation(it.copy(id = 0)); count++ }
        count
    }
}
