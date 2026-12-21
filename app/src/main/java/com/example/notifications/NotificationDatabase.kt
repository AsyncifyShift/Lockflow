package com.example.notifications

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "notification_history")
data class NotificationHistoryEntity(
    @PrimaryKey val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTimeMillis: Long,
    val isPrivate: Boolean,
    val dismissed: Boolean = false
)

@Dao
interface NotificationHistoryDao {
    @Query("SELECT * FROM notification_history WHERE dismissed = 0 ORDER BY postTimeMillis DESC LIMIT 60")
    fun observeActive(): Flow<List<NotificationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: NotificationHistoryEntity)

    @Query("UPDATE notification_history SET dismissed = 1 WHERE `key` = :key")
    suspend fun markDismissed(key: String)

    @Query("UPDATE notification_history SET dismissed = 1")
    suspend fun markAllDismissed()

    @Query("DELETE FROM notification_history WHERE postTimeMillis < :olderThanMillis")
    suspend fun pruneOlderThan(olderThanMillis: Long)
}

@Database(
    entities = [NotificationHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class NotificationDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationHistoryDao

    companion object {
        fun build(context: Context): NotificationDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                NotificationDatabase::class.java,
                "lockflow_notifications.db"
            ).fallbackToDestructiveMigration().build()
        }
    }
}

class NotificationRepository(private val dao: NotificationHistoryDao) {
    val activeHistory: Flow<List<NotificationHistoryEntity>> = dao.observeActive()

    suspend fun recordNotification(item: NotificationHistoryEntity) {
        dao.upsert(item)
        val threeDaysAgo = System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000L
        dao.pruneOlderThan(threeDaysAgo)
    }

    suspend fun dismiss(key: String) = dao.markDismissed(key)

    suspend fun clearAll() = dao.markAllDismissed()
}
