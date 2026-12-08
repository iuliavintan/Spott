package com.example.spott.car

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.spott.drafts.DraftDatabase
import com.example.spott.map.GeoPoint
import com.example.spott.map.MapUiState
import com.example.spott.ui.map.NativeParkingMap
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.util.UUID

@Suppress("DEPRECATION")
class NativeCarMarkerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "native-car-${UUID.randomUUID()}.db"
    private val db = Room.databaseBuilder(context, DraftDatabase::class.java, name).build()
    @After fun cleanup() { db.close(); context.deleteDatabase(name) }

    @Test fun roomWritesMoveAndRemoveTheActualMapLibreCarAnnotation() {
        val repository = RoomSavedCarRepository(db.savedCarDao())
        var styleReady = false
        compose.setContent {
            val car by repository.observe().collectAsStateWithLifecycle(initialValue = null)
            NativeParkingMap(MapUiState(savedCar = car), false, 128.dp, {}, {}, {},
                styleJson = """{"version":8,"sources":{},"layers":[]}""") { styleReady = true }
        }
        var map: MapLibreMap? = null
        compose.runOnIdle {
            val view = findMap(compose.activity.window.decorView)!!
            view.getMapAsync { ready ->
                map = ready

            }
        }
        compose.waitUntil(10_000) { styleReady }
        runBlocking { repository.save(GeoPoint(45.0, 21.0)) }
        compose.waitUntil(10_000) {
            var matches = false
            compose.runOnIdle { matches = map!!.markers.singleOrNull()?.title == "My parked car" }
            matches
        }
        runBlocking { repository.update(GeoPoint(46.0, 22.0)) }
        compose.waitUntil(10_000) {
            var matches = false
            compose.runOnIdle { matches = map!!.markers.singleOrNull()?.position?.latitude == 46.0 }
            matches
        }
        compose.runOnIdle { assertEquals(22.0, map!!.markers.single().position.longitude, 0.0) }
        runBlocking { repository.clear() }
        compose.waitUntil(10_000) {
            var empty = false
            compose.runOnIdle { empty = map!!.markers.isEmpty() }
            empty
        }
    }

    private fun findMap(view: View): MapView? {
        if (view is MapView) return view
        if (view is ViewGroup) for (index in 0 until view.childCount) findMap(view.getChildAt(index))?.let { return it }
        return null
    }
}
