package com.vibe.app.data.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vibe.app.data.model.ClientType
import com.vibe.app.data.model.MessageRole

@Entity(tableName = "platforms")
data class PlatformEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val clientType: ClientType,
    val apiUrl: String,
    val apiKey: String = "",
    val enabled: Boolean = true,
    val isDefault: Boolean = false,
    val timeoutSeconds: Int = 90,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "platform_models",
    foreignKeys = [
        ForeignKey(
            entity = PlatformEntity::class,
            parentColumns = ["id"],
            childColumns = ["platformId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("platformId")]
)
data class PlatformModelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val platformId: Long,
    val modelId: String,
    val displayName: String,
    val supportsTools: Boolean = true
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val packageName: String,
    val description: String = "",
    val appIntent: String = "",
    val templateId: String = "empty_activity",
    val minSdk: Int = 29,
    val targetSdk: Int = 36,
    val iconColorHex: String = "#4F46E5",
    val iconLabel: String = "V",
    val lastBuildSuccess: Boolean? = null,
    val lastBuildDurationMs: Long = 0L,
    val lastBuildTimeMs: Long? = null,
    val lastBuildErrorCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_rooms",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class ChatRoomEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["chatRoomId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("chatRoomId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val chatRoomId: Long,
    val role: MessageRole,
    val content: String,
    val thinking: String? = null,
    val toolName: String? = null,
    val toolArgsJson: String? = null,
    val toolResultJson: String? = null,
    val isError: Boolean = false,
    val snapshotId: Long? = null,
    val filesChangedCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "snapshots",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class SnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val label: String,
    val summary: String,
    val storageKey: String,
    val fileCount: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "build_reports",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class BuildReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val success: Boolean,
    val durationMs: Long,
    val errorCount: Int,
    val warningCount: Int,
    val outcomeJson: String,
    val createdAt: Long = System.currentTimeMillis()
)
