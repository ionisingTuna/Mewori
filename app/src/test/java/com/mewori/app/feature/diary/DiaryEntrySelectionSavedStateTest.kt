package com.mewori.app.feature.diary

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Test

class DiaryEntrySelectionSavedStateTest {

    @Test
    fun `falls back to route epochDay and page slot 0 when saved state is empty`() {
        val handle = SavedStateHandle()

        val dayFlow = DiaryEntryViewModel.restoreEpochDayFlow(handle, fallbackEpochDay = 20_500L)
        val slotFlow = DiaryEntryViewModel.restorePageSlotFlow(handle)

        assertEquals(20_500L, dayFlow.value)
        assertEquals(0, slotFlow.value)
    }

    @Test
    fun `restores previously selected day and extra page slot from saved state`() {
        val handle = SavedStateHandle(
            mapOf<String, Any>(
                DiaryEntryViewModel.KEY_SELECTED_DAY to 20_512L,
                DiaryEntryViewModel.KEY_PAGE_SLOT to 2,
            ),
        )

        val dayFlow = DiaryEntryViewModel.restoreEpochDayFlow(handle, fallbackEpochDay = 20_500L)
        val slotFlow = DiaryEntryViewModel.restorePageSlotFlow(handle)

        assertEquals(20_512L, dayFlow.value)
        assertEquals(2, slotFlow.value)
    }

    @Test
    fun `updates persist back into SavedStateHandle across recreation`() {
        val handle = SavedStateHandle()
        val dayFlow = DiaryEntryViewModel.restoreEpochDayFlow(handle, fallbackEpochDay = 20_500L)
        val slotFlow = DiaryEntryViewModel.restorePageSlotFlow(handle)

        dayFlow.value = 20_505L
        slotFlow.value = 3

        assertEquals(20_505L, handle.get<Long>(DiaryEntryViewModel.KEY_SELECTED_DAY))
        assertEquals(3, handle.get<Int>(DiaryEntryViewModel.KEY_PAGE_SLOT))
    }
}
