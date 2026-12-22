package dev.orestegabo.sequovendor.ui.moderation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadiness
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.core.moderation.VendorModerationCase
import dev.orestegabo.sequovendor.core.moderation.VendorModerationClient
import dev.orestegabo.sequovendor.core.moderation.VendorModerationReply
import dev.orestegabo.sequovendor.core.moderation.VendorModerationSnapshot
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal const val ModerationReplyLimit = 1000
internal const val ModerationSuspendedStatus = "MODERATION_SUSPENDED"

internal fun StoreAvailabilityState.showModerationSuspension(): StoreAvailabilityState =
    copy(openStatus = ModerationSuspendedStatus, canAcceptOrders = false)

internal fun FirstShopReadiness.showModerationSuspension(): FirstShopReadiness =
    copy(
        storeStatus = ModerationSuspendedStatus,
        canAcceptOrders = false,
        storefrontVisible = false,
        storefront = null,
        products = products.map { it.copy(canActivate = false, orderable = false) },
    )

internal class VendorModerationState(private val client: VendorModerationClient) {
    var snapshot by mutableStateOf<VendorModerationSnapshot?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadFailure by mutableStateOf<ApiFailure?>(null)
        private set
    var sendingCase by mutableStateOf<String?>(null)
        private set

    val drafts = mutableStateMapOf<String, String>()
    val replyFailures = mutableStateMapOf<String, ApiFailure>()
    val sentCases = mutableStateMapOf<String, Boolean>()

    private val pendingReplies = mutableMapOf<String, VendorModerationReply>()
    private val mutex = Mutex()

    suspend fun refresh() {
        if (loading) return
        loading = true
        try {
            mutex.withLock { load() }
        } finally {
            loading = false
        }
    }

    private suspend fun load() {
        when (val result = client.load()) {
            is ApiResult.Success -> {
                snapshot = result.value
                loadFailure = null
                for (case in result.value.cases) {
                    val pending = pendingReplies[case.id] ?: continue
                    val lastEntry = case.entries.lastOrNull() ?: continue
                    if (case.version == pending.expectedVersion + 1 &&
                        lastEntry.kind == "VENDOR_REPLY" && lastEntry.message == pending.message
                    ) {
                        pendingReplies.remove(case.id)
                        if (drafts[case.id]?.trim() == pending.message) drafts.remove(case.id)
                        replyFailures.remove(case.id)
                        sentCases[case.id] = true
                    }
                }
            }
            is ApiResult.Failure -> {
                loadFailure = result.error
                if (result.error.statusCode == 403) {
                    snapshot = null
                    drafts.clear()
                    replyFailures.clear()
                    sentCases.clear()
                    pendingReplies.clear()
                }
            }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    suspend fun reply(case: VendorModerationCase) {
        val message = drafts[case.id]?.trim().orEmpty()
        if (!case.canReply || message.isBlank() || message.length > ModerationReplyLimit || sendingCase != null) return

        sendingCase = case.id
        replyFailures.remove(case.id)
        try {
            mutex.withLock {
                // Retry a lost response with the same request ID for this version and draft.
                val previous = pendingReplies[case.id]
                val request = previous?.takeIf { it.message == message && it.expectedVersion == case.version }
                    ?: VendorModerationReply(message, case.version, Uuid.random().toString())
                pendingReplies[case.id] = request
                when (val result = client.reply(case.id, request)) {
                    is ApiResult.Success -> {
                        pendingReplies.remove(case.id)
                        drafts.remove(case.id)
                        sentCases[case.id] = true
                        snapshot = snapshot?.let { current ->
                            current.copy(cases = current.cases.map {
                                if (it.id == case.id) result.value else it
                            })
                        }
                    }
                    is ApiResult.Failure -> {
                        replyFailures[case.id] = result.error
                        if (result.error.statusCode == 409) {
                            pendingReplies.remove(case.id)
                            load()
                        }
                    }
                }
            }
        } finally {
            sendingCase = null
        }
    }
}
