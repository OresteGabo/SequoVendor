package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodedPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal data class VendorPickupPin(val latitude: Double, val longitude: Double) {
    val valid: Boolean
        get() = latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0

    fun previewUrl() =
        "https://www.openstreetmap.org/?mlat=$latitude&mlon=$longitude#map=17/$latitude/$longitude"
}

/** Accept an explicitly shared point. Never resolve a redirect or interpret a map viewport as a pin. */
internal fun parseVendorPickupPin(link: String): VendorPickupPin? {
    val url = runCatching { Url(link.trim()) }.getOrNull() ?: return null
    if (url.protocol != URLProtocol.HTTPS) return null
    val coordinates = when (url.host.lowercase()) {
        "maps.apple.com" -> url.parameters["coordinate"] ?: url.parameters["ll"]
        "openstreetmap.org", "www.openstreetmap.org" -> {
            val latitude = url.parameters["mlat"] ?: return null
            val longitude = url.parameters["mlon"] ?: return null
            "$latitude,$longitude"
        }
        "maps.google.com" -> url.parameters["q"] ?: url.parameters["query"]
        "google.com", "www.google.com" -> {
            if (url.encodedPath != "/maps" && !url.encodedPath.startsWith("/maps/")) return null
            url.parameters["q"] ?: url.parameters["query"]
        }
        else -> null
    } ?: return null
    val parts = coordinates.split(',')
    if (parts.size != 2) return null
    val latitude = parts[0].trim().toDoubleOrNull() ?: return null
    val longitude = parts[1].trim().toDoubleOrNull() ?: return null
    return VendorPickupPin(latitude, longitude).takeIf { it.valid }
}

@Composable
internal expect fun rememberCurrentVendorPickupPin(): suspend () -> VendorPickupPin?

@Composable
internal expect fun rememberVendorPickupAddressLookup(): suspend (VendorPickupPin) -> VendorPickupAddress?

@Composable
internal fun VendorApplicationCurrentLocation(
    draft: VendorApplicationDraft,
    enabled: Boolean,
    onDraftChange: (VendorApplicationDraft) -> Unit,
    modifier: Modifier = Modifier,
    fillArea: Boolean = true,
    onLocatingChange: (Boolean) -> Unit = {},
) {
    var locating by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<StringResource?>(null) }
    var estimate by remember { mutableStateOf<String?>(null) }
    val locate = rememberCurrentVendorPickupPin()
    val lookup = rememberVendorPickupAddressLookup()
    val currentDraft by rememberUpdatedState(draft)
    val updateDraft by rememberUpdatedState(onDraftChange)
    val stillEnabled by rememberUpdatedState(enabled)
    val setLocating by rememberUpdatedState(onLocatingChange)
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            enabled = enabled && !locating,
            modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight),
            shape = SequoDesign.ControlShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ),
            onClick = {
                if (locating) return@Button
                val beforeLookup = currentDraft
                focusManager.clearFocus()
                locating = true
                setLocating(true)
                notice = null
                estimate = null
                scope.launch {
                    try {
                        val pin = locate()?.takeIf { it.valid }
                        if (pin == null) {
                            notice = Res.string.vendor_application_location_unavailable
                            return@launch
                        }
                        val address = try {
                            lookup(pin)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                        if (!stillEnabled) return@launch
                        val latest = currentDraft
                        if (latest.latitude != beforeLookup.latitude || latest.longitude != beforeLookup.longitude) return@launch
                        val updated = latest.withPickupEstimate(pin, address, beforeLookup, fillArea)
                        updateDraft(updated)
                        estimate = address?.summary()?.takeIf(String::isNotBlank)
                        notice = when {
                            estimate == null -> Res.string.vendor_application_location_no_address
                            fillArea && (address?.city.isNullOrBlank() || address?.neighborhood.isNullOrBlank()) ->
                                Res.string.vendor_application_location_partial
                            else -> Res.string.vendor_application_location_estimated
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        notice = Res.string.vendor_application_location_unavailable
                    } finally {
                        locating = false
                        setLocating(false)
                    }
                }
            },
        ) {
            if (locating) {
                CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.Place, contentDescription = null, modifier = Modifier.size(19.dp))
            }
            Text(
                appText(if (locating) Res.string.vendor_application_location_finding else Res.string.vendor_application_location_use),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        val displayNotice = notice ?: if (fillArea && !locating && draft.pickupPin() != null) {
            Res.string.vendor_application_pin_attached
        } else null
        if (displayNotice != null) {
            Column(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                estimate?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                Text(appText(displayNotice), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

private fun VendorApplicationDraft.pickupPin(): VendorPickupPin? =
    if (latitude != null && longitude != null) VendorPickupPin(latitude, longitude).takeIf { it.valid } else null

@Composable
internal fun VendorApplicationLocationField(
    draft: VendorApplicationDraft,
    enabled: Boolean,
    onDraftChange: (VendorApplicationDraft) -> Unit,
) {
    val pin = draft.pickupPin()
    var editing by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    var linkInvalid by remember { mutableStateOf(false) }
    var previewFailed by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val canEdit = enabled && !locating

    fun closeEditor() {
        focusManager.clearFocus()
        editing = false
        link = ""
        linkInvalid = false
        previewFailed = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            onClick = {
                if (editing) closeEditor()
                else editing = true
            },
            enabled = canEdit,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colors.surface,
            border = BorderStroke(1.dp, if (editing) colors.primary else colors.outlineVariant),
            shadowElevation = if (editing) 0.dp else 1.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (pin == null) Icons.Outlined.Place else Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(21.dp),
                    tint = colors.primary,
                )
                Text(
                    appText(if (pin == null) Res.string.vendor_application_map_pin_add else Res.string.vendor_application_map_pin_attached),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Icon(
                    when {
                        editing -> Icons.Filled.ExpandLess
                        pin != null -> Icons.Filled.ExpandMore
                        else -> Icons.Filled.Add
                    },
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        if (editing) {
            if (pin != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        enabled = canEdit,
                        onClick = { previewFailed = runCatching { uriHandler.openUri(pin.previewUrl()) }.isFailure },
                    ) { Text(appText(Res.string.vendor_application_map_pin_view)) }
                    TextButton(
                        enabled = canEdit,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                        onClick = {
                            onDraftChange(draft.copy(latitude = null, longitude = null))
                            closeEditor()
                        },
                    ) { Text(appText(Res.string.vendor_application_map_pin_remove)) }
                }
            }
            if (previewFailed) VendorInlineError(appText(Res.string.vendor_application_map_pin_preview_failed))
            Text(
                appText(Res.string.vendor_application_map_pin_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            VendorTextField(
                value = link,
                onValueChange = {
                    link = it.take(2048)
                    linkInvalid = false
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = canEdit,
                singleLine = true,
                isError = linkInvalid,
                label = { Text(appText(Res.string.vendor_application_map_pin_link)) },
                supportingText = if (linkInvalid) ({
                    Text(appText(Res.string.vendor_application_map_pin_invalid))
                }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    enabled = canEdit && link.isNotBlank(),
                    onClick = {
                        val pasted = parseVendorPickupPin(link)
                        if (pasted == null) {
                            linkInvalid = true
                        } else {
                            onDraftChange(draft.copy(latitude = pasted.latitude, longitude = pasted.longitude))
                            closeEditor()
                        }
                    },
                ) { Text(appText(Res.string.vendor_application_map_pin_attach)) }
                TextButton(enabled = canEdit, onClick = ::closeEditor) {
                    Text(appText(Res.string.vendor_application_map_pin_done))
                }
            }
            VendorApplicationCurrentLocation(
                draft = draft,
                enabled = enabled,
                onDraftChange = onDraftChange,
                fillArea = false,
                onLocatingChange = { locating = it },
            )
        }
    }
}
