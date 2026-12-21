package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodedPath
import kotlinx.coroutines.launch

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
internal fun VendorApplicationLocationField(
    latitude: Double?,
    longitude: Double?,
    enabled: Boolean,
    onChange: (Double?, Double?) -> Unit,
) {
    val pin = if (latitude != null && longitude != null) VendorPickupPin(latitude, longitude).takeIf { it.valid } else null
    var editing by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf<PinCopy?>(null) }
    val locate = rememberCurrentVendorPickupPin()
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val canEdit = enabled && !locating

    fun attach(next: VendorPickupPin) {
        onChange(next.latitude, next.longitude)
        editing = false
        link = ""
        failure = null
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (pin != null) {
            Text(PinCopy.Attached.text(), style = MaterialTheme.typography.bodyMedium)
            TextButton(
                enabled = canEdit,
                onClick = {
                    failure = if (runCatching { uriHandler.openUri(pin.previewUrl()) }.isSuccess) null else PinCopy.PreviewFailed
                },
            ) { Text(PinCopy.View.text()) }
        }
        if (!editing) {
            TextButton(
                enabled = canEdit,
                onClick = {
                    failure = null
                    editing = true
                },
            ) { Text(if (pin == null) PinCopy.Add.text() else PinCopy.Change.text()) }
        } else {
            Text(PinCopy.Hint.text(), style = MaterialTheme.typography.bodySmall)
            SequoOutlineButton(
                enabled = canEdit,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (locating) return@SequoOutlineButton
                    locating = true
                    failure = null
                    scope.launch {
                        try {
                            val current = locate()
                            if (current == null) failure = PinCopy.LocationFailed else attach(current)
                        } finally {
                            locating = false
                        }
                    }
                },
            ) { Text(if (locating) PinCopy.Locating.text() else PinCopy.UseLocation.text()) }
            VendorTextField(
                value = link,
                onValueChange = {
                    link = it.take(2048)
                    failure = null
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = canEdit,
                singleLine = true,
                label = { Text(PinCopy.Link.text()) },
            )
            TextButton(
                enabled = canEdit && link.isNotBlank(),
                onClick = {
                    val pasted = parseVendorPickupPin(link)
                    if (pasted == null) failure = PinCopy.InvalidLink else attach(pasted)
                },
            ) { Text(PinCopy.Attach.text()) }
            TextButton(
                enabled = canEdit,
                onClick = {
                    editing = false
                    link = ""
                    failure = null
                },
            ) { Text(PinCopy.Done.text()) }
        }
        if (pin != null) {
            TextButton(
                enabled = canEdit,
                onClick = {
                    onChange(null, null)
                    editing = false
                    link = ""
                    failure = null
                },
            ) { Text(PinCopy.Remove.text()) }
        }
        failure?.let { VendorInlineError(it.text()) }
    }
}

private enum class PinCopy(val english: String, val french: String) {
    Add("Add a map pin (optional)", "Ajouter un repère (facultatif)"),
    Change("Change pin", "Modifier le repère"),
    Hint("Set the pickup pin from your location or paste a map link with coordinates.",
        "Placez le repère à partir de votre position ou collez un lien de carte contenant les coordonnées."),
    UseLocation("Use my location", "Utiliser ma position"),
    Locating("Finding your location…", "Recherche de votre position…"),
    Link("Map link", "Lien de la carte"),
    Attach("Attach this pin", "Ajouter ce repère"),
    Done("Back to application", "Revenir à la candidature"),
    Attached("Map pin attached", "Repère ajouté"),
    View("View pin on map", "Voir le repère sur la carte"),
    Remove("Remove pin", "Retirer le repère"),
    LocationFailed("Your location is unavailable. You can paste a map link or continue with directions.",
        "Votre position est indisponible. Collez un lien de carte ou continuez avec les indications."),
    InvalidLink("Paste a full Apple Maps, Google Maps or OpenStreetMap pin link with coordinates.",
        "Collez un lien complet de repère Apple Plans, Google Maps ou OpenStreetMap avec ses coordonnées."),
    PreviewFailed("The map could not be opened.", "Impossible d’ouvrir la carte."),
}

@Composable
private fun PinCopy.text() = when (LocalAppLanguage.current) {
    AppLanguage.English -> english
    AppLanguage.French -> french
}
