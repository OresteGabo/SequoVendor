package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryBarcodeLookup
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryBarcodeStatus
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryItem
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryPackLevel
import dev.orestegabo.sequovendor.core.catalog.isProductLibraryBarcode
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import sequovendor.shared.generated.resources.*

private enum class BarcodeStep { Explain, Enter, PackLevel, Result }

@Composable
internal fun ProductLibraryBarcodeFlow(
    actions: ProductLibraryActions,
    initialCode: String,
    startWithCamera: Boolean,
    onBack: () -> Unit,
    onConfirm: (ProductLibraryItem) -> Unit,
    onRequest: (String, ProductLibraryPackLevel) -> Unit,
) {
    var code by rememberSaveable { mutableStateOf(initialCode) }
    var step by rememberSaveable {
        mutableStateOf(when {
            startWithCamera -> BarcodeStep.Explain
            initialCode.isProductLibraryBarcode() -> BarcodeStep.PackLevel
            else -> BarcodeStep.Enter
        })
    }
    var packLevel by rememberSaveable { mutableStateOf<ProductLibraryPackLevel?>(null) }
    var cameraActive by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<ProductBarcodeCaptureResult?>(null) }
    var showValidation by rememberSaveable { mutableStateOf(false) }

    fun enterBarcode() {
        cameraActive = false
        step = BarcodeStep.Enter
    }

    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = {
                if (cameraActive) {
                    cameraActive = false
                } else {
                    when (step) {
                        BarcodeStep.Explain, BarcodeStep.Enter -> onBack()
                        BarcodeStep.PackLevel -> enterBarcode()
                        BarcodeStep.Result -> step = BarcodeStep.PackLevel
                    }
                }
            }) {
                Text(appText(when {
                    cameraActive -> Res.string.catalog_library_barcode_cancel_scan
                    step == BarcodeStep.PackLevel -> Res.string.catalog_library_barcode_edit
                    step == BarcodeStep.Result -> Res.string.catalog_library_barcode_change_level
                    else -> Res.string.catalog_library_back
                }))
            }
        }
        when (step) {
            BarcodeStep.Explain -> {
                item {
                    LibraryHeading(appText(Res.string.catalog_library_scan_barcode))
                    Text(appText(if (cameraActive) Res.string.catalog_library_barcode_aim else Res.string.catalog_library_barcode_camera_explain))
                }
                if (cameraActive) {
                    item {
                        ProductBarcodeCamera(
                            Modifier.fillMaxWidth().height(240.dp).clip(SequoDesign.CardShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) capture@{ result ->
                            if (!cameraActive) return@capture
                            cameraActive = false
                            if (result is ProductBarcodeCaptureResult.Code && result.value.isProductLibraryBarcode()) {
                                code = result.value
                                packLevel = null
                                cameraError = null
                                showValidation = false
                                step = BarcodeStep.PackLevel
                            } else {
                                cameraError = if (result is ProductBarcodeCaptureResult.Code) ProductBarcodeCaptureResult.Unsupported else result
                            }
                        }
                    }
                } else {
                    item {
                        val error = when (cameraError) {
                            ProductBarcodeCaptureResult.PermissionDenied -> Res.string.catalog_library_barcode_camera_denied
                            ProductBarcodeCaptureResult.Unavailable -> Res.string.catalog_library_barcode_camera_unavailable
                            ProductBarcodeCaptureResult.Unsupported -> Res.string.catalog_library_barcode_unsupported
                            else -> null
                        }
                        if (error != null) {
                            VendorInlineError(appText(error))
                        } else {
                            Icon(
                                Icons.Filled.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.clip(SequoDesign.ControlShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .padding(16.dp).size(28.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    item {
                        SequoActionButton(onClick = {
                            cameraError = null
                            cameraActive = true
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(Res.string.catalog_library_barcode_open_camera))
                        }
                    }
                }
                item {
                    SequoOutlineButton(onClick = ::enterBarcode, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.catalog_library_enter_barcode))
                    }
                }
            }
            BarcodeStep.Enter -> {
                item {
                    LibraryHeading(appText(Res.string.catalog_library_enter_barcode))
                    Text(appText(Res.string.catalog_library_barcode_enter_help))
                }
                item {
                    CatalogEditorInput(
                        code, { code = it.take(80); showValidation = false }, Res.string.catalog_library_barcode_label,
                        enabled = true, numeric = true,
                        error = Res.string.catalog_library_barcode_invalid.takeIf { showValidation },
                    )
                }
                item {
                    SequoActionButton(onClick = {
                        val value = code.trim()
                        if (value.isProductLibraryBarcode()) {
                            code = value
                            packLevel = null
                            step = BarcodeStep.PackLevel
                        } else {
                            showValidation = true
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.catalog_library_barcode_continue))
                    }
                }
                item {
                    TextButton(onClick = { step = BarcodeStep.Explain }, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.catalog_library_scan_barcode))
                    }
                }
            }
            BarcodeStep.PackLevel -> {
                item {
                    LibraryHeading(appText(Res.string.catalog_library_barcode_pack_title))
                    Text(appText(Res.string.catalog_library_barcode_pack_help))
                    Text(
                        appText(Res.string.catalog_library_barcode_value).replace("{barcode}", code),
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                item {
                    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BarcodePackChoice(
                            appText(Res.string.catalog_library_barcode_single_title),
                            appText(Res.string.catalog_library_barcode_single_help),
                            packLevel == ProductLibraryPackLevel.Single,
                        ) { packLevel = ProductLibraryPackLevel.Single }
                        BarcodePackChoice(
                            appText(Res.string.catalog_library_barcode_outer_title),
                            appText(Res.string.catalog_library_barcode_outer_help),
                            packLevel == ProductLibraryPackLevel.Multipack,
                        ) { packLevel = ProductLibraryPackLevel.Multipack }
                    }
                }
                item {
                    SequoActionButton(
                        onClick = { step = BarcodeStep.Result },
                        enabled = packLevel != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(appText(Res.string.catalog_library_barcode_lookup)) }
                }
            }
            BarcodeStep.Result -> {
                val level = packLevel
                if (level != null) item {
                    ProductLibraryBarcodeResult(
                        code = code,
                        packLevel = level,
                        actions = actions,
                        onConfirm = onConfirm,
                        onEdit = ::enterBarcode,
                        onRequest = { onRequest(code, level) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BarcodePackChoice(title: String, help: String, selected: Boolean, onSelect: () -> Unit) {
    VendorCard(
        Modifier.fillMaxWidth().clip(SequoDesign.CardShape)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
    ) {
        Row(
            Modifier.padding(SequoDesign.CardPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(help, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ProductLibraryBarcodeResult(
    code: String,
    packLevel: ProductLibraryPackLevel,
    actions: ProductLibraryActions,
    onConfirm: (ProductLibraryItem) -> Unit,
    onEdit: () -> Unit,
    onRequest: () -> Unit,
) {
    var retry by remember { mutableStateOf(0) }
    var result by remember(code, retry) { mutableStateOf<ApiResult<ProductLibraryBarcodeLookup>?>(null) }
    LaunchedEffect(code, retry) {
        result = actions.lookupBarcode(code)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (val lookup = result) {
            null -> VendorLoadingIndicator(appText(Res.string.catalog_loading))
            is ApiResult.Failure -> {
                LibraryHeading(appText(Res.string.catalog_library_barcode_lookup_failed))
                val message = if (lookup.error.kind == ApiFailureKind.NetworkUnavailable) {
                    Res.string.catalog_library_barcode_offline
                } else lookup.error.userMessage
                VendorInlineError(appText(message))
                SequoOutlineButton(onClick = { retry++ }, modifier = Modifier.fillMaxWidth()) {
                    Text(appText(Res.string.catalog_library_barcode_retry))
                }
            }
            is ApiResult.Success -> when (lookup.value.status) {
                ProductLibraryBarcodeStatus.MATCHED -> {
                    val pack = checkNotNull(lookup.value.item)
                    val matchesLevel = pack.packCount?.let(packLevel::matches) == true
                    LibraryHeading(appText(Res.string.catalog_library_confirm_title))
                    Text(appText(if (matchesLevel) Res.string.catalog_library_confirm_explain else Res.string.catalog_library_barcode_level_mismatch))
                    Text(
                        appText(Res.string.catalog_library_barcode_value).replace("{barcode}", code),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LibraryPackCard(pack, actions.loadImage, showBarcode = false)
                    if (matchesLevel) {
                        SequoActionButton(onClick = { onConfirm(pack) }, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(Res.string.catalog_library_confirm))
                        }
                    } else {
                        SequoOutlineButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(Res.string.catalog_library_barcode_edit))
                        }
                    }
                }
                ProductLibraryBarcodeStatus.NOT_FOUND -> {
                    LibraryHeading(appText(Res.string.catalog_library_barcode_missing_title))
                    Text(appText(Res.string.catalog_library_barcode_missing_help))
                    SequoActionButton(onClick = onRequest, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.catalog_library_request))
                    }
                }
                ProductLibraryBarcodeStatus.CONFLICT -> {
                    LibraryHeading(appText(Res.string.catalog_library_barcode_conflict_title))
                    Text(appText(Res.string.catalog_library_barcode_conflict_help))
                    SequoOutlineButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.catalog_library_barcode_edit))
                    }
                }
            }
        }
    }
}
