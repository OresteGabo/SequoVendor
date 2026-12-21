package dev.orestegabo.sequovendor.ui.store

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequo.design.SequoPageHeader
import dev.orestegabo.sequovendor.core.network.toApiFailure
import dev.orestegabo.sequovendor.core.catalog.MediaUploadProgress
import dev.orestegabo.sequovendor.core.catalog.PendingPhotoDraft
import dev.orestegabo.sequovendor.core.catalog.VendorPhotoDrafts
import dev.orestegabo.sequovendor.ui.catalog.PhotoUploadProgress
import dev.orestegabo.sequovendor.core.store.MerchantStorefrontProfile
import dev.orestegabo.sequovendor.core.store.MerchantStorefrontProfileClient
import dev.orestegabo.sequovendor.core.store.StorefrontFields
import dev.orestegabo.sequovendor.core.store.StorefrontImageKind
import dev.orestegabo.sequovendor.core.store.StorefrontPhotoSelection
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorConfirmedMessage
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import sequovendor.shared.generated.resources.*
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal class StorefrontEditorState {
    var confirmed by mutableStateOf<MerchantStorefrontProfile?>(null)
    var draft by mutableStateOf<StorefrontFields?>(null)
    var change by mutableStateOf<StorefrontImageChange?>(null)
    var busy by mutableStateOf(false)
    var uploading by mutableStateOf(false)
    var uploadProgress by mutableStateOf<MediaUploadProgress?>(null)
    var preview by mutableStateOf(false)
    var issue by mutableStateOf<StringResource?>(null)
    var notice by mutableStateOf<StringResource?>(null)
}

@OptIn(ExperimentalUuidApi::class)
internal data class StorefrontImageChange(
    val kind: StorefrontImageKind,
    val jpeg: ByteArray?,
    val revision: String,
    val key: String = Uuid.random().toString(),
)

@Composable
internal fun StorefrontProfileDialog(
    client: MerchantStorefrontProfileClient,
    state: StorefrontEditorState,
    ownerAccess: Boolean,
    pickPhoto: (suspend () -> StorefrontPhotoSelection)?,
    photoDrafts: VendorPhotoDrafts? = null,
    onConfirmed: (MerchantStorefrontProfile) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val stale = state.issue == Res.string.storefront_stale

    fun applyProfile(next: MerchantStorefrontProfile, keepEdits: Boolean) {
        val original = state.confirmed?.fields
        val pending = state.draft
        state.draft = if (keepEdits && original != null && pending != null) pending.rebase(original, next.fields) else next.fields
        state.confirmed = next
        if (!next.canEdit) state.change = null
        onConfirmed(next)
    }

    suspend fun rememberImage(change: StorefrontImageChange?) {
        photoDrafts?.write("storefront", change?.let {
            PendingPhotoDraft(it.jpeg, it.revision, "${it.kind.name}:${it.key}")
        })
        state.change = change
    }

    suspend fun refresh(rebaseImage: Boolean) {
        val next = client.get()
        applyProfile(next, keepEdits = true)
        if (next.canEdit && ownerAccess && state.change == null) {
            photoDrafts?.read("storefront")?.let { photo ->
                state.change = StorefrontImageChange(
                    StorefrontImageKind.valueOf(photo.intent.substringBefore(':')),
                    photo.jpeg, checkNotNull(photo.revision), photo.intent.substringAfter(':'),
                )
            }
        }
        if (rebaseImage) state.change?.let { rememberImage(StorefrontImageChange(it.kind, it.jpeg, next.revision)) }
    }

    suspend fun execute(operation: suspend () -> Unit) {
        try {
            operation()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            val api = failure.toApiFailure()
            state.issue = when (api.statusCode) {
                400, 413, 415, 422 -> Res.string.storefront_invalid
                409 -> Res.string.storefront_stale
                else -> api.userMessage
            }
        } finally {
            state.uploading = false
            state.uploadProgress = null
            state.busy = false
        }
    }

    fun runOperation(operation: suspend () -> Unit) {
        if (state.busy) return
        state.busy = true
        state.issue = null
        state.notice = null
        scope.launch { execute(operation) }
    }

    LaunchedEffect(client) {
        if (state.confirmed == null || !stale) {
            state.busy = true
            state.issue = null
            execute { refresh(rebaseImage = false) }
        }
    }

    Dialog(
        onDismissRequest = { if (!state.busy) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeContentPadding().imePadding()) {
                SequoPageHeader(
                    title = appText(Res.string.storefront_title),
                    navigationIcon = {
                        IconButton(onClick = onClose, enabled = !state.busy) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, appText(Res.string.cd_back))
                        }
                    },
                )
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(SequoDesign.ScreenGutter),
                    verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
                ) {
                    if (state.uploading) PhotoUploadProgress(state.uploadProgress)
                    else if (state.busy) VendorLoadingIndicator(appText(Res.string.storefront_working))
                    state.issue?.let { VendorInlineError(appText(it)) }
                    state.notice?.let { VendorConfirmedMessage(appText(it)) }
                    val profile = state.confirmed
                    val draft = state.draft
                    if (profile == null || state.issue != null) {
                        SequoOutlineButton(
                            onClick = { runOperation { refresh(rebaseImage = stale) } },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(appText(Res.string.storefront_reload)) }
                    }
                    if (profile != null && draft != null) {
                        val canEdit = profile.canEdit && ownerAccess
                        val editable = canEdit && !state.busy && !stale
                        Text(appText(if (canEdit) Res.string.shop_profile_visibility_note else Res.string.first_shop_profile_owner),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (canEdit) {
                            TextButton(
                                onClick = { state.preview = !state.preview },
                                enabled = !state.busy,
                                modifier = Modifier.align(Alignment.End),
                            ) { Text(appText(if (state.preview) Res.string.storefront_edit else Res.string.shop_profile_preview)) }
                        }
                        if (!canEdit || state.preview) {
                            val fields = if (canEdit) draft else profile.fields
                            val change = state.change.takeIf { canEdit }
                            if (fields != profile.fields || change != null) Text(appText(Res.string.storefront_preview_draft))
                            StorefrontPreview(client, profile, fields, change)
                        } else {
                            ProfileFieldsCard(draft, editable && state.change == null, { state.draft = it }) {
                                runOperation {
                                    val saved = client.save(draft, profile.revision)
                                    applyProfile(saved, keepEdits = false)
                                    state.notice = Res.string.storefront_saved
                                }
                            }
                            StorefrontImageKind.entries.forEach { kind ->
                                StorefrontMediaCard(
                                    client = client,
                                    profile = profile,
                                    kind = kind,
                                    pending = state.change?.takeIf { it.kind == kind },
                                    canChoose = editable && state.change == null && pickPhoto != null,
                                    canRemove = editable && state.change == null,
                                    canPublish = editable,
                                    retry = state.issue != null,
                                    choose = {
                                        runOperation {
                                            when (val result = pickPhoto?.invoke()) {
                                                is StorefrontPhotoSelection.Selected -> {
                                                    val selected = StorefrontImageChange(kind, result.jpeg, profile.revision)
                                                    state.change = selected
                                                    rememberImage(selected)
                                                }
                                                StorefrontPhotoSelection.Failed -> state.issue = Res.string.storefront_photo_failed
                                                StorefrontPhotoSelection.Cancelled, null -> Unit
                                            }
                                        }
                                    },
                                    remove = { runOperation { rememberImage(StorefrontImageChange(kind, null, profile.revision)) } },
                                    publish = { change ->
                                        runOperation {
                                            val saved = if (change.jpeg == null) client.removeImage(kind, change.revision, change.key)
                                            else {
                                                state.uploading = true
                                                client.replaceImage(kind, change.revision, change.key, change.jpeg) {
                                                    state.uploadProgress = it
                                                }
                                            }
                                            applyProfile(saved, keepEdits = true)
                                            state.change = null
                                            try {
                                                photoDrafts?.write("storefront", null)
                                            } catch (cancelled: CancellationException) {
                                                throw cancelled
                                            } catch (_: Exception) {
                                                state.issue = Res.string.catalog_photo_draft_issue
                                            }
                                            state.notice = Res.string.storefront_saved
                                        }
                                    },
                                    discard = { runOperation { rememberImage(null) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val BusinessEmail = Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
private val BusinessPhone = Regex("\\+[1-9][0-9]{7,14}")

@Composable
private fun ProfileFieldsCard(fields: StorefrontFields, enabled: Boolean, change: (StorefrontFields) -> Unit, save: () -> Unit) {
    val emailInvalid = fields.contactEmail.isNotBlank() && !BusinessEmail.matches(fields.contactEmail.trim())
    val phoneInvalid = fields.contactPhone.isNotBlank() && !BusinessPhone.matches(fields.contactPhone.filterNot { it in " ()-" })
    VendorCard {
        Column(Modifier.padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                appText(Res.string.storefront_edit),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            ProfileField(fields.name, Res.string.storefront_name, enabled) { change(fields.copy(name = it.take(160))) }
            ProfileField(fields.area, Res.string.storefront_area, enabled) { change(fields.copy(area = it.take(160))) }
            ProfileField(fields.description, Res.string.storefront_description, enabled, multiline = true) { change(fields.copy(description = it.take(1000))) }
            HorizontalDivider()
            Text(
                appText(Res.string.storefront_public_contact),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ProfileField(fields.contactEmail, Res.string.storefront_email, enabled, KeyboardType.Email,
                error = Res.string.storefront_email_invalid.takeIf { emailInvalid }) { change(fields.copy(contactEmail = it.take(254))) }
            ProfileField(fields.contactPhone, Res.string.storefront_phone, enabled, KeyboardType.Phone,
                error = Res.string.storefront_phone_invalid.takeIf { phoneInvalid }) { change(fields.copy(contactPhone = it.take(32))) }
            SequoActionButton(onClick = save, enabled = enabled && fields.name.isNotBlank() && !emailInvalid && !phoneInvalid,
                modifier = Modifier.fillMaxWidth()) { Text(appText(Res.string.storefront_save)) }
        }
    }
}

@Composable
private fun ProfileField(
    value: String,
    label: StringResource,
    enabled: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text,
    multiline: Boolean = false,
    error: StringResource? = null,
    change: (String) -> Unit,
) {
    VendorTextField(value, change, Modifier.fillMaxWidth(), enabled, label = { Text(appText(label)) },
        singleLine = !multiline, minLines = if (multiline) 3 else 1, keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        isError = error != null, supportingText = error?.let { resource -> { Text(appText(resource)) } })
}

@Composable
private fun StorefrontPreview(
    client: MerchantStorefrontProfileClient,
    profile: MerchantStorefrontProfile,
    fields: StorefrontFields,
    change: StorefrontImageChange?,
) {
    VendorCard {
        Column(Modifier.padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val cover = change?.takeIf { it.kind == StorefrontImageKind.Cover }
            if (cover?.jpeg != null || (cover == null && profile.coverUrl != null)) {
                StorefrontImage(client, StorefrontImageKind.Cover, profile.coverUrl, cover, Modifier.fillMaxWidth().aspectRatio(StorefrontCoverAspectRatio))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StorefrontImage(client, StorefrontImageKind.Logo, profile.logoUrl,
                    change?.takeIf { it.kind == StorefrontImageKind.Logo }, Modifier.size(56.dp))
                Column(Modifier.weight(1f)) {
                    Text(fields.name, style = MaterialTheme.typography.titleLarge)
                    if (fields.area.isNotBlank()) {
                        Text(fields.area, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (fields.description.isNotBlank()) Text(fields.description, style = MaterialTheme.typography.bodyMedium)
            if (fields.contactEmail.isNotBlank()) Text(fields.contactEmail, style = MaterialTheme.typography.bodyMedium)
            if (fields.contactPhone.isNotBlank()) Text(fields.contactPhone, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorefrontMediaCard(
    client: MerchantStorefrontProfileClient,
    profile: MerchantStorefrontProfile,
    kind: StorefrontImageKind,
    pending: StorefrontImageChange?,
    canChoose: Boolean,
    canRemove: Boolean,
    canPublish: Boolean,
    retry: Boolean,
    choose: () -> Unit,
    remove: () -> Unit,
    publish: (StorefrontImageChange) -> Unit,
    discard: () -> Unit,
) {
    val url = profile.imageUrl(kind)
    VendorCard {
        Column(Modifier.padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(appText(kind.label()), modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            val imageSize = if (kind == StorefrontImageKind.Logo) Modifier.size(80.dp)
                else Modifier.fillMaxWidth().aspectRatio(StorefrontCoverAspectRatio)
            if (pending != null && url != null) {
                Text(appText(Res.string.catalog_photo_current), style = MaterialTheme.typography.labelLarge)
            }
            if (pending == null || url != null) {
                StorefrontImage(client, kind, profile.thumbnailUrl(kind) ?: url, null, imageSize)
            }
            if (pending?.jpeg != null) {
                Text(appText(Res.string.catalog_photo_pending_preview), style = MaterialTheme.typography.labelLarge)
                StorefrontImage(client, kind, null, pending, imageSize)
            }
            if (pending == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SequoOutlineButton(onClick = choose, enabled = canChoose) {
                        Text(appText(if (url == null) Res.string.storefront_choose_photo else Res.string.storefront_replace_photo))
                    }
                    if (url != null) TextButton(onClick = remove, enabled = canRemove) {
                        Text(appText(Res.string.storefront_remove_photo))
                    }
                }
            } else {
                SequoActionButton(onClick = { publish(pending) }, enabled = canPublish, modifier = Modifier.fillMaxWidth()) {
                    Text(appText(when {
                        pending.jpeg == null -> Res.string.storefront_confirm_remove
                        retry -> Res.string.catalog_photo_retry_upload
                        else -> Res.string.storefront_publish_photo
                    }))
                }
                TextButton(onClick = discard, enabled = canPublish, modifier = Modifier.fillMaxWidth()) {
                    Text(appText(Res.string.storefront_discard_photo))
                }
            }
        }
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun StorefrontImage(
    client: MerchantStorefrontProfileClient,
    kind: StorefrontImageKind,
    path: String?,
    pending: StorefrontImageChange?,
    modifier: Modifier,
) {
    val bitmap by produceState<ImageBitmap?>(null, client, path, pending) {
        value = null
        try {
            val bytes = if (pending != null) pending.jpeg else path?.let { client.image(kind, it) }
            value = bytes?.let { withContext(Dispatchers.Default) { it.decodeToImageBitmap() } }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Show the same neutral shop mark as an empty image slot.
        }
    }
    Surface(modifier.clip(SequoDesign.ControlShape), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Box(contentAlignment = Alignment.Center) {
            val photo = bitmap
            if (photo != null) Image(photo, appText(kind.label()), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Outlined.Storefront, contentDescription = null, modifier = Modifier.size(24.dp))
        }
    }
}

// Match the cover crop in Sequo's customer storefront card.
private const val StorefrontCoverAspectRatio = 2.4f

private fun StorefrontImageKind.label() = if (this == StorefrontImageKind.Logo) Res.string.storefront_logo else Res.string.storefront_cover
