package dev.orestegabo.sequovendor.core.auth

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
internal enum class VendorApplicationStep { ACCOUNT, SHOP, AREA, PICKUP, REVIEW }

@Serializable
internal data class VendorApplicationProgress(
    val draft: VendorApplicationDraft,
    val step: VendorApplicationStep = VendorApplicationStep.ACCOUNT,
    val paused: Boolean = false,
    val returnToReview: Boolean = false,
    val correction: VendorApplicationCorrection? = null,
)

@Serializable
internal data class VendorApplicationCorrection(
    val applicationId: String,
    val expectedUpdatedAt: String,
    val idempotencyKey: String? = null,
) {
    fun matches(other: VendorApplicationCorrection): Boolean =
        applicationId == other.applicationId && expectedUpdatedAt == other.expectedUpdatedAt

    fun wasResolvedBy(status: VendorApplicationStatus): Boolean {
        if (status.applicationId != applicationId || status.state == VendorApplicationState.NEW) return false
        val current = status.updatedAt ?: return false
        return runCatching { Instant.parse(current) > Instant.parse(expectedUpdatedAt) }.getOrDefault(false)
    }
}

internal fun VendorApplicationStatus.correctionProgress(): VendorApplicationProgress? {
    if (state != VendorApplicationState.ACTION_NEEDED || !contactAvailable ||
        applicationId.isNullOrBlank() || updatedAt.isNullOrBlank() || draft == null
    ) return null
    val first = correctionSteps().firstOrNull() ?: return null
    return VendorApplicationProgress(
        draft = draft.copy(acknowledged = false),
        step = first,
        paused = true,
        correction = VendorApplicationCorrection(applicationId, updatedAt),
    )
}

internal fun VendorApplicationStatus.correctionSteps(): List<VendorApplicationStep> =
    VendorApplicationStep.entries.filter { it != VendorApplicationStep.REVIEW && it in requestedSections }

internal fun VendorApplicationProgress.belongsTo(workflow: VendorApplicationProgress): Boolean =
    workflow.correction?.let { correction?.matches(it) == true } ?: (correction == null)
