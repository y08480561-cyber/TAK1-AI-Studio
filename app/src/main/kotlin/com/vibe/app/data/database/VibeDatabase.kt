package com.vibe.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.vibe.app.data.database.dao.BuildReportDao
import com.vibe.app.data.database.dao.ChatRoomDao
import com.vibe.app.data.database.dao.MessageDao
import com.vibe.app.data.database.dao.PlatformDao
import com.vibe.app.data.database.dao.PlatformModelDao
import com.vibe.app.data.database.dao.ProjectDao
import com.vibe.app.data.database.dao.SnapshotDao
import com.vibe.app.data.database.entity.BuildReportEntity
import com.vibe.app.data.database.entity.ChatRoomEntity
import com.vibe.app.data.database.entity.MessageEntity
import com.vibe.app.data.database.entity.PlatformEntity
import com.vibe.app.data.database.entity.PlatformModelEntity
import com.vibe.app.data.database.entity.ProjectEntity
import com.vibe.app.data.database.entity.SnapshotEntity
import com.vibe.app.data.model.ClientType
import com.vibe.app.data.model.MessageRole

class VibeTypeConverters {
    @TypeConverter
    fun fromClientType(value: ClientType): String = value.name

    @TypeConverter
    fun toClientType(value: String): ClientType = runCatching { ClientType.valueOf(value) }.getOrDefault(ClientType.OPENAI)

    @TypeConverter
    fun fromMessageRole(value: MessageRole): String = value.name

    @TypeConverter
    fun toMessageRole(value: String): MessageRole = runCatching { MessageRole.valueOf(value) }.getOrDefault(MessageRole.USER)
}

@Database(
    entities = [
        PlatformEntity::class,
        PlatformModelEntity::class,
        ProjectEntity::class,
        ChatRoomEntity::class,
        MessageEntity::class,
        SnapshotEntity::class,
        BuildReportEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(VibeTypeConverters::class)
abstract class VibeDatabase : RoomDatabase() {
    abstract fun platformDao(): PlatformDao
    abstract fun platformModelDao(): PlatformModelDao
    abstract fun projectDao(): ProjectDao
    abstract fun chatRoomDao(): ChatRoomDao
    abstract fun messageDao(): MessageDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun buildReportDao(): BuildReportDao

    companion object {
        @Volatile
        private var instance: VibeDatabase? = null

        fun getInstance(context: Context): VibeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VibeDatabase::class.java,
                    "vibeapp_studio.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
