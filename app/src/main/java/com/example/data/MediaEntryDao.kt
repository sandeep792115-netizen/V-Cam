package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "media_entries")
data class MediaEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaUri: String,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean = false,
    val isLivePhoto: Boolean = false,
    val motionClipPath: String? = null,
    val motionDurationMs: Long = 0L,
    val isFavorite: Boolean = false,
    val modeName: String = "PHOTO",
    val albumName: String = "V-CAM",
    val width: Int = 0,
    val height: Int = 0,
    val fileSizeBytes: Long = 0L,
    val videoDurationMs: Long = 0L,
    val dateTakenMs: Long = System.currentTimeMillis(),
    val iso: Int = 0,
    val shutterSpeedNs: Long = 0L,
    val exposureEv: Float = 0f,
    val orientationDegrees: Int = 0
)

@Dao
interface MediaEntryDao {
    @Query("SELECT * FROM media_entries ORDER BY dateTakenMs DESC")
    fun observeAll(): Flow<List<MediaEntryEntity>>

    @Query("SELECT * FROM media_entries WHERE isFavorite = 1 ORDER BY dateTakenMs DESC")
    fun observeFavorites(): Flow<List<MediaEntryEntity>>

    @Query("SELECT * FROM media_entries WHERE isLivePhoto = 1 ORDER BY dateTakenMs DESC")
    fun observeLivePhotos(): Flow<List<MediaEntryEntity>>

    @Query("SELECT * FROM media_entries ORDER BY dateTakenMs DESC LIMIT 1")
    fun observeLatest(): Flow<MediaEntryEntity?>

    @Query("SELECT DISTINCT albumName FROM media_entries ORDER BY albumName ASC")
    fun observeAlbums(): Flow<List<String>>

    @Query("SELECT motionClipPath FROM media_entries WHERE motionClipPath IS NOT NULL")
    suspend fun getAllMotionClipPaths(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: MediaEntryEntity): Long

    @Query("UPDATE media_entries SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM media_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM media_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MediaEntryEntity?
}
