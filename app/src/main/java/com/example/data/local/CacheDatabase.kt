package com.example.data.local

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
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "api_cache")
data class ApiCacheEntity(
    @PrimaryKey val cacheKey: String,
    val json: String,
    val savedAt: Long,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val episodeId: Int,
    val animeId: Int,
    val animeTitle: String,
    val animePosterLocal: String,
    val thumbLocal: String,
    val posterUrl: String = "",
    val thumbUrl: String = "",
    val seasonLabel: String,
    val number: Int,
    val title: String,
    val durationSec: Int,
    val filePath: String,
    val sourceUrl: String,
    val sizeBytes: Long,
    val totalBytes: Long = 0L,
    val status: String,
    val progress: Int,
    val errorMessage: String,
    val createdAt: Long,
) {
  fun toModel(): DownloadRecord =
      DownloadRecord(
          episodeId = episodeId,
          animeId = animeId,
          animeTitle = animeTitle,
          animePosterLocal = animePosterLocal,
          thumbLocal = thumbLocal,
          seasonLabel = seasonLabel,
          number = number,
          title = title,
          durationSec = durationSec,
          filePath = filePath,
          sourceUrl = sourceUrl,
          sizeBytes = sizeBytes,
          totalBytes = totalBytes,
          status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.ERROR),
          progress = progress,
          errorMessage = errorMessage,
          createdAt = createdAt,
      )
}

fun DownloadRecord.toEntity(): DownloadEntity =
    DownloadEntity(
        episodeId = episodeId,
        animeId = animeId,
        animeTitle = animeTitle,
        animePosterLocal = animePosterLocal,
        thumbLocal = thumbLocal,
        seasonLabel = seasonLabel,
        number = number,
        title = title,
        durationSec = durationSec,
        filePath = filePath,
        sourceUrl = sourceUrl,
        sizeBytes = sizeBytes,
        totalBytes = totalBytes,
        status = status.name,
        progress = progress,
        errorMessage = errorMessage,
        createdAt = createdAt,
    )

@Dao
interface ApiCacheDao {
  @Query("SELECT * FROM api_cache WHERE cacheKey = :key LIMIT 1")
  suspend fun get(key: String): ApiCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun put(entity: ApiCacheEntity)

  @Query("DELETE FROM api_cache WHERE cacheKey = :key")
  suspend fun delete(key: String)

  @Query("DELETE FROM api_cache")
  suspend fun clearAll()
}

@Dao
interface DownloadDao {
  @Query("SELECT * FROM downloads ORDER BY createdAt ASC")
  fun observeAll(): Flow<List<DownloadEntity>>

  @Query("SELECT * FROM downloads ORDER BY createdAt ASC")
  suspend fun getAll(): List<DownloadEntity>

  @Query("SELECT * FROM downloads WHERE episodeId = :episodeId LIMIT 1")
  suspend fun getByEpisode(episodeId: Int): DownloadEntity?

  @Query("SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY createdAt ASC LIMIT 1")
  suspend fun getNextQueued(): DownloadEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: DownloadEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<DownloadEntity>)

  @Query("UPDATE downloads SET status = :status, progress = :progress, errorMessage = :error WHERE episodeId = :episodeId")
  suspend fun updateState(episodeId: Int, status: String, progress: Int, error: String)

  @Query("UPDATE downloads SET progress = :progress, sizeBytes = :downloadedBytes, totalBytes = :totalBytes WHERE episodeId = :episodeId")
  suspend fun updateProgress(episodeId: Int, progress: Int, downloadedBytes: Long, totalBytes: Long)

  @Query("UPDATE downloads SET status = 'PAUSED', progress = :progress, sizeBytes = :downloadedBytes, totalBytes = :totalBytes, errorMessage = '' WHERE episodeId = :episodeId")
  suspend fun markPaused(episodeId: Int, progress: Int, downloadedBytes: Long, totalBytes: Long)

  @Query("UPDATE downloads SET status = 'PAUSED', errorMessage = '' WHERE episodeId = :episodeId AND status IN ('QUEUED', 'DOWNLOADING')")
  suspend fun pauseIfActive(episodeId: Int)

  @Query("UPDATE downloads SET status = 'QUEUED', errorMessage = '' WHERE episodeId = :episodeId AND status = 'PAUSED'")
  suspend fun resumePaused(episodeId: Int)

  @Query("UPDATE downloads SET status = 'QUEUED', errorMessage = '' WHERE episodeId = :episodeId")
  suspend fun requeueKeepingProgress(episodeId: Int)

  @Query("UPDATE downloads SET status = 'DONE', progress = 100, sizeBytes = :sizeBytes, totalBytes = :sizeBytes, errorMessage = '' WHERE episodeId = :episodeId")
  suspend fun markDone(episodeId: Int, sizeBytes: Long)

  @Query("UPDATE downloads SET animePosterLocal = :posterPath, thumbLocal = :thumbPath WHERE episodeId = :episodeId")
  suspend fun updateImages(episodeId: Int, posterPath: String, thumbPath: String)

  @Query("UPDATE downloads SET animePosterLocal = :posterPath WHERE animeId = :animeId AND (animePosterLocal = '' OR animePosterLocal != :posterPath)")
  suspend fun backfillAnimePoster(animeId: Int, posterPath: String)

  @Query("UPDATE downloads SET status = 'QUEUED', errorMessage = '' WHERE status = 'DOWNLOADING'")
  suspend fun resetDownloadingToQueued()

  @Query("DELETE FROM downloads WHERE episodeId = :episodeId")
  suspend fun deleteByEpisode(episodeId: Int)

  @Query("DELETE FROM downloads")
  suspend fun deleteAll()
}

@Database(entities = [ApiCacheEntity::class, DownloadEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
  abstract fun apiCacheDao(): ApiCacheDao
  abstract fun downloadDao(): DownloadDao

  companion object {
    private val MIGRATION_1_2 =
        object : Migration(1, 2) {
          override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE downloads ADD COLUMN totalBytes INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE downloads SET totalBytes = sizeBytes WHERE status = 'DONE'")
          }
        }

    private val MIGRATION_2_3 =
        object : Migration(2, 3) {
          override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE downloads ADD COLUMN posterUrl TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE downloads ADD COLUMN thumbUrl TEXT NOT NULL DEFAULT ''")
          }
        }

    fun build(context: Context): AppDatabase =
        Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "sharafat_anime_local.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
  }
}
