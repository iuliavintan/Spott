package com.example.spott.car

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.spott.drafts.DraftDatabase
import com.example.spott.drafts.RoomParkingDraftRepository
import com.example.spott.map.*
import com.example.spott.ui.drafts.SpottApp
import com.example.spott.ui.theme.SpottTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.util.UUID

/** Fake only the external places service; navigation, confirmation and persistence are real. */
class SavedCarUiTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "car-ui-${UUID.randomUUID()}.db"
    private val db = Room.databaseBuilder(context, DraftDatabase::class.java, name).build()
    @After fun cleanup() { db.close(); context.deleteDatabase(name) }
    private val search = object : LocationSearch {
        override val available = true
        override fun startSession() = object : PlaceSearchSession {
            override suspend fun suggestions(query: String, bias: GeoPoint) = listOf(PlaceSuggestion("square", "Central square", "City"))
            override suspend fun resolve(placeId: String) = SelectedLocation(GeoPoint(45.75, 21.23), "Central square")
        }
    }
    private fun start(dark: Boolean) {
        compose.setContent {
            SpottTheme(darkTheme = dark) {
                SpottApp(RoomParkingDraftRepository(db.draftDao()), search, AddressResolver { null }, false,
                    RoomSavedCarRepository(db.savedCarDao()))
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Parked here").fetchSemanticsNodes().any { it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled).not() } }
    }
    private fun choose() {
        compose.onNodeWithText("Search for an address").performScrollTo().performClick()
        compose.onNode(hasText("Search places") and hasSetTextAction()).performTextInput("Central")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Central square").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Central square").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Confirm parked here").fetchSemanticsNodes().isNotEmpty()
        }
    }
    @Test fun lightThemeSaveAdjustCancelAndClearJourney() {
        start(false)
        compose.onNodeWithText("Parked here").performScrollTo().performClick()
        choose()
        compose.onNodeWithText("Confirm parked here").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("My parked car").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("My parked car").performClick()
        compose.onNodeWithText("45.75, 21.23").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Adjust location").performScrollTo().performClick()
        compose.onNodeWithText("Confirm adjustment").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithContentDescription("My parked car").performClick()
        compose.onNodeWithText("Clear location").performScrollTo().performClick()
        compose.onNodeWithText("Keep location").performClick()
        compose.onNodeWithText("45.75, 21.23").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Clear location").performScrollTo().performClick()
        compose.onNode(hasText("Clear location") and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("My parked car").fetchSemanticsNodes().isEmpty() }
    }
    @Test fun darkThemeCancellationDoesNotCreateCarOrDraft() {
        start(true)
        compose.onNodeWithText("Parked here").performScrollTo().performClick()
        choose()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithContentDescription("My parked car").assertDoesNotExist()
        compose.onNodeWithText("Saved drafts").performClick()
        compose.onNodeWithText("Your next report starts here").assertIsDisplayed()
    }

    @Test fun showDraftOnMapReplacesPreviouslyOpenedCarDetails() {
        kotlinx.coroutines.runBlocking {
            RoomParkingDraftRepository(db.draftDao()).create(com.example.spott.drafts.DraftInput("Library", "45", "21"))
            RoomSavedCarRepository(db.savedCarDao()).save(GeoPoint(46.0, 22.0))
        }
        start(false)
        compose.onNodeWithContentDescription("My parked car").performClick()
        compose.onNodeWithText("Saved drafts").performClick()
        compose.onNodeWithText("Library").performClick()
        compose.onNodeWithText("Show on map").performScrollTo().performClick()
        compose.onNodeWithText("View details").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Adjust location").assertDoesNotExist()
    }
}
