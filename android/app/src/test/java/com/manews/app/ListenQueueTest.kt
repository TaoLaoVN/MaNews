package com.manews.app

import com.manews.app.listen.ListenQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ListenQueueTest {

    @Test
    fun startsAtTheOpenedArticleAndWalksDownTheList() {
        val queue = ListenQueue.of("b", listOf("a", "b", "c", "b"))
        assertEquals("b", queue.current)
        assertEquals("c", queue.next().current)
        assertFalse(queue.next().hasNext)
        assertEquals(queue.next(), queue.next().next())
        assertEquals("a", queue.previous().current)
        assertFalse(queue.previous().hasPrevious)
    }

    @Test
    fun anArticleOutsideTheListIsReadFirstThenTheList() {
        val queue = ListenQueue.of("x", listOf("a", "b"))
        assertEquals("x", queue.current)
        assertEquals("a", queue.next().current)
        assertFalse(ListenQueue.of("x", emptyList()).hasNext)
    }
}
