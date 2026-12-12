package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.fulfillment.MerchantFulfillmentApiClient
import dev.orestegabo.sequovendor.core.fulfillment.MerchantHandoffSnapshot
import dev.orestegabo.sequovendor.core.fulfillment.MerchantHandoffState
import dev.orestegabo.sequovendor.core.fulfillment.NetworkMerchantFulfillmentRepository
import dev.orestegabo.sequovendor.core.fulfillment.isMerchantHistory
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.ui.orders.currentVendorAction
import dev.orestegabo.sequovendor.ui.orders.handoffCopy
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import sequovendor.shared.generated.resources.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorHandoffTest {
    private val baseUrl = "https://handoff.sequo.test"
    private val relaySnapshot = """
        {"subOrderId":"part-1","merchantId":"merchant-1","mode":"RELAY_PICKUP","state":"READY_FOR_RIDER",
         "packageCount":3,"reference":"M92-Q4C-M45","relayName":"Relais Quartz","deliveryReference":"D32-C2R-255"}
    """.trimIndent()

    @Test
    fun readyRelayReadsTheScopedReferenceAndAssignedRelayWithoutAWrite() = runBlocking {
        val client = client(relaySnapshot)
        try {
            val result = client.getHandoff("part-1", "merchant-1")
            assertEquals(MerchantHandoffState.READY_FOR_RIDER, result.handoffState)
            assertEquals(3, result.packageCount)
            assertEquals("M92-Q4C-M45", result.reference)
            assertEquals("D32-C2R-255", result.deliveryReference)
            assertEquals("Relais Quartz", result.relayName)
            assertEquals(Res.string.order_handoff_ready_relay_detail, result.handoffCopy().detail)
        } finally {
            client.close()
        }
    }

    @Test
    fun foreignOrOlderHandoffDataDoesNotAuthorizeRelease() = runBlocking {
        for ((body, status, expected) in listOf(
            Triple(relaySnapshot.replace("merchant-1", "other-shop"), HttpStatusCode.OK, ApiFailureKind.PermissionDenied),
            Triple(relaySnapshot.replace("part-1", "other-part"), HttpStatusCode.OK, ApiFailureKind.PermissionDenied),
            Triple("{}", HttpStatusCode.NotFound, ApiFailureKind.NotFound),
        )) {
            val client = client(body, status)
            try {
                val result = NetworkMerchantFulfillmentRepository(client).getHandoff("part-1", "merchant-1")
                assertEquals(expected, assertIs<ApiResult.Failure>(result).error.kind)
            } finally {
                client.close()
            }
        }
    }

    @Test
    fun readyAndHeldInstructionsFollowTheServerStateAndMode() {
        val base = MerchantHandoffSnapshot("part-1", "merchant-1", "HOME_DELIVERY", "READY_FOR_RIDER", 2, "M92-Q4C-M45")
        assertEquals(Res.string.order_handoff_ready_rider_detail, base.handoffCopy().detail)
        assertEquals(Res.string.order_handoff_ready_grouped_detail, base.copy(mode = "SEQUO_CONSOLIDATION").handoffCopy().detail)
        assertEquals(Res.string.order_handoff_wait_packages_detail,
            base.copy(state = "WAITING_FOR_CONSOLIDATION", reasonCode = "WAITING_FOR_OTHER_PACKAGES").handoffCopy().detail)
        assertEquals(Res.string.order_handoff_cancel_review_detail,
            base.copy(state = "ON_HOLD", reasonCode = "CANCELLATION_REVIEW").handoffCopy().detail)
        assertEquals(Res.string.order_handoff_ready_customer_detail,
            base.copy(state = "READY_FOR_CUSTOMER", mode = "CUSTOMER_PICKUP").handoffCopy().detail)
        assertEquals(MerchantHandoffState.UNAVAILABLE, base.copy(state = "READY_FOR_CUSTOMER").handoffState)
        assertEquals(MerchantHandoffState.UNAVAILABLE, base.copy(mode = "OTHER_ROUTE").handoffState)
        assertEquals(MerchantHandoffState.UNAVAILABLE, base.copy(packageCount = 0).handoffState)
    }

    @Test
    fun packedOrdersHaveNoVendorCustodyWriteAndConfirmedPickupBelongsInHistory() {
        val packed = MerchantSubOrder("part-1", "M92-Q4C-M45", status = MerchantSubOrderStatus.PACKED_READY, packageCount = 1)
        assertNull(packed.currentVendorAction())
        val collected = packed.copy(fulfillmentMode = "CUSTOMER_PICKUP", deliveredAt = "2026-12-11T15:00:00Z")
        assertNull(collected.currentVendorAction())
        assertTrue(collected.isMerchantHistory())
    }

    private fun client(body: String, status: HttpStatusCode = HttpStatusCode.OK): MerchantFulfillmentApiClient =
        MerchantFulfillmentApiClient(baseUrl, createSequoVendorHttpClient(
            baseUrl = baseUrl,
            engine = MockEngine { request ->
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("/api/merchant/sub-orders/part-1/handoff", request.url.encodedPath)
                assertEquals("merchant-1", request.url.parameters["merchantId"])
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ))
}
