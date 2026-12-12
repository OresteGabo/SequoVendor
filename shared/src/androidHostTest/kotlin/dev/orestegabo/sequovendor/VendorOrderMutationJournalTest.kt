package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAction
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAttempt
import dev.orestegabo.sequovendor.core.fulfillment.PendingVendorOrderMutation
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderAction
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderMutationJournal
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseAttempt
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingAttempt
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class VendorOrderMutationJournalTest {
    private val storage = InMemoryVendorCatalogDraftStore()
    private val scope = VendorCatalogDraftScope("fixture", "staff-1", "shop-1", purpose = "order-mutations")
    private val cancellation = PendingVendorOrderMutation.Cancellation(
        MerchantCancellationAttempt("part-cancel", scope.merchantId, scope.accountId, MerchantCancellationAction.CANCEL, "Cannot prepare"),
    )
    private val response = PendingVendorOrderMutation.Response(
        VendorOrderResponseAttempt("part-response", scope.merchantId, "ORDER-PART-1", VendorOrderAction.Reject, "Sold out"),
    )
    private val packing = PendingVendorOrderMutation.Packing(
        VendorPackingAttempt("part-packing", scope.merchantId, "ORDER-PART-2", VendorOrderAction.MarkPacked, 3),
    )

    @Test
    fun relaunchKeepsOriginalCommandAndSeparatesWorkspacesAndCatalog() = runBlocking {
        val catalogScope = scope.copy(purpose = "catalog")
        storage.write(catalogScope, "existing draft")
        val beforeRelaunch = VendorOrderMutationJournal(storage, scope)
        val pending = listOf(cancellation, response, packing)
        pending.forEach { assertIs<ApiResult.Success<Unit>>(beforeRelaunch.record(it)) }

        val reopened = VendorOrderMutationJournal(storage, scope)
        assertEquals(pending, assertIs<ApiResult.Success<List<PendingVendorOrderMutation>>>(reopened.load()).value)
        assertEquals("existing draft", storage.read(catalogScope))
        listOf(scope.copy(accountId = "staff-2"), scope.copy(merchantId = "shop-2"), scope.copy(environment = "other")).forEach {
            assertEquals(ApiResult.Success(emptyList()), VendorOrderMutationJournal(storage, it).load())
        }
        assertEquals(
            ApiFailureKind.PermissionDenied,
            assertIs<ApiResult.Failure>(VendorOrderMutationJournal(storage, scope.copy(accountId = "staff-2")).record(cancellation)).error.kind,
        )
    }

    @Test
    fun differentAttemptsForTheSamePartCannotOverwriteThePendingCommand() = runBlocking {
        val firstJournal = VendorOrderMutationJournal(storage, scope)
        val reopened = VendorOrderMutationJournal(storage, scope)
        val differentKey = cancellation.copy(attempt = cancellation.attempt.copy(idempotencyKey = "another-key"))
        val firstWrite = async(Dispatchers.Default) { firstJournal.record(cancellation) }
        val secondWrite = async(Dispatchers.Default) { reopened.record(differentKey) }
        val results = listOf(cancellation to firstWrite.await(), differentKey to secondWrite.await())
        val winner = results.single { it.second is ApiResult.Success }.first
        val (other, conflict) = results.single { it.second is ApiResult.Failure }
        assertEquals(409, assertIs<ApiResult.Failure>(conflict).error.statusCode)

        assertEquals(ApiResult.Success(Unit), reopened.clear(other))
        assertEquals(ApiResult.Success(listOf(winner)), reopened.load())
        assertEquals(ApiResult.Success(Unit), reopened.record(winner))
        assertEquals(ApiResult.Success(Unit), reopened.clear(winner))
        assertNull(storage.read(scope))
    }

    @Test
    fun failedLocalCommitLeavesEarlierPendingWorkAvailable() = runBlocking {
        val journal = VendorOrderMutationJournal(storage, scope)
        assertIs<ApiResult.Success<Unit>>(journal.record(response))
        val unavailable = object : VendorCatalogDraftStore by storage {
            override suspend fun write(scope: VendorCatalogDraftScope, payload: String?) {
                error("Fixture write failed")
            }
        }
        val result = VendorOrderMutationJournal(unavailable, scope).record(packing)
        assertEquals(ApiFailureKind.LocalStorageUnavailable, assertIs<ApiResult.Failure>(result).error.kind)
        assertEquals(ApiResult.Success(listOf(response)), journal.load())
    }
}
