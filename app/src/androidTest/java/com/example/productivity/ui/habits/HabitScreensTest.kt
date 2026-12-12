package com.example.productivity.ui.habits

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.productivity.data.AppDatabase
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.Schedule
import com.example.productivity.ui.theme.GruvboxTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class) // performCustomAccessibilityActionWithLabel
@RunWith(AndroidJUnit4::class)
class HabitScreensTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: HabitRepository
    private val undo = HabitUndo()
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val today = LocalDate.now()

    // Outer rule: the database closes only after the screen under test is gone.
    @get:Rule(order = 0)
    val database = object : ExternalResource() {
        override fun before() {
            db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
            repo = HabitRepository(db)
        }

        override fun after() {
            writes.cancel()
            db.close()
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun showList(onOpenHabit: (Long) -> Unit = {}) {
        val vm = HabitViewModel(repo, undo, writes)
        compose.setContent { GruvboxTheme { HabitTrackerScreen(vm, onOpenHabit) } }
        // The list fills in once the database answers.
        for (title in dueTitles()) compose.waitUntilExactlyOneExists(hasText(title), timeoutMillis = 5_000)
    }

    private fun showDetail(habitId: Long, onBack: () -> Unit = {}) {
        val vm = HabitDetailViewModel(repo, undo, writes, habitId)
        compose.setContent { GruvboxTheme { HabitDetailScreen(vm, onBack) } }
        awaitDetailLoaded()
    }

    /** The page is blank until the habit loads from the database. */
    private fun awaitDetailLoaded() =
        compose.waitUntilExactlyOneExists(hasContentDescription("Habit name"), timeoutMillis = 5_000)

    private fun titles() = runBlocking { repo.habits.first().map { it.habit.title } }

    private fun dueTitles() = runBlocking { repo.habits.first().filter { it.isDue }.map { it.habit.title } }

    /** Days ticked for one checkpoint of [habitId]. */
    private fun ticks(habitId: Long, checkpointId: Long) =
        runBlocking { db.habitDao().getChecks(habitId).count { it.checkpointId == checkpointId } }

    private fun scheduleOf(id: Long) = runBlocking { repo.habits.first().single { it.habit.id == id }.schedule }

    private fun doneDates(id: Long) = runBlocking { db.habitDao().getChecks(id).map { it.date }.toSet() }

    private fun waitFor(condition: () -> Boolean) = compose.waitUntil(timeoutMillis = 5_000, condition)

    /** How the calendar describes [date] to screen readers. */
    private fun dayLabel(date: LocalDate): String {
        val text = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
        return if (date == today) "Today, $text" else text
    }

    @Test
    fun newHabitFromTheSheetAppearsInTheList() {
        showList()
        compose.onNodeWithText("New").performClick()
        compose.onNodeWithText("e.g. Stretch for 10 minutes").performTextInput("Meditate")
        compose.onNodeWithText("Create habit").performClick()
        compose.onNodeWithText("Meditate").assertExists()
        assertEquals(listOf("Meditate"), titles())
    }

    @Test
    fun theCircleTicksTodayAndTheRowOpensTheHabit() {
        val id = runBlocking { repo.createHabit("Stretch") }
        var opened: Long? = null
        showList(onOpenHabit = { opened = it })

        compose.onNodeWithContentDescription("Done today").assertIsOff().performClick()
        // The database answers before the screen does: wait on what's shown.
        compose.waitUntilExactlyOneExists(hasContentDescription("Done today") and isOn(), timeoutMillis = 5_000)
        compose.onNodeWithText("1-day streak").assertExists()
        assertEquals(setOf(today), doneDates(id))

        compose.onNodeWithText("Stretch").performClick()
        assertEquals(id, opened)
    }

    @Test
    fun moveUpAndDownReorderForScreenReaders() {
        runBlocking { listOf("A", "B", "C").forEach { repo.createHabit(it) } }
        showList()
        compose.onNodeWithText("C").performCustomAccessibilityActionWithLabel("Move up")
        waitFor { titles() == listOf("A", "C", "B") }
        compose.onNodeWithText("A").performCustomAccessibilityActionWithLabel("Move down")
        waitFor { titles() == listOf("C", "A", "B") }
    }

    @Test
    fun pastDaysCanBeTickedAndUntickedButFutureDaysCant() {
        val id = runBlocking { repo.createHabit("Read") }
        showDetail(id)
        // Yesterday may be in last month: go there first if so.
        val yesterday = today.minusDays(1)
        if (yesterday.month != today.month) compose.onNodeWithContentDescription("Previous month").performScrollTo().performClick()

        compose.onNodeWithContentDescription(dayLabel(yesterday)).performScrollTo().performClick()
        // Current streak, best streak and total.
        compose.waitUntilNodeCount(hasText("1 day"), 3, timeoutMillis = 5_000)
        assertEquals(setOf(yesterday), doneDates(id))

        compose.onNodeWithContentDescription(dayLabel(yesterday)).performScrollTo().performClick()
        waitFor { yesterday !in doneDates(id) }

        if (yesterday.month != today.month) compose.onNodeWithContentDescription("Next month").performScrollTo().performClick()
        val tomorrow = today.plusDays(1)
        if (tomorrow.month == today.month) {
            compose.onNodeWithContentDescription(dayLabel(tomorrow)).assertIsNotEnabled()
        }
    }

    @Test
    fun renamingOnTheHabitPageSaves() {
        val id = runBlocking { repo.createHabit("Read") }
        showDetail(id)
        compose.onNodeWithContentDescription("Habit name").performTextReplacement("Read 20 pages")
        waitFor { titles() == listOf("Read 20 pages") }
    }

    @Test
    fun deletingOnTheHabitPageLeavesAndTheListOffersUndo() {
        val id = runBlocking { repo.createHabit("Stretch") }
        runBlocking { repo.setTick(repo.checkpoints(id).single().id, today, true) }
        // As in the app: the page closes back onto the list.
        val detailVm = HabitDetailViewModel(repo, undo, writes, id)
        val listVm = HabitViewModel(repo, undo, writes)
        var onDetail by mutableStateOf(true)
        compose.setContent {
            GruvboxTheme {
                if (onDetail) HabitDetailScreen(detailVm, onBack = { onDetail = false })
                else HabitTrackerScreen(listVm, onOpenHabit = {})
            }
        }

        awaitDetailLoaded()
        compose.onNodeWithText("Delete habit").performScrollTo().performClick()
        waitFor { !onDetail && titles().isEmpty() }
        compose.onNodeWithText("Undo").performClick()
        waitFor { titles() == listOf("Stretch") }
        // Its history comes back too.
        assertEquals(setOf(today), doneDates(id))
    }

    @Test
    fun theNewSheetSetsASchedule() {
        showList()
        compose.onNodeWithText("New").performClick()
        compose.onNodeWithText("e.g. Stretch for 10 minutes").performTextInput("Gym")
        compose.onNodeWithText("Weekly").performClick()
        compose.onNodeWithText("3×").performClick()
        compose.onNodeWithText("Create habit").performClick()
        waitFor { titles() == listOf("Gym") }
        val id = runBlocking { repo.habits.first().single().habit.id }
        assertEquals(Schedule.PerWeek(3), scheduleOf(id))
    }

    @Test
    fun habitsNotDueTodayHideBehindTheEye() {
        runBlocking {
            repo.createHabit("Stretch")
            repo.createHabit("Mow the lawn", Schedule.OnDays(setOf(today.dayOfWeek.plus(1))))
        }
        showList()
        compose.onNodeWithText("Mow the lawn").assertDoesNotExist()
        compose.onNodeWithText("1 not due today").performClick()
        compose.waitUntilExactlyOneExists(hasText("Mow the lawn"), timeoutMillis = 5_000)
        compose.onNodeWithText("Not due today").assertExists()
        compose.onNodeWithContentDescription("Show habits not due today").performClick()
        compose.waitUntilDoesNotExist(hasText("Mow the lawn"), timeoutMillis = 5_000)
    }

    @Test
    fun eachCheckpointTicksOnTheList() {
        val id = runBlocking { repo.createHabit("Teeth") }
        val floss = runBlocking {
            repo.renameCheckpoint(repo.checkpoints(id).single().id, "Brush")
            repo.addCheckpoint(id, "Floss")
            repo.checkpoints(id).single { it.title == "Floss" }.id
        }
        showList()
        compose.waitUntilExactlyOneExists(hasText("Floss"), timeoutMillis = 5_000)
        compose.onNodeWithText("0/2").assertExists()
        compose.onNodeWithText("Floss").performClick()
        waitFor { ticks(id, floss) == 1 }
        compose.waitUntilExactlyOneExists(hasText("1/2"), timeoutMillis = 5_000)
    }

    @Test
    fun checkpointsAreAddedOnTheHabitPageAndPastDaysTickedEach() {
        val id = runBlocking { repo.createHabit("Teeth") }
        showDetail(id)
        compose.onNodeWithText("Add checkpoint").performClick()
        compose.onNode(hasSetTextAction() and !hasContentDescription("Habit name")).performTextInput("Floss")
        compose.onNodeWithText("Add").performClick()
        waitFor { runBlocking { repo.checkpoints(id).size } == 2 }
        compose.waitUntilExactlyOneExists(hasText("Counts as done"), timeoutMillis = 5_000)

        // With two checkpoints, a day opens a sheet listing them.
        val yesterday = today.minusDays(1)
        if (yesterday.month != today.month) compose.onNodeWithContentDescription("Previous month").performScrollTo().performClick()
        compose.onNodeWithContentDescription(dayLabel(yesterday)).performScrollTo().performClick()
        compose.waitUntilExactlyOneExists(hasText("Floss") and isToggleable(), timeoutMillis = 5_000)
        compose.onNode(hasText("Floss") and isToggleable()).performClick()
        val flossId = runBlocking { repo.checkpoints(id).single { it.title == "Floss" }.id }
        waitFor { runBlocking { db.habitDao().getChecks(id) }.any { it.checkpointId == flossId && it.date == yesterday } }
    }

    @Test
    fun theScheduleChangesOnTheHabitPage() {
        val id = runBlocking { repo.createHabit("Clear inbox") }
        showDetail(id)
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Some days").performClick()
        waitFor { scheduleOf(id) == Schedule.OnDays(DayOfWeek.entries.take(5).toSet()) }
        compose.waitUntilExactlyOneExists(hasText("Weekdays"), timeoutMillis = 5_000)
    }
}
