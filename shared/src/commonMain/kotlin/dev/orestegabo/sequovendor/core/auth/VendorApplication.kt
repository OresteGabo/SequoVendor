package dev.orestegabo.sequovendor.core.auth

import kotlinx.serialization.Serializable

@Serializable
internal enum class VendorApplicationState {
    NEW,
    PENDING,
    ACTION_NEEDED,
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
    val accountEmail: String? = null,
    val accountPhone: String? = null,
    val requestedSections: List<VendorApplicationStep> = emptyList(),
    val applicantMessage: String? = null,
    val draft: VendorApplicationDraft? = null,
    val history: List<VendorApplicationHistoryEntry> = emptyList(),
)

@Serializable
internal enum class VendorApplicationHistoryEvent { SUBMITTED, CHANGES_REQUESTED, RESUBMITTED, APPROVED, REJECTED }

@Serializable
internal data class VendorApplicationHistoryEntry(
    val type: VendorApplicationHistoryEvent,
    val occurredAt: String,
    val message: String? = null,
    val sections: List<VendorApplicationStep>? = null,
)

@Serializable
internal data class VendorApplicationDraft(
    val displayName: String = "",
    val businessName: String = "",
    val city: String = "",
    val neighborhood: String = "",
    val landmark: String? = null,
    val acknowledged: Boolean = false,
    val shopRole: String? = null,
    val categories: List<String> = emptyList(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val applicationVersion: Int? = null,
)
