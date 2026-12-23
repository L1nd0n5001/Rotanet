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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

@Entity(tableName = "security_occurrences")
data class SecurityOccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetHost: String,
    val title: String,
    val severityLabel: String,
    val directionLabel: String,
    val layerLabel: String,
    val evidence: String,
    val mitigation: String,
    val riskScore: Int,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_reports")
data class SavedReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val absolutePath: String,
    val formatLabel: String,
    val targetHost: String,
    val sizeBytes: Long,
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

@Dao
interface SecurityOccurrenceDao {
    @Query("SELECT * FROM security_occurrences ORDER BY timestampMs DESC LIMIT 80")
    fun observeAll(): Flow<List<SecurityOccurrenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SecurityOccurrenceEntity>)

    @Query("DELETE FROM security_occurrences")
    suspend fun clearAll()
}

@Dao
interface SavedReportDao {
    @Query("SELECT * FROM saved_reports ORDER BY timestampMs DESC LIMIT 40")
    fun observeAll(): Flow<List<SavedReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: SavedReportEntity): Long

    @Query("DELETE FROM saved_reports WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [
        TraceHistoryEntity::class,
        SecurityOccurrenceEntity::class,
        SavedReportEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun traceHistoryDao(): TraceHistoryDao
    abstract fun securityOccurrenceDao(): SecurityOccurrenceDao
    abstract fun savedReportDao(): SavedReportDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS security_occurrences (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        targetHost TEXT NOT NULL,
                        title TEXT NOT NULL,
                        severityLabel TEXT NOT NULL,
                        directionLabel TEXT NOT NULL,
                        layerLabel TEXT NOT NULL,
                        evidence TEXT NOT NULL,
                        mitigation TEXT NOT NULL,
                        riskScore INTEGER NOT NULL,
                        timestampMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_reports (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        fileName TEXT NOT NULL,
                        absolutePath TEXT NOT NULL,
                        formatLabel TEXT NOT NULL,
                        targetHost TEXT NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        timestampMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "rotanet_diagnostics.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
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

class SecurityOccurrenceRepository(private val dao: SecurityOccurrenceDao) {
    val allOccurrences: Flow<List<SecurityOccurrenceEntity>> = dao.observeAll()
    suspend fun record(items: List<SecurityOccurrenceEntity>) {
        if (items.isNotEmpty()) dao.insertAll(items)
    }
    suspend fun clearAll() = dao.clearAll()
}

class SavedReportRepository(private val dao: SavedReportDao) {
    val allReports: Flow<List<SavedReportEntity>> = dao.observeAll()
    suspend fun record(entity: SavedReportEntity): Long = dao.insert(entity)
    suspend fun delete(id: Long) = dao.deleteById(id)
}
