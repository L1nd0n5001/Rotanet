package com.example.data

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

@Entity(tableName = "trace_history")
data class TraceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetInput: String,
    val normalizedHost: String,
    val resolvedIp: String,
    val hopCount: Int,
    val avgLatencyMs: Double,
    val gatewayLatencyMs: Double?,
    val gatewayIp: String,
    val dnsServerIp: String,
    val httpStatusCode: Int?,
    val riskScore: Int,
    val wifiSsid: String,
    val asnPathSummary: String,
    val hopIpsCsv: String,
    val isPinnedBaseline: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Dao
interface TraceHistoryDao {
    @Query("SELECT * FROM trace_history ORDER BY timestampMs DESC LIMIT 60")
    fun observeAllHistory(): Flow<List<TraceHistoryEntity>>

    @Query("SELECT * FROM trace_history WHERE normalizedHost = :host AND isPinnedBaseline = 1 ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getPinnedBaselineForHost(host: String): TraceHistoryEntity?

    @Query("SELECT * FROM trace_history WHERE normalizedHost = :host ORDER BY timestampMs DESC LIMIT 2")
    suspend fun getRecentForHost(host: String): List<TraceHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(entity: TraceHistoryEntity): Long

    @Query("UPDATE trace_history SET isPinnedBaseline = 0 WHERE normalizedHost = :host")
    suspend fun clearBaselineForHost(host: String)

    @Query("UPDATE trace_history SET isPinnedBaseline = 1 WHERE id = :id")
    suspend fun markAsBaseline(id: Long)

    @Query("DELETE FROM trace_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM trace_history")
    suspend fun clearAll()
}

@Database(entities = [TraceHistoryEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun traceHistoryDao(): TraceHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "rotanet_diagnostics.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class TraceHistoryRepository(private val dao: TraceHistoryDao) {
    val allHistory: Flow<List<TraceHistoryEntity>> = dao.observeAllHistory()

    suspend fun saveSnapshot(entity: TraceHistoryEntity): Long = dao.insertSnapshot(entity)

    suspend fun pinBaseline(id: Long, normalizedHost: String) {
        dao.clearBaselineForHost(normalizedHost)
        dao.markAsBaseline(id)
    }

    suspend fun findBaselineForHost(normalizedHost: String): TraceHistoryEntity? {
        return dao.getPinnedBaselineForHost(normalizedHost)
            ?: dao.getRecentForHost(normalizedHost).getOrNull(1)
    }

    suspend fun deleteSnapshot(id: Long) = dao.deleteById(id)

    suspend fun clearHistory() = dao.clearAll()
}
