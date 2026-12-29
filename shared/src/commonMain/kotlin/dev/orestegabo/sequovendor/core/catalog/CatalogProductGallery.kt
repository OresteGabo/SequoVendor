package dev.orestegabo.sequovendor.core.catalog

import kotlinx.serialization.Serializable

@Serializable
data class CatalogProductGallery(
    val productId: String,
    val revision: Long,
    val coverId: String? = null,
    val images: List<CatalogGalleryImage> = emptyList(),
    val approvedReferences: List<CatalogApprovedReference> = emptyList(),
    val uploadedImageId: String? = null,
)

@Serializable
data class CatalogGalleryImage(
    val id: String,
    val publicUrl: String? = null,
    val source: String,
    val moderationStatus: String,
    val cameraVerified: Boolean = false,
    val capturedAt: String? = null,
    val catalogImageId: String? = null,
    val coverEligible: Boolean = false,
    val cover: Boolean = false,
    val thumbnailUrl: String? = null,
)

@Serializable
data class CatalogApprovedReference(
    val id: String,
    val publicUrl: String,
    val source: String,
    val moderationStatus: String,
)
