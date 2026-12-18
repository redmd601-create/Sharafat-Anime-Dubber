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
    val seasonLabel: String,
    val number: Int,
    val title: String,
    val durationSec: Int,
    val filePath: String,
    val sourceUrl: String,
    val sizeBytes: Long,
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

  @Query("UPDATE downloads SET progress = :progress, sizeBytes = :downloadedBytes WHERE episodeId = :episodeId")
  suspend fun updateProgress(episodeId: Int, progress: Int, downloadedBytes: Long)

  @Query("UPDATE downloads SET status = 'DONE', progress = 100, sizeBytes = :sizeBytes, errorMessage = '' WHERE episodeId = :episodeId")
  suspend fun markDone(episodeId: Int, sizeBytes: Long)

  @Query("UPDATE downloads SET animePosterLocal = :posterPath, thumbLocal = :thumbPath WHERE episodeId = :episodeId")
  suspend fun updateImages(episodeId: Int, posterPath: String, thumbPath: String)

  @Query("UPDATE downloads SET status = 'QUEUED', progress = 0, errorMessage = '' WHERE status = 'DOWNLOADING'")
  suspend fun resetDownloadingToQueued()

  @Query("DELETE FROM downloads WHERE episodeId = :episodeId")
  suspend fun deleteByEpisode(episodeId: Int)

  @Query("DELETE FROM downloads")
  suspend fun deleteAll()
}

@Database(entities = [ApiCacheEntity::class, DownloadEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
  abstract fun apiCacheDao(): ApiCacheDao
  abstract fun downloadDao(): DownloadDao

  companion object {
    fun build(context: Context): AppDatabase =
        Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "sharafat_anime_local.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
  }
}
