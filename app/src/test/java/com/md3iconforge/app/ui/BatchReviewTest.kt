package com.md3iconforge.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchReviewTest {
    private data class Preview(val name: String, val selected: Boolean = true)

    @Test fun allFailedCanBeRetriedInOriginalOrder() {
        val batch = BatchReview<Preview>(emptyList(), listOf("a", "b"), retrying = false)
        batch.record("b", null)
        batch.record("a", null)
        assertTrue(batch.previews.isEmpty())
        assertEquals(listOf("a", "b"), batch.failedPackages)
        val retry = BatchReview(batch.previews, batch.failedPackages, retrying = true)
        retry.record("b", Preview("b"))
        retry.record("a", Preview("a"))
        assertEquals(listOf("a", "b"), retry.previews.map { it.name })
        assertTrue(retry.failedPackages.isEmpty())
    }

    @Test fun repeatedRetriesKeepOriginalSelectionAndOnlyRetryFailures() {
        val kept = Preview("a", selected = false)
        val retry = BatchReview(listOf(kept), listOf("b", "c"), retrying = true)
        retry.record("c", Preview("c"))
        retry.record("b", null)
        assertEquals(1, retry.successCount)
        assertEquals(listOf("b"), retry.failedPackages)
        val next = BatchReview(retry.previews, retry.failedPackages, retrying = true)
        next.record("b", Preview("b"))
        assertSame(kept, next.previews.first())
        assertEquals(listOf(kept, Preview("c"), Preview("b")), next.previews)
        assertTrue(next.failedPackages.isEmpty())
    }

    @Test fun cancelledRetryRetainsUnfinishedTargetsAndAllPreviews() {
        val retry = BatchReview(listOf(Preview("a")), listOf("b", "c", "d"), retrying = true)
        retry.record("b", null)
        retry.record("d", Preview("d"))
        assertEquals(listOf("b", "c"), retry.failedPackages)
        assertEquals(listOf(Preview("a"), Preview("d")), retry.previews)
    }

    @Test fun cancellingFirstRunDoesNotCountUnstartedItemsAsFailures() {
        val batch = BatchReview<Preview>(emptyList(), listOf("a", "b", "c"), retrying = false)
        batch.record("a", Preview("a"))
        batch.record("b", null)
        assertEquals(listOf("b"), batch.failedPackages)
        assertEquals(listOf(Preview("a")), batch.previews)
    }
}
