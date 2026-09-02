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
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.assertEquals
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
    private val analyticsManager = mockk<AnalyticsManager>(relaxed = true)
    private val barcodeManager = mockk<BarcodeManager>()
    private val preferenceManager = mockk<com.davidkirsch.snapreturn.data.local.PreferenceManager>(relaxed = true)

    private lateinit var viewModel: EmptyStateViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        
        every { billingRepository.isSubscribed } returns MutableStateFlow(false)
        every { getUpcomingDeadlinesUseCase.execute(any(), any(), any(), any()) } returns flowOf(emptyList())
        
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
        analyticsManager,
        barcodeManager,
        preferenceManager
    )

    @After
    fun tearDown() {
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
}
