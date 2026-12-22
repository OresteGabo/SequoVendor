package dev.orestegabo.sequovendor.feature.auth

import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft

internal data class VendorPickupAddress(
    val city: String? = null,
    val neighborhood: String? = null,
    val streetAddress: String? = null,
) {
    fun summary(): String = listOfNotNull(streetAddress, neighborhood, city)
        .map(String::trim)
        .filter(String::isNotBlank)
        .distinctBy(String::lowercase)
        .joinToString(", ")
}

/** Keep input typed during the request and any pickup directions the seller already supplied. */
internal fun VendorApplicationDraft.withPickupEstimate(
    pin: VendorPickupPin,
    address: VendorPickupAddress?,
    beforeLookup: VendorApplicationDraft,
    fillArea: Boolean,
): VendorApplicationDraft {
    if (!pin.valid || latitude != beforeLookup.latitude || longitude != beforeLookup.longitude) return this
    val cityEstimate = address?.city.cleanedAddressPart(128)
    val districtEstimate = address?.neighborhood.cleanedAddressPart(128)
    val streetEstimate = address?.streetAddress.cleanedAddressPart(500)
    return copy(
        city = cityEstimate?.takeIf { fillArea && city == beforeLookup.city } ?: city,
        neighborhood = districtEstimate?.takeIf { fillArea && neighborhood == beforeLookup.neighborhood } ?: neighborhood,
        landmark = streetEstimate?.takeIf { landmark.isNullOrBlank() && landmark == beforeLookup.landmark } ?: landmark,
        latitude = pin.latitude,
        longitude = pin.longitude,
    )
}

private fun String?.cleanedAddressPart(maxLength: Int): String? =
    this?.trim()?.take(maxLength)?.takeIf(String::isNotBlank)
