package com.example.spott.car

import com.example.spott.map.GeoPoint
import kotlinx.coroutines.flow.Flow

/** Private installation-local position, independent of unpublished drafts. */
data class SavedCarLocation(val point: GeoPoint, val confirmedAt: Long, val updatedAt: Long)

interface SavedCarRepository {
    fun observe(): Flow<SavedCarLocation?>
    suspend fun save(point: GeoPoint)
    suspend fun update(point: GeoPoint): Boolean
    suspend fun clear()
}
