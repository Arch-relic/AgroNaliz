package ru.fo6osik.workjournal

import android.view.View
import android.widget.Button
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Read-only UI checks; use only on a disposable TEST emulator. */
@RunWith(AndroidJUnit4::class)
class NavigationGridUiTest {
    @Before fun requireTestEmulator() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "ru.fo6osik.workjournal.debugtest")
        check(android.os.Build.HARDWARE in setOf("ranchu", "goldfish"))
    }

    private fun assertAligned(first: View, second: View) {
        assertEquals(first.top, second.top)
        assertEquals(first.bottom, second.bottom)
        assertEquals(first.height, second.height)
    }

    @Test fun mainMenuUsesTwoColumnsAndWideOptions() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            onView(withId(R.id.buttonMachines)).check(matches(isDisplayed()))
            scenario.onActivity { activity ->
                val first = activity.findViewById<NavigationTileButton>(R.id.buttonMachines)
                val second = activity.findViewById<NavigationTileButton>(R.id.buttonFields)
                val third = activity.findViewById<NavigationTileButton>(R.id.buttonWorkNotes)
                val options = activity.findViewById<Button>(R.id.buttonOptions)
                assertTrue(first.width > 0)
                assertTrue(kotlin.math.abs(first.width - second.width) <= 1)
                assertTrue(kotlin.math.abs(first.width - third.width) <= 1)
                assertAligned(first, second)
                assertTrue(first.height >= first.width)
                assertTrue(options.width > first.width + second.width)
                assertTrue(options.height >= (96 * activity.resources.displayMetrics.density).toInt())
                assertEquals("Опции", options.text.toString())
                val sample = android.graphics.Bitmap.createBitmap(first.width, first.height, android.graphics.Bitmap.Config.ARGB_8888)
                first.draw(android.graphics.Canvas(sample))
                assertEquals(android.graphics.Color.rgb(234, 234, 234), sample.getPixel(first.width / 2, first.height / 10))
                sample.recycle()
            }
        }
    }

    @Test fun workRecordsMovesHarvestIntoSeasonMenu() {
        ActivityScenario.launch(WorkRecordsActivity::class.java).use { scenario ->
            onView(withId(R.id.buttonEventJournal)).check(matches(isDisplayed()))
            scenario.onActivity { activity ->
                assertNull(activity.findViewById<View>(R.id.buttonHarvest))
                assertTrue(activity.findViewById<View>(R.id.buttonSeasonWorks) is NavigationTileButton)
                assertAligned(activity.findViewById(R.id.buttonEventJournal), activity.findViewById(R.id.buttonSeasonWorks))
            }
            onView(withId(R.id.buttonWarehouse)).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click())
            onView(withId(R.id.buttonAddWarehouse)).check(matches(isDisplayed()))
            pressBack()
            onView(withId(R.id.buttonSeasonWorks)).perform(click())
            onView(withId(R.id.buttonHarvest)).check(matches(withText("Уборочная")))
            onView(withId(R.id.buttonFieldWorks)).perform(click())
            onView(withId(R.id.buttonAddSeasonWork)).check(matches(isDisplayed()))
            pressBack()
            onView(withId(R.id.buttonHarvest)).check(matches(isDisplayed()))
            pressBack()
            onView(withId(R.id.buttonSeasonWorks)).check(matches(isDisplayed()))
        }
    }

    @Test fun machineMenuRetainsAllThreeDestinations() {
        ActivityScenario.launch(MachinesActivity::class.java).use { scenario ->
            onView(withId(R.id.buttonTractors)).check(matches(isDisplayed()))
            scenario.onActivity { activity ->
                val first = activity.findViewById<NavigationTileButton>(R.id.buttonTractors)
                val second = activity.findViewById<NavigationTileButton>(R.id.buttonImplements)
                val third = activity.findViewById<NavigationTileButton>(R.id.buttonMaintenance)
                assertTrue(first.width > 0)
                assertTrue(kotlin.math.abs(first.width - second.width) <= 1)
                assertTrue(kotlin.math.abs(first.width - third.width) <= 1)
                assertAligned(first, second)
            }
        }
    }
}
