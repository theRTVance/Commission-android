package com.rtvance.commission.ui.create

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ManagedUser
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.repo.UserSource
import com.rtvance.commission.data.session.ChoreChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreateChoreViewModelTest {
    private class FakeChores : ChoreSource {
        var created: Pair<List<Pair<String, String>>, Int>? = null
        var result: ApiResult<Unit> = ApiResult.Ok(Unit)
        override suspend fun activeChores(): ApiResult<List<Chore>> = error("unused")
        var saved: Chore = Chore(id = 5, taskName = "Tubby", assignedUserId = 2, repeatType = "weekly", repeatDays = listOf(1))
        var replaced: Triple<Int, List<Pair<String, String>>, Int>? = null
        override suspend fun detail(id: Int): ApiResult<Chore> = ApiResult.Ok(saved)
        var series = listOf(com.rtvance.commission.data.model.RepeatingChore(id = 5, rootIds = listOf(5, 6, 7), repeatType = "weekly", repeatDays = listOf(1, 3, 5)))
        override suspend fun repeating(): ApiResult<List<com.rtvance.commission.data.model.RepeatingChore>> = ApiResult.Ok(series)
        override suspend fun replaceChore(id: Int, fields: List<Pair<String, String>>, images: List<PhotoFile>): ApiResult<Unit> {
            replaced = Triple(id, fields, images.size)
            return ApiResult.Ok(Unit)
        }
        override suspend fun createChore(fields: List<Pair<String, String>>, referenceImages: List<PhotoFile>): ApiResult<Unit> {
            created = fields to referenceImages.size
            return result
        }
    }

    private class FakeUsers : UserSource {
        override suspend fun users(): ApiResult<List<ManagedUser>> = ApiResult.Ok(
            listOf(
                ManagedUser(1, "RT", role = "admin"),
                ManagedUser(2, "Ariya", role = "child"),
                ManagedUser(3, "Kiosk", role = "kiosk"),
                ManagedUser(4, "Gone", role = "child", isActive = false),
            ),
        )
        override suspend fun create(body: JsonObject): ApiResult<ManagedUser> = error("unused")
        override suspend fun update(id: Int, body: JsonObject): ApiResult<Unit> = error("unused")
    }

    private val chores = FakeChores()
    private val changes = ChoreChanges()
    private lateinit var vm: CreateChoreViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        vm = CreateChoreViewModel(chores, FakeUsers(), changes)
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun assigneeListSkipsKioskAndDisabledAccounts() =
        assertEquals(listOf("RT", "Ariya"), vm.state.value.users.map { it.name })

    private fun conflict() = ApiResult.Failure(ApiException(409, "School conflict", schoolConflict = true, schoolTimes = listOf("2026-11-09T16:00:00Z")))

    @Test fun schoolConflictAsksTwiceThenResendsWithConfirmSchool() {
        vm.edit { it.copy(name = "Dishes", assigneeId = 2) }
        chores.result = conflict()
        var done = false
        vm.save { done = true }
        assertEquals(1, vm.state.value.schoolStep)
        assertEquals(listOf("2026-11-09T16:00:00Z"), vm.state.value.schoolTimes)
        assertNull(vm.state.value.error)
        assertTrue(chores.created!!.first.none { it.first == "confirm_school" })
        vm.nextSchoolStep { done = true }
        assertEquals(2, vm.state.value.schoolStep)
        assertFalse(done)
        chores.result = ApiResult.Ok(Unit)
        vm.nextSchoolStep { done = true }
        assertTrue(chores.created!!.first.contains("confirm_school" to "true"))
        assertEquals(0, vm.state.value.schoolStep)
        assertTrue(done)
    }

    @Test fun cancellingEitherSchoolStepCreatesNothingMore() {
        vm.edit { it.copy(name = "Dishes", assigneeId = 2) }
        chores.result = conflict()
        vm.save { }
        val first = chores.created
        vm.nextSchoolStep { }
        vm.cancelSchool()
        assertEquals(0, vm.state.value.schoolStep)
        assertTrue(first === chores.created)
    }

    @Test fun editShowsEveryWeekdayOfTheSeriesNotJustTheRowsOwnDay() {
        val v = CreateChoreViewModel(chores, FakeUsers(), changes, editId = 5)
        assertEquals(setOf(1, 3, 5), v.state.value.draft.weekDays)
        assertFalse(v.state.value.scheduleChanged)
    }

    @Test fun changingTheDaysAsksScopeAndSendsTheChoice() {
        val v = CreateChoreViewModel(chores, FakeUsers(), changes, editId = 5)
        v.edit { it.copy(weekDays = setOf(2, 4)) }
        assertTrue(v.state.value.scheduleChanged)
        var done = false
        v.save { done = true }
        assertTrue(v.state.value.askScope)
        assertNull(chores.replaced)
        v.save("all") { done = true }
        val f = chores.replaced!!.second
        assertTrue(f.contains("scope" to "all"))
        assertTrue(f.contains("repeat_type" to "weekly"))
        assertTrue(f.contains("repeat_days" to "[2,4]"))
        assertTrue(done)
    }

    @Test fun editingOtherFieldsOfARepeatingChoreDoesNotSendTheSchedule() {
        val v = CreateChoreViewModel(chores, FakeUsers(), changes, editId = 5)
        v.edit { it.copy(name = "Renamed") }
        v.save("all") { }
        assertTrue(chores.replaced!!.second.none { it.first.startsWith("repeat_") })
        v.save("one") { }
        assertTrue(chores.replaced!!.second.none { it.first.startsWith("repeat_") })
    }

    @Test fun lateUnpaidSwitchIsSentOnCreateAndDefaultsOff() {
        vm.edit { it.copy(name = "Dishes", assigneeId = 2) }
        vm.save { }
        assertTrue(chores.created!!.first.contains("late_unpaid" to "false"))
        vm.edit { it.copy(lateUnpaid = true) }
        vm.save { }
        assertTrue(chores.created!!.first.contains("late_unpaid" to "true"))
    }

    @Test fun anyWeekdayChainOrInstanceOfASeriesFindsTheWholeSeries() {
        val school = com.rtvance.commission.data.model.RepeatingChore(id = 10, rootIds = listOf(10, 11, 12, 13, 14), seriesId = "77", repeatType = "weekly", repeatDays = listOf(1, 2, 3, 4, 5))
        val other = com.rtvance.commission.data.model.RepeatingChore(id = 20, rootIds = listOf(20), seriesId = "88", repeatType = "weekly", repeatDays = listOf(6))
        val all = listOf(other, school)
        // a Thursday chain's root, a Friday chain's instance whose parent is not the first root, and an unrelated id
        listOf(
            Chore(id = 13, seriesId = "77", repeatType = "weekly", repeatDays = listOf(4)),
            Chore(id = 999, seriesId = "77", parentChoreId = "14", repeatType = "weekly", repeatDays = listOf(5)),
            Chore(id = 555, seriesId = "77", parentChoreId = "123456", repeatType = "weekly", repeatDays = listOf(2)),
        ).forEach { c -> assertEquals(listOf(1, 2, 3, 4, 5), seriesEntryFor(c, all)!!.repeatDays) }
        assertNull(seriesEntryFor(Chore(id = 1, seriesId = "99"), all))
    }

    @Test fun editOfAnInstanceShowsAllDaysOfItsSeries() {
        chores.saved = Chore(id = 99, taskName = "School", assignedUserId = 2, seriesId = "77", parentChoreId = "424242", repeatType = "weekly", repeatDays = listOf(5))
        chores.series = listOf(com.rtvance.commission.data.model.RepeatingChore(id = 10, rootIds = listOf(10, 11), seriesId = "77", repeatType = "weekly", repeatDays = listOf(1, 2, 3, 4, 5)))
        val v = CreateChoreViewModel(chores, FakeUsers(), changes, editId = 99)
        assertEquals(setOf(1, 2, 3, 4, 5), v.state.value.draft.weekDays)
    }

    @Test fun invalidDraftIsNotSent() {
        var done = false
        vm.save { done = true }
        assertNull(chores.created)
        assertFalse(done)
        assertNotNull(vm.state.value.error)
    }

    @Test fun validDraftIsSentAndNotifiesOpenLists() {
        var notified = 0
        val scope = CoroutineScope(Dispatchers.Main)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { changes.flow.collect { notified++ } }
        vm.edit { it.copy(name = "Dishes", assigneeId = 2) }
        vm.addPhoto(PhotoFile("a.jpg", byteArrayOf(1)))
        var done = false
        vm.save { done = true }
        assertTrue(done)
        assertEquals(1, chores.created!!.second)
        assertTrue(chores.created!!.first.contains("task_name" to "Dishes"))
        assertEquals(1, notified)
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    @Test fun serverRefusalKeepsTheDraftAndShowsMessage() {
        chores.result = ApiResult.Failure(ApiException(400, "Kiosk users cannot be assigned chores"))
        vm.edit { it.copy(name = "Dishes", assigneeId = 2) }
        var done = false
        vm.save { done = true }
        assertFalse(done)
        assertEquals("Kiosk users cannot be assigned chores", vm.state.value.error)
        assertEquals("Dishes", vm.state.value.draft.name)
        assertFalse(vm.state.value.saving)
    }

    @Test fun photosAreCappedAtTwentyOne() {
        repeat(25) { vm.addPhoto(PhotoFile("p$it.jpg", byteArrayOf(1))) }
        assertEquals(21, vm.state.value.photos.size)
        vm.removePhoto(0)
        assertEquals(20, vm.state.value.photos.size)
    }

    @Test fun editModePrefillsAndAsksScopeForRepeatingChores() {
        val edit = CreateChoreViewModel(chores, FakeUsers(), changes, editId = 5)
        assertEquals("Tubby", edit.state.value.draft.name)
        var done = false
        edit.save { done = true }
        assertTrue(edit.state.value.askScope)
        assertNull(chores.replaced)
        edit.save("all") { done = true }
        assertTrue(done)
        assertEquals(5, chores.replaced!!.first)
        assertTrue(chores.replaced!!.second.contains("scope" to "all"))
        assertNull(chores.created)
    }

    @Test fun editingASingleChoreSavesWithoutAskingScope() {
        chores.saved = Chore(id = 6, taskName = "Dishes", assignedUserId = 2)
        val edit = CreateChoreViewModel(chores, FakeUsers(), changes, editId = 6)
        var done = false
        edit.save { done = true }
        assertTrue(done)
        assertFalse(edit.state.value.askScope)
        assertEquals(6, chores.replaced!!.first)
    }
}
