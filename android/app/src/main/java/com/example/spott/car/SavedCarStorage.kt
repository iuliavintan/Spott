package com.example.spott.car

import androidx.room.*
import com.example.spott.map.GeoPoint
import kotlinx.coroutines.flow.map
import java.time.Clock

@Entity(tableName = "saved_car_location")
data class SavedCarEntity(
    @PrimaryKey val slot: Int = 1,
    val latitude: Double,
    val longitude: Double,
    val confirmedAt: Long,
    val updatedAt: Long
)

@Dao
interface SavedCarDao {
    @Query("SELECT * FROM saved_car_location WHERE slot = 1")
    fun observe(): kotlinx.coroutines.flow.Flow<SavedCarEntity?>

    @Query("""INSERT OR REPLACE INTO saved_car_location
        (slot, latitude, longitude, confirmedAt, updatedAt) VALUES (1, :latitude, :longitude, :now, :now)""")
    suspend fun save(latitude: Double, longitude: Double, now: Long)

    @Query("""UPDATE saved_car_location SET latitude = :latitude, longitude = :longitude,
        updatedAt = MAX(confirmedAt, updatedAt, :now) WHERE slot = 1""")
    suspend fun update(latitude: Double, longitude: Double, now: Long): Int

    @Query("DELETE FROM saved_car_location")
    suspend fun clear()
}

class RoomSavedCarRepository(private val dao: SavedCarDao, private val clock: Clock = Clock.systemUTC()) : SavedCarRepository {
    override fun observe() = dao.observe().map { row ->
        row?.let { SavedCarLocation(GeoPoint(it.latitude, it.longitude), it.confirmedAt, it.updatedAt) }
    }
    override suspend fun save(point: GeoPoint) = dao.save(point.latitude, point.longitude, clock.millis())
    override suspend fun update(point: GeoPoint) = dao.update(point.latitude, point.longitude, clock.millis()) > 0
    override suspend fun clear() = dao.clear()
}
