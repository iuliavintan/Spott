package com.example.spott.car

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.spott.drafts.*
import com.example.spott.map.GeoPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class SavedCarRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "car-${UUID.randomUUID()}.db"
    private var database: DraftDatabase? = null
    private val clock = Clock.fixed(Instant.ofEpochMilli(1000), ZoneOffset.UTC)
    private fun open(): DraftDatabase = Room.databaseBuilder(context, DraftDatabase::class.java, name)
        .addMigrations(DraftDatabase.MIGRATION_1_2).build().also { database = it }
    @After fun cleanup() { database?.close(); context.deleteDatabase(name) }

    @Test fun saveReadsOneActivePositionAndReplacementDoesNotTouchDrafts() = runTest {
        val db = open()
        val drafts = RoomParkingDraftRepository(db.draftDao(), clock)
        val id = drafts.create(DraftInput("Library", "45", "21", "Keep this"))
        val original = drafts.observeDraft(id).first()
        val cars = RoomSavedCarRepository(db.savedCarDao(), clock)
        assertNull(cars.observe().first())
        cars.save(GeoPoint(45.0, 21.0))
        assertEquals(SavedCarLocation(GeoPoint(45.0, 21.0), 1000, 1000), cars.observe().first())
        cars.save(GeoPoint(46.0, 22.0))
        assertEquals(GeoPoint(46.0, 22.0), cars.observe().first()!!.point)
        assertEquals(original, drafts.observeDraft(id).first())
        cars.clear()
        assertNull(cars.observe().first())
        assertEquals(listOf(original), drafts.observeDrafts().first())
    }

    @Test fun updatePreservesConfirmationAndReopeningRestoresPosition() = runTest {
        var db = open()
        var cars = RoomSavedCarRepository(db.savedCarDao(), clock)
        assertFalse(cars.update(GeoPoint(45.0, 21.0)))
        cars.save(GeoPoint(45.0, 21.0))
        val later = Clock.fixed(Instant.ofEpochMilli(2000), ZoneOffset.UTC)
        cars = RoomSavedCarRepository(db.savedCarDao(), later)
        assertTrue(cars.update(GeoPoint(46.0, 22.0)))
        db.close()
        db = open()
        cars = RoomSavedCarRepository(db.savedCarDao(), later)
        assertEquals(SavedCarLocation(GeoPoint(46.0, 22.0), 1000, 2000), cars.observe().first())
        cars.clear()
        db.close()
        assertNull(RoomSavedCarRepository(open().savedCarDao()).observe().first())
    }

    @Test fun migrationFromExportedVersionOneKeepsAllDraftFields() = runTest {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val schema = JSONObject(assets.open("com.example.spott.drafts.DraftDatabase/1.json").bufferedReader().use { it.readText() })
            .getJSONObject("database")
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (index in 0 until setup.length()) old.execSQL(setup.getString(index))
            old.execSQL("INSERT INTO parking_report_drafts VALUES ('legacy', 'Library', 45.0, 21.0, 'Keep me', 100, 200)")
            old.version = 1
        }
        val db = open() // Room validates the migrated schema when the first query opens it.
        assertEquals(ParkingReportDraft("legacy", "Library", 45.0, 21.0, "Keep me", 100, 200),
            RoomParkingDraftRepository(db.draftDao()).observeDraft("legacy").first())
        val cars = RoomSavedCarRepository(db.savedCarDao(), clock)
        assertNull(cars.observe().first())
        cars.save(GeoPoint(46.0, 22.0))
        assertEquals(GeoPoint(46.0, 22.0), cars.observe().first()!!.point)
    }
}
