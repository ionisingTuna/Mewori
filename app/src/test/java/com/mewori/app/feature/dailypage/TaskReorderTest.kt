package com.mewori.app.feature.dailypage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskReorderTest {

    @Test
    fun reorderTaskIds_swapsAdjacentItemsAndRespectsBounds() {
        val ids = listOf(10L, 20L, 30L)

        assertEquals(listOf(20L, 10L, 30L), DailyPageViewModel.reorderTaskIds(ids, 20L, moveUp = true))
        assertEquals(listOf(10L, 30L, 20L), DailyPageViewModel.reorderTaskIds(ids, 20L, moveUp = false))
        assertNull(DailyPageViewModel.reorderTaskIds(ids, 10L, moveUp = true))
        assertNull(DailyPageViewModel.reorderTaskIds(ids, 30L, moveUp = false))
        assertNull(DailyPageViewModel.reorderTaskIds(ids, 99L, moveUp = true))
    }
}
