package com.davidkirsch.snapreturn.presentation.ui.viewmodel

import app.cash.turbine.test
import com.davidkirsch.snapreturn.data.local.dao.GeminiReceiptParser
import com.davidkirsch.snapreturn.data.repository.BillingRepository
import com.davidkirsch.snapreturn.data.repository.ReceiptRepository
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.domain.usecase.*
import com.davidkirsch.snapreturn.presentation.utils.AnalyticsManager
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.presentation.utils.CalendarSyncManager
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EmptyStateViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    
    private val getUpcomingDeadlinesUseCase = mockk<GetUpcomingDeadlinesUseCase>()
    private val updateReceiptItemUseCase = mockk<UpdateReceiptItemUseCase>()
    private val updateReceiptItemsUseCase = mockk<UpdateReceiptItemsUseCase>()
    private val calendarSync = mockk<CalendarSyncManager>(relaxed = true)
    private val deleteReceiptItemUseCase = mockk<DeleteReceiptItemUseCase>()
    private val markItemAsReturnedUseCase = mockk<MarkItemAsReturnedUseCase>()
    private val repository = mockk<ReceiptRepository>()
    private val firestoreRepository = mockk<com.davidkirsch.snapreturn.data.repository.FirestoreRepository>(relaxed = true)
    private val receiptParser = mockk<GeminiReceiptParser>()
    private val billingRepository = mockk<BillingRepository>(relaxed = true)
    private val storePolicyRepository = mockk<com.davidkirsch.snapreturn.data.repository.StorePolicyRepository>(relaxed = true)
    private val cardBenefitRepository = mockk<com.davidkirsch.snapreturn.data.repository.CardBenefitRepository>(relaxed = true)
    private val analyticsManager = mockk<AnalyticsManager>(relaxed = true)
    private val barcodeManager = mockk<BarcodeManager>()
    private val preferenceManager = mockk<com.davidkirsch.snapreturn.data.local.PreferenceManager>(relaxed = true)
    private val rewardedAdManager = mockk<com.davidkirsch.snapreturn.presentation.utils.RewardedAdManager>(relaxed = true)

    private lateinit var viewModel: EmptyStateViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any<String>(), any<String>()) } returns 0
        every { android.util.Log.i(any<String>(), any<String>()) } returns 0
        every { android.util.Log.w(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>(), any<Throwable>()) } returns 0

        every { billingRepository.isSubscribed } returns MutableStateFlow(false)
        every { preferenceManager.getMaxActiveItems(any()) } answers { if (firstArg()) 10 else 1 }
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns flowOf(emptyList())
        every { repository.getAllPriceDropSavingsEvents() } returns flowOf(emptyList())
        coEvery { updateReceiptItemUseCase.execute(any()) } returns Result.success(Unit)
        coEvery { repository.unmarkItemAsReturned(any()) } returns Result.success(Unit)
        
        viewModel = createViewModel()
    }

    private fun createViewModel() = EmptyStateViewModel(
        getUpcomingDeadlinesUseCase,
        updateReceiptItemUseCase,
        updateReceiptItemsUseCase,
        calendarSync,
        deleteReceiptItemUseCase,
        markItemAsReturnedUseCase,
        repository,
        firestoreRepository,
        receiptParser,
        billingRepository,
        storePolicyRepository,
        cardBenefitRepository,
        analyticsManager,
        barcodeManager,
        preferenceManager,
        rewardedAdManager
    )

    @After
    fun tearDown() {
        unmockkStatic(android.util.Log::class)
        Dispatchers.resetMain()
    }

    @Test
    fun `selecting task for view by ID reflects latest state from tasks flow`() = runTest {
        val taskId = "123"
        val initialTask = ReceiptItem(id = taskId, itemName = "Initial Item", isReturned = false)
        val updatedTask = initialTask.copy(itemName = "Updated Item", isReturned = true)
        
        val tasksFlow = MutableStateFlow(listOf(initialTask))
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns tasksFlow

        // We need to re-init viewModel to pick up the new tasksFlow mock
        viewModel = createViewModel()

        viewModel.selectedTaskForView.test {
            assertEquals(null, awaitItem())

            viewModel.selectTaskForView(initialTask)
            assertEquals(initialTask, awaitItem())

            // Simulate DB update causing tasks flow to emit updated item
            tasksFlow.value = listOf(updatedTask)
            val received = awaitItem()
            assertEquals("Updated Item", received?.itemName)
            assertEquals(true, received?.isReturned)
        }
    }

    @Test
    fun `revertReturnedItem blocks when free user already has 1 active item`() = runTest {
        val today = java.time.LocalDate.now()
        val activeItem = ReceiptItem(id = "1", itemName = "Active Item", returnDeadlineDateString = today.plusDays(5).toString(), isReturned = false)
        val returnedItem = ReceiptItem(id = "2", itemName = "Returned Item", returnDeadlineDateString = today.plusDays(5).toString(), isReturned = true)

        val tasksFlow = MutableStateFlow(listOf(activeItem, returnedItem))
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns tasksFlow
        every { billingRepository.isSubscribed } returns MutableStateFlow(false)

        viewModel = createViewModel()
        backgroundScope.launch { viewModel.tasks.collect {} }
        backgroundScope.launch { viewModel.activeReturnItemsCount.collect {} }
        viewModel.refreshData()
        testScheduler.advanceTimeBy(300)
        testScheduler.runCurrent()

        val success = viewModel.revertReturnedItem(returnedItem)
        assertFalse(success)
        coVerify(exactly = 0) { repository.unmarkItemAsReturned(any()) }
    }

    @Test
    fun `revertReturnedItem succeeds when free user has 0 active items`() = runTest {
        val today = java.time.LocalDate.now()
        val returnedItem = ReceiptItem(id = "2", itemName = "Returned Item", returnDeadlineDateString = today.plusDays(5).toString(), isReturned = true)

        val tasksFlow = MutableStateFlow(listOf(returnedItem))
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns tasksFlow
        every { billingRepository.isSubscribed } returns MutableStateFlow(false)

        viewModel = createViewModel()
        backgroundScope.launch { viewModel.tasks.collect {} }
        backgroundScope.launch { viewModel.activeReturnItemsCount.collect {} }
        viewModel.refreshData()
        testScheduler.advanceTimeBy(300)
        testScheduler.runCurrent()

        val success = viewModel.revertReturnedItem(returnedItem)
        testScheduler.advanceUntilIdle()
        assertTrue(success)
        coVerify(exactly = 1) { repository.unmarkItemAsReturned(2L) }
    }

    @Test
    fun `revertReturnedItem blocks when subscribed user already has 10 active items`() = runTest {
        val today = java.time.LocalDate.now()
        val activeItems = (1..10).map { i ->
            ReceiptItem(id = "$i", itemName = "Item $i", returnDeadlineDateString = today.plusDays(5).toString(), isReturned = false)
        }
        val returnedItem = ReceiptItem(id = "11", itemName = "Returned Item", returnDeadlineDateString = today.plusDays(5).toString(), isReturned = true)

        val tasksFlow = MutableStateFlow(activeItems + returnedItem)
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns tasksFlow
        every { billingRepository.isSubscribed } returns MutableStateFlow(true)

        viewModel = createViewModel()
        backgroundScope.launch { viewModel.tasks.collect {} }
        backgroundScope.launch { viewModel.activeReturnItemsCount.collect {} }
        viewModel.refreshData()
        testScheduler.advanceTimeBy(300)
        testScheduler.runCurrent()

        val success = viewModel.revertReturnedItem(returnedItem)
        assertFalse(success)
        coVerify(exactly = 0) { repository.unmarkItemAsReturned(any()) }
    }

    @Test
    fun `saveTaskEdits blocks activating an expired item when limit reached`() = runTest {
        val today = java.time.LocalDate.now()
        val activeItem = ReceiptItem(id = "1", itemName = "Active Item", returnDeadlineDateString = today.plusDays(5).toString(), isReturned = false)
        val expiredItem = ReceiptItem(id = "2", itemName = "Expired Item", returnDeadlineDateString = today.minusDays(5).toString(), isReturned = false)

        val tasksFlow = MutableStateFlow(listOf(activeItem, expiredItem))
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns tasksFlow
        every { billingRepository.isSubscribed } returns MutableStateFlow(false)

        viewModel = createViewModel()
        backgroundScope.launch { viewModel.tasks.collect {} }
        backgroundScope.launch { viewModel.activeReturnItemsCount.collect {} }
        viewModel.refreshData()
        testScheduler.advanceTimeBy(300)
        testScheduler.runCurrent()

        val editedExpiredItem = expiredItem.copy(returnDeadlineDateString = today.plusDays(10).toString())
        val success = viewModel.saveTaskEdits(editedExpiredItem)
        assertFalse(success)
    }

    @Test
    fun `saveTaskEdits allows editing an already active item when at limit`() = runTest {
        val today = java.time.LocalDate.now()
        val activeItem = ReceiptItem(id = "1", itemName = "Active Item", returnDeadlineDateString = today.plusDays(5).toString(), isReturned = false)

        val tasksFlow = MutableStateFlow(listOf(activeItem))
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns tasksFlow
        every { billingRepository.isSubscribed } returns MutableStateFlow(false)

        viewModel = createViewModel()
        backgroundScope.launch { viewModel.tasks.collect {} }
        backgroundScope.launch { viewModel.activeReturnItemsCount.collect {} }
        viewModel.refreshData()
        testScheduler.advanceTimeBy(300)
        testScheduler.runCurrent()

        val editedActiveItem = activeItem.copy(itemName = "Renamed Active Item")
        val success = viewModel.saveTaskEdits(editedActiveItem)
        assertTrue(success)
    }

    @Test
    fun `revertReturnedItem upserts calendar event when permissions granted`() = runTest {
        val today = java.time.LocalDate.now()
        val returnedItem = ReceiptItem(
            id = "2",
            itemName = "Returned Item",
            category = "Returned Items",
            originalCategory = "Electronics",
            returnPolicyDays = 30,
            returnDeadlineDateString = today.plusDays(5).toString(),
            isReturned = true
        )

        val tasksFlow = MutableStateFlow(listOf(returnedItem))
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns tasksFlow
        every { calendarSync.hasCalendarPermissions() } returns true
        coEvery { calendarSync.upsertReturnDeadlineEvent(any()) } returns 777L

        viewModel = createViewModel()
        backgroundScope.launch { viewModel.tasks.collect {} }
        testScheduler.advanceTimeBy(300)
        testScheduler.runCurrent()

        val success = viewModel.revertReturnedItem(returnedItem)
        testScheduler.advanceUntilIdle()
        assertTrue(success)
        coVerify(exactly = 1) { calendarSync.upsertReturnDeadlineEvent(match { it.id == "2" && !it.isReturned && it.category == "Electronics" }) }
        coVerify(exactly = 1) { updateReceiptItemUseCase.execute(match { it.calendarEventId == 777L && it.category == "Electronics" && it.originalCategory == null }) }
    }

    @Test
    fun `updateTask upserts calendar event when permissions granted`() = runTest {
        val today = java.time.LocalDate.now()
        val activeItem = ReceiptItem(id = "3", itemName = "Item To Update", returnPolicyDays = 30, returnDeadlineDateString = today.plusDays(10).toString(), isReturned = false)

        every { calendarSync.hasCalendarPermissions() } returns true
        coEvery { calendarSync.upsertReturnDeadlineEvent(any()) } returns 888L

        viewModel = createViewModel()

        val success = viewModel.updateTask(activeItem)
        testScheduler.advanceUntilIdle()
        assertTrue(success)
        coVerify(exactly = 1) { calendarSync.upsertReturnDeadlineEvent(match { it.id == "3" }) }
        coVerify(exactly = 1) { updateReceiptItemUseCase.execute(match { it.calendarEventId == 888L }) }
    }

    @Test
    fun `unlockTemporaryPriceTrackingForLatestItem calls preferenceManager unlock`() = runTest {
        viewModel = createViewModel()
        viewModel.unlockTemporaryPriceTrackingForLatestItem("Headphones", 2)

        verify(exactly = 1) {
            preferenceManager.unlockTemporaryPriceTracking(
                itemId = any(),
                itemName = "Headphones",
                receiptId = any(),
                durationDays = 2
            )
        }
    }
}
