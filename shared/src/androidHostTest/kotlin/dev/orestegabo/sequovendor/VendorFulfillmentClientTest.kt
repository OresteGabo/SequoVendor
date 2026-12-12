package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.fulfillment.MerchantFulfillmentApiClient
import dev.orestegabo.sequovendor.core.fulfillment.NetworkMerchantFulfillmentRepository
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.VendorPaidOrderOption
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class VendorFulfillmentClientTest {
    private val baseUrl = "https://fulfillment.sequo.test"
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val snapshot = """
        {"id":"sub-1","publicReference":"MAB-CDE-FJZ","orderReference":"C12-345-6E6","subOrderCode":"SQ-1:merchant-1","orderId":"SQ-1","merchantId":"merchant-1",
         "status":"PREPARING","itemSubtotalCfa":6000,"commissionRateBps":1500,"commissionCfa":900,
         "merchantNetCfa":5100,"packageCount":0,"preparingAt":"2026-11-07T10:00:00Z",
         "packingDueAt":"2026-11-09T09:00:00Z","updatedAt":"2026-11-07T10:00:00Z",
         "lines":[{"id":"line-1","productId":"rice","productName":"Rice plate","quantity":3,
                   "unitPriceCfa":2000,"lineTotalCfa":6000,"optionLabel":"Plantain"}]}
    """.trimIndent()

    @Test
    fun authenticatedQueueDecodesServerQuantitiesOptionsAndPreparationTarget() = runBlocking<Unit> {
        val client = MerchantFulfillmentApiClient(baseUrl, createSequoVendorHttpClient(
            baseUrl = baseUrl,
            accessTokenProvider = { "merchant-fixture" },
            engine = MockEngine { request ->
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("/api/merchant/sub-orders", request.url.encodedPath)
                assertEquals("merchant-1", request.url.parameters["merchantId"])
                assertEquals("Bearer merchant-fixture", request.headers[HttpHeaders.Authorization])
                respond("[$snapshot]", HttpStatusCode.OK, jsonHeaders)
            },
        ))
        try {
            val order = client.listSubOrders("merchant-1").single()
            assertEquals(MerchantSubOrderStatus.PREPARING, order.status)
            assertEquals("MAB-CDE-FJZ", order.displayReference)
            assertEquals("C12-345-6E6", order.displayOrderReference)
            assertEquals("sub-1", order.id)
            assertEquals("SQ-1:merchant-1", order.subOrderCode)
            assertEquals("SQ-legacy:merchant", MerchantSubOrder("legacy", "SQ-legacy:merchant").displayReference)
            assertEquals("2026-11-09T09:00:00Z", order.packingDueAt)
            assertEquals(3, order.lines.single().quantity)
            assertEquals("Plantain", order.lines.single().optionLabel)
            assertNull(order.lines.single().preparationNote)
            assertNull(order.fulfillmentMode)
            assertNull(order.lines.single().measurementUnit)
            assertEquals(emptyList(), order.lines.single().selectedOptions)
        } finally {
            client.close()
        }
    }

    @Test
    fun scopedPaidDetailReadsPreparationNoteBesideTheOrderedChoices() = runBlocking<Unit> {
        val paidSnapshot = snapshot.replace(
            "\"optionLabel\":\"Plantain\"",
            "\"optionLabel\":\"Sauce douce, Œuf\",\"preparationNote\":\"Sans oignons\"",
        )
        val client = MerchantFulfillmentApiClient(baseUrl, createSequoVendorHttpClient(
            baseUrl = baseUrl,
            engine = MockEngine { request ->
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("/api/merchant/sub-orders/sub-1", request.url.encodedPath)
                assertEquals("merchant-1", request.url.parameters["merchantId"])
                respond(paidSnapshot, HttpStatusCode.OK, jsonHeaders)
            },
        ))
        try {
            val line = client.getSubOrder("sub-1", "merchant-1").lines.single()
            assertEquals(3, line.quantity)
            assertEquals("Sauce douce, Œuf", line.optionLabel)
            assertEquals("Sans oignons", line.preparationNote)
        } finally {
            client.close()
        }
    }

    @Test
    fun merchantHistoryIsExplicitAndCarriesThePaidPackingSnapshot() = runBlocking<Unit> {
        val closed = snapshot.replace(
            "\"status\":\"PREPARING\"",
            "\"status\":\"HANDED_TO_COURIER\",\"fulfillmentMode\":\"SEQUO_CONSOLIDATION\"",
        ).replace(
            "\"optionLabel\":\"Plantain\"",
            """
                "productReference":"PRD-123","measurementAmount":"0.5","measurementUnit":"KG",
                "selectedOptions":[{"type":"PREPARATION","groupLabel":"Accompagnement","choiceLabel":"Plantain"}],
                "preparationNote":"Sans oignons"
            """.trimIndent(),
        )
        val client = MerchantFulfillmentApiClient(baseUrl, createSequoVendorHttpClient(
            baseUrl = baseUrl,
            engine = MockEngine { request ->
                assertEquals("/api/merchant/sub-orders", request.url.encodedPath)
                assertEquals("merchant-1", request.url.parameters["merchantId"])
                assertNull(request.url.parameters["status"])
                when (request.url.parameters["history"]) {
                    null -> respond("[$snapshot]", HttpStatusCode.OK, jsonHeaders)
                    "true" -> respond("[$closed]", HttpStatusCode.OK, jsonHeaders)
                    else -> error("Unexpected history parameter")
                }
            },
        ))
        try {
            val repository = NetworkMerchantFulfillmentRepository(client)
            val live = assertIs<ApiResult.Success<List<MerchantSubOrder>>>(repository.listSubOrders("merchant-1")).value.single()
            val history = assertIs<ApiResult.Success<List<MerchantSubOrder>>>(
                repository.listSubOrders("merchant-1", history = true),
            ).value.single()
            assertEquals(MerchantSubOrderStatus.PREPARING, live.status)
            assertEquals(MerchantSubOrderStatus.HANDED_TO_COURIER, history.status)
            assertEquals("SEQUO_CONSOLIDATION", history.fulfillmentMode)
            val line = history.lines.single()
            assertEquals("PRD-123", line.productReference)
            assertEquals("0.5", line.measurementAmount)
            assertEquals("KG", line.measurementUnit)
            assertEquals(3, line.quantity)
            assertEquals(6000, line.lineTotalCfa)
            assertEquals(listOf(VendorPaidOrderOption("PREPARATION", "Accompagnement", "Plantain")), line.selectedOptions)
            assertEquals("Sans oignons", line.preparationNote)
        } finally {
            client.close()
        }
    }

    @Test
    fun queueUsesConfirmedPaidAmountsAndDeadlinesAndDropsExplicitUnverifiedParents() = runBlocking<Unit> {
        val paid = orderSnapshot("sub-1", "SQ-1", "Validated").replace(
            "\"status\":\"PREPARING\"",
            "\"status\":\"MERCHANT_PENDING\",\"alertUntilAt\":\"2026-11-07T10:01:00Z\"," +
                "\"responseDeadlineAt\":\"2026-11-07T10:15:00Z\",\"responseState\":\"PENDING\"," +
                "\"serverNow\":\"2026-11-07T10:00:10Z\"",
        )
        val unverified = listOf("Pending", "Failed", "Cancelled", "Expired").mapIndexed { index, status ->
            orderSnapshot("unpaid-$index", "unpaid-parent-$index", status)
        }
        val legacy = orderSnapshot("legacy", "legacy-parent").replace(
            "\"status\":\"PREPARING\"", "\"status\":\"PREPARING\",\"responseState\":null",
        )
        val client = MerchantFulfillmentApiClient(baseUrl, createSequoVendorHttpClient(
            baseUrl = baseUrl,
            engine = MockEngine {
                respond((listOf(paid) + unverified + legacy).joinToString(prefix = "[", postfix = "]"), HttpStatusCode.OK, jsonHeaders)
            },
        ))
        try {
            val orders = assertIs<ApiResult.Success<List<MerchantSubOrder>>>(
                NetworkMerchantFulfillmentRepository(client).listSubOrders("merchant-1"),
            ).value
            assertEquals(listOf("sub-1", "legacy"), orders.map { it.id })
            assertEquals("LEGACY_UNTIMED", orders.last().responseState)
            val current = orders.first()
            assertEquals("MAB-CDE-FJZ", current.displayReference)
            assertEquals("C12-345-6E6", current.displayOrderReference)
            assertEquals(6000, current.itemSubtotalCfa)
            assertEquals(900, current.commissionCfa)
            assertEquals(5100, current.merchantNetCfa)
            assertEquals(2000, current.lines.single().unitPriceCfa)
            assertEquals(6000, current.lines.single().lineTotalCfa)
            assertEquals("2026-11-07T10:01:00Z", current.alertUntilAt)
            assertEquals("2026-11-07T10:15:00Z", current.responseDeadlineAt)
            assertEquals("2026-11-07T10:00:10Z", current.serverNow)
        } finally {
            client.close()
        }
    }

    @Test
    fun duplicatedParentAndMixedShopQueueResponsesFailClosed() = runBlocking<Unit> {
        val own = orderSnapshot("sub-1", "SQ-1", "Validated")
        val duplicateParent = orderSnapshot("same-parent-again", "SQ-1", "Validated")
        val foreign = orderSnapshot("foreign-part", "SQ-1", "Validated")
            .replace("\"merchantId\":\"merchant-1\"", "\"merchantId\":\"merchant-2\"")
        var responses = 0
        val client = MerchantFulfillmentApiClient(baseUrl, createSequoVendorHttpClient(
            baseUrl = baseUrl,
            engine = MockEngine {
                val extra = when (++responses) {
                    1 -> duplicateParent
                    2 -> own
                    else -> foreign
                }
                respond("[$own,$extra]", HttpStatusCode.OK, jsonHeaders)
            },
        ))
        try {
            val repository = NetworkMerchantFulfillmentRepository(client)
            repeat(2) {
                val failure = assertIs<ApiResult.Failure>(repository.listSubOrders("merchant-1"))
                assertEquals(ApiFailureKind.Unexpected, failure.error.kind)
            }
            val failure = assertIs<ApiResult.Failure>(repository.listSubOrders("merchant-1"))
            assertEquals(ApiFailureKind.PermissionDenied, failure.error.kind)
        } finally {
            client.close()
        }
    }

    @Test
    fun detailRejectsUnpaidOrForeignSnapshotsAndSlaRemainsBoundToTheRequestedPart() = runBlocking<Unit> {
        var calls = 0
        val client = MerchantFulfillmentApiClient(baseUrl, createSequoVendorHttpClient(
            baseUrl = baseUrl,
            engine = MockEngine { request ->
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("merchant-1", request.url.parameters["merchantId"])
                when (++calls) {
                    1 -> {
                        assertEquals("/api/merchant/sub-orders/sub-1", request.url.encodedPath)
                        respond(orderSnapshot("sub-1", "SQ-1", "Pending"), HttpStatusCode.OK, jsonHeaders)
                    }
                    2 -> respond(snapshot.replace("\"merchantId\":\"merchant-1\"", "\"merchantId\":\"merchant-2\""),
                        HttpStatusCode.OK, jsonHeaders)
                    3 -> {
                        assertEquals("/api/merchant/sub-orders/sub-1/sla", request.url.encodedPath)
                        respond("""{"subOrderId":"foreign-part","status":"MERCHANT_PENDING","overdue":false}""",
                            HttpStatusCode.OK, jsonHeaders)
                    }
                    else -> {
                        assertEquals("/api/merchant/sub-orders/sub%2Fnot-a-separate-route", request.url.encodedPath)
                        respond("", HttpStatusCode.NotFound)
                    }
                }
            },
        ))
        try {
            val repository = NetworkMerchantFulfillmentRepository(client)
            assertEquals(ApiFailureKind.NotFound,
                assertIs<ApiResult.Failure>(repository.getSubOrder("sub-1", "merchant-1")).error.kind)
            assertEquals(ApiFailureKind.PermissionDenied,
                assertIs<ApiResult.Failure>(repository.getSubOrder("sub-1", "merchant-1")).error.kind)
            assertEquals(ApiFailureKind.Unexpected,
                assertIs<ApiResult.Failure>(repository.getSla("sub-1", "merchant-1")).error.kind)
            assertEquals(ApiFailureKind.NotFound,
                assertIs<ApiResult.Failure>(repository.getSubOrder("sub/not-a-separate-route", "merchant-1")).error.kind)
        } finally {
            client.close()
        }
    }

    @Test
    fun readyRequestCarriesAuthorizedMerchantAndPackageCountAndPreservesErrors() = runBlocking<Unit> {
        var calls = 0
        val client = MerchantFulfillmentApiClient(baseUrl, createSequoVendorHttpClient(
            baseUrl = baseUrl,
            accessTokenProvider = { "merchant-fixture" },
            engine = MockEngine { request ->
                assertEquals(HttpMethod.Post, request.method)
                assertEquals("/api/merchant/sub-orders/sub-1/mark-packed", request.url.encodedPath)
                assertEquals(
                    Json.parseToJsonElement("""{"merchantId":"merchant-1","packageCount":2}"""),
                    Json.parseToJsonElement((request.body as TextContent).text),
                )
                calls++
                if (calls == 1) {
                    respond(snapshot.replace("PREPARING", "PACKED_READY").replace("\"packageCount\":0", "\"packageCount\":2"),
                        HttpStatusCode.OK, jsonHeaders)
                } else {
                    respond("""{"code":"merchant_scope_mismatch","message":"Merchant access denied."}""", HttpStatusCode.Forbidden, jsonHeaders)
                }
            },
        ))
        try {
            val repository = NetworkMerchantFulfillmentRepository(client)
            val saved = assertIs<ApiResult.Success<MerchantSubOrder>>(repository.markPacked("sub-1", "merchant-1", 2))
            assertEquals(MerchantSubOrderStatus.PACKED_READY,
                saved.value.status)
            assertIs<ApiResult.Failure>(repository.markPacked("sub-1", "merchant-1", 2))
        } finally {
            client.close()
        }
    }

    private fun orderSnapshot(id: String, orderId: String, paymentStatus: String? = null): String = snapshot
        .replace("\"id\":\"sub-1\"", "\"id\":\"$id\"")
        .replace("\"orderId\":\"SQ-1\"", "\"orderId\":\"$orderId\"")
        .let { result ->
            if (paymentStatus == null) result else result.replace(
                "\"merchantId\":\"merchant-1\"", "\"merchantId\":\"merchant-1\",\"orderPaymentStatus\":\"$paymentStatus\"",
            )
        }
}
