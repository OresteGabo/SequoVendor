package dev.orestegabo.sequovendor.core.auth

import kotlinx.serialization.Serializable

@Serializable
internal enum class VendorApplicationState {
    NEW,
    PENDING,
    APPROVED,
    REJECTED,
    ALREADY_PROVISIONED,
}

@Serializable
internal data class VendorApplicationStatus(
    val state: VendorApplicationState,
    val contactAvailable: Boolean,
    val applicationId: String? = null,
    val submittedAt: String? = null,
    val updatedAt: String? = null,
    val approvedMerchantId: String? = null,
    val businessName: String? = null,
    val area: String? = null,
)

@Serializable
internal data class VendorApplicationDraft(
    val displayName: String,
    val businessName: String,
    val city: String,
    val neighborhood: String,
    val landmark: String? = null,
    val acknowledged: Boolean,
)
