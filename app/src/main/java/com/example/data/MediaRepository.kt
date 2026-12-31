package com.example.data

import kotlinx.coroutines.flow.Flow

class MediaRepository(private val dao: MediaEntryDao) {
    val allMedia: Flow<List<MediaEntryEntity>> = dao.observeAll()
    val favorites: Flow<List<MediaEntryEntity>> = dao.observeFavorites()
    val livePhotos: Flow<List<MediaEntryEntity>> = dao.observeLivePhotos()
    val latestMedia: Flow<MediaEntryEntity?> = dao.observeLatest()
    val albums: Flow<List<String>> = dao.observeAlbums()

    suspend fun insert(entry: MediaEntryEntity): Long = dao.insert(entry)
    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)
    suspend fun deleteById(id: Long) = dao.deleteById(id)
    suspend fun getById(id: Long): MediaEntryEntity? = dao.getById(id)
    suspend fun getAllMotionClipPaths(): Set<String> = dao.getAllMotionClipPaths().toSet()
}
