package com.kimo.ai.tools

import com.kimo.core.model.EditorProject
import java.util.UUID

data class TimelineSnapshotRecord(
    val id: String,
    val label: String,
    val createdAtMs: Long,
    val project: EditorProject
)

/**
 * In-memory snapshot & rollback stack guaranteeing non-destructive AI edits
 * and regression rollback during iterative self-grading passes.
 */
class TimelineSnapshotManager(
    private val maxSnapshots: Int = 20
) {
    private val stack = ArrayList<TimelineSnapshotRecord>()

    @Synchronized
    fun createSnapshot(project: EditorProject, label: String = "AI Checkpoint"): TimelineSnapshotRecord {
        val record = TimelineSnapshotRecord(
            id = "snap_${UUID.randomUUID().toString().take(8)}",
            label = label.ifBlank { "AI Checkpoint" },
            createdAtMs = System.currentTimeMillis(),
            project = project
        )
        stack.add(record)
        while (stack.size > maxSnapshots) {
            stack.removeAt(0)
        }
        return record
    }

    @Synchronized
    fun restoreSnapshot(snapshotId: String?): TimelineSnapshotRecord? {
        if (stack.isEmpty()) return null
        if (snapshotId.isNullOrBlank()) {
            return stack.removeAt(stack.lastIndex)
        }
        val idx = stack.indexOfLast { it.id == snapshotId }
        if (idx < 0) return null
        val target = stack[idx]
        while (stack.size > idx) {
            stack.removeAt(stack.lastIndex)
        }
        return target
    }

    @Synchronized
    fun rollbackLatest(): TimelineSnapshotRecord? = restoreSnapshot(null)

    @Synchronized
    fun peekLatest(): TimelineSnapshotRecord? = stack.lastOrNull()

    @Synchronized
    fun canRollback(): Boolean = stack.isNotEmpty()

    @Synchronized
    fun snapshotCount(): Int = stack.size

    @Synchronized
    fun clear() {
        stack.clear()
    }
}
