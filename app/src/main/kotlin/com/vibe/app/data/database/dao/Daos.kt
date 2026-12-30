package com.vibe.app.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.vibe.app.data.database.entity.BuildReportEntity
import com.vibe.app.data.database.entity.ChatRoomEntity
import com.vibe.app.data.database.entity.MessageEntity
import com.vibe.app.data.database.entity.PlatformEntity
import com.vibe.app.data.database.entity.PlatformModelEntity
import com.vibe.app.data.database.entity.ProjectEntity
import com.vibe.app.data.database.entity.SnapshotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlatformDao {
    @Query("SELECT * FROM platforms ORDER BY isDefault DESC, id ASC")
    fun observeAll(): Flow<List<PlatformEntity>>

    @Query("SELECT * FROM platforms ORDER BY isDefault DESC, id ASC")
    suspend fun getAll(): List<PlatformEntity>

    @Query("SELECT * FROM platforms WHERE id = :id")
    suspend fun getById(id: Long): PlatformEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PlatformEntity): Long

    @Update
    suspend fun update(entity: PlatformEntity)

    @Query("DELETE FROM platforms WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE platforms SET isDefault = 0")
    suspend fun clearDefaults()

    @Query("UPDATE platforms SET isDefault = 1 WHERE id = :id")
    suspend fun setDefault(id: Long)
}

@Dao
interface PlatformModelDao {
    @Query("SELECT * FROM platform_models ORDER BY id ASC")
    fun observeAll(): Flow<List<PlatformModelEntity>>

    @Query("SELECT * FROM platform_models WHERE platformId = :platformId ORDER BY id ASC")
    suspend fun getByPlatform(platformId: Long): List<PlatformModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PlatformModelEntity): Long

    @Query("DELETE FROM platform_models WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM platform_models WHERE platformId = :platformId")
    suspend fun deleteByPlatform(platformId: Long)
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    fun observeById(id: Long): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getById(id: Long): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ProjectEntity): Long

    @Update
    suspend fun update(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChatRoomDao {
    @Query("SELECT * FROM chat_rooms WHERE projectId = :projectId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestForProject(projectId: Long): ChatRoomEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChatRoomEntity): Long

    @Query("UPDATE chat_rooms SET updatedAt = :timestamp WHERE id = :id")
    suspend fun touch(id: Long, timestamp: Long)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatRoomId = :chatRoomId ORDER BY id ASC")
    fun observeByRoom(chatRoomId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE chatRoomId = :chatRoomId ORDER BY id ASC")
    suspend fun getByRoom(chatRoomId: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MessageEntity): Long

    @Update
    suspend fun update(entity: MessageEntity)

    @Query("DELETE FROM messages WHERE chatRoomId = :chatRoomId")
    suspend fun clearRoom(chatRoomId: Long)
}

@Dao
interface SnapshotDao {
    @Query("SELECT * FROM snapshots WHERE projectId = :projectId ORDER BY id DESC")
    fun observeByProject(projectId: Long): Flow<List<SnapshotEntity>>

    @Query("SELECT * FROM snapshots WHERE id = :id")
    suspend fun getById(id: Long): SnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SnapshotEntity): Long

    @Query("DELETE FROM snapshots WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BuildReportDao {
    @Query("SELECT * FROM build_reports WHERE projectId = :projectId ORDER BY id DESC LIMIT 1")
    fun observeLatest(projectId: Long): Flow<BuildReportEntity?>

    @Query("SELECT * FROM build_reports WHERE projectId = :projectId ORDER BY id DESC LIMIT 20")
    fun observeHistory(projectId: Long): Flow<List<BuildReportEntity>>

    @Query("SELECT * FROM build_reports WHERE projectId = :projectId ORDER BY id DESC LIMIT 1")
    suspend fun getLatest(projectId: Long): BuildReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BuildReportEntity): Long
}
