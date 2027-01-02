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
    val documentReview: VendorApplicationDocumentReview? = null,
)

@Serializable
internal enum class VendorApplicationDocumentKind { IDENTITY_PHOTO, BUSINESS_REGISTRATION, PICKUP_SITE_PROOF, UNKNOWN }

@Serializable
internal enum class VendorApplicationDocumentState { MISSING, RECEIVED, REPLACEMENT_REQUESTED, UNKNOWN }

@Serializable
internal data class VendorApplicationDocumentReview(
    val required: Boolean,
    val documents: List<VendorApplicationDocument> = emptyList(),
)

@Serializable
internal data class VendorApplicationDocument(
    val kind: VendorApplicationDocumentKind = VendorApplicationDocumentKind.UNKNOWN,
    val state: VendorApplicationDocumentState = VendorApplicationDocumentState.UNKNOWN,
    val revision: String = "",
    val replacementReason: String? = null,
) {
    val acceptsPhoto: Boolean
        get() = kind != VendorApplicationDocumentKind.UNKNOWN && revision.isNotBlank() &&
            (state == VendorApplicationDocumentState.MISSING || state == VendorApplicationDocumentState.REPLACEMENT_REQUESTED)
}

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
    val firstName: String? = null,
    val lastName: String? = null,
) {
    val structuredDisplayName: String?
        get() {
            val given = firstName?.trim()?.takeIf(String::isNotEmpty) ?: return null
            val family = lastName?.trim()?.takeIf(String::isNotEmpty) ?: return null
            return "$given $family"
        }

    fun withNormalizedName(): VendorApplicationDraft {
        val fullName = structuredDisplayName ?: return this
        return copy(firstName = firstName?.trim(), lastName = lastName?.trim(), displayName = fullName)
    }
}

internal const val VendorApplicationNameMaxLength = 160
