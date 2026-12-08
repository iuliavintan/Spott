package com.example.spott

import android.app.Application
import androidx.room.Room
import com.example.spott.drafts.DraftDatabase
import com.example.spott.drafts.ParkingDraftRepository
import com.example.spott.drafts.RoomParkingDraftRepository
import com.example.spott.map.AndroidAddressResolver
import com.example.spott.map.GeoapifyLocationSearch

class SpottApplication : Application() {
    val mapsConfigured get() = true
    val locationSearch by lazy { GeoapifyLocationSearch(getString(R.string.geoapify_api_key)) }
    val addressResolver by lazy { AndroidAddressResolver(this) }
    private val database by lazy {
        Room.databaseBuilder(this, DraftDatabase::class.java, "spott-drafts.db")
            .addMigrations(DraftDatabase.MIGRATION_1_2).build()
    }
    val draftRepository: ParkingDraftRepository by lazy { RoomParkingDraftRepository(database.draftDao()) }
    val savedCarRepository: com.example.spott.car.SavedCarRepository by lazy {
        com.example.spott.car.RoomSavedCarRepository(database.savedCarDao())
    }
}
