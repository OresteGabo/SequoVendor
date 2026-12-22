package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryBarcodeLookup
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryItem
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryPackLevel
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryPage
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryRequest
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryRequestInput
import dev.orestegabo.sequovendor.core.catalog.isProductLibraryBarcode
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.catalogCategoryLabel
import dev.orestegabo.sequovendor.feature.settings.catalogCategorySummary
import dev.orestegabo.sequovendor.model.CatalogCategory
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorChip
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sequovendor.shared.generated.resources.*
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal data class ProductLibraryActions(
    val find: suspend (String, String?, Int) -> ApiResult<ProductLibraryPage>,
    val lookupBarcode: suspend (String) -> ApiResult<ProductLibraryBarcodeLookup>,
    val requests: suspend () -> ApiResult<List<ProductLibraryRequest>>,
    val submit: suspend (ProductLibraryRequestInput) -> ApiResult<ProductLibraryRequest>,
    val loadImage: suspend (String) -> ByteArray?,
)

private fun ProductLibraryItem.displayName(language: AppLanguage): String =
    nameFr?.takeIf { language == AppLanguage.French && it.isNotBlank() } ?: name

private fun ProductLibraryItem.displayPackSummary(language: AppLanguage): String? =
    packSummary?.takeIf(String::isNotBlank) ?: netQuantity?.let { amount ->
        val number = amount.toString().removeSuffix(".0").let { if (language == AppLanguage.French) it.replace('.', ',') else it }
        val unit = when (netUnit) {
            "ML" -> "mL"
            "L" -> "L"
            "G" -> "g"
            "KG" -> "kg"
            "UNIT" -> appText(Res.string.catalog_library_unit, language)
            else -> null
        }
        val each = listOfNotNull(number, unit).joinToString(" ")
        packCount?.takeIf { it > 1 }?.let { "$each × $it" } ?: each
    }

internal fun ProductLibraryItem.displayOfferTitle(language: AppLanguage): String {
    val title = displayName(language)
    val details = listOfNotNull(brand, variant, displayPackSummary(language))
        .filter { it.isNotBlank() && !title.contains(it, ignoreCase = true) }
        .distinctBy(String::lowercase)
    return (listOf(title) + details).joinToString(" · ")
}

@Composable
internal fun ProductLibraryPackDetails(item: ProductLibraryItem, showBarcode: Boolean = true) {
    val language = LocalAppLanguage.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(item.displayName(language), style = MaterialTheme.typography.titleMedium)
        listOfNotNull(
            item.brand ?: appText(Res.string.catalog_library_unbranded).takeIf { item.unbranded },
            item.variant,
            item.displayPackSummary(language),
        ).distinct().forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        val category = catalogCategorySummary(item.category, item.subcategory, language)
        if (category.isNotBlank()) Text(category, style = MaterialTheme.typography.bodySmall)
        item.barcode?.takeIf { showBarcode }?.let { barcode ->
            Text(appText(Res.string.catalog_library_barcode_value).replace("{barcode}", barcode), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private enum class LibraryBarcodeEntry { Camera, Typed }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProductLibraryPicker(
    actions: ProductLibraryActions,
    loadCategories: suspend () -> List<CatalogCategory>,
    onDismiss: () -> Unit,
    onConfirm: (ProductLibraryItem) -> Unit,
) {
    var selectedPack by remember { mutableStateOf<ProductLibraryItem?>(null) }
    var requestProduct by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    var requestSent by rememberSaveable { mutableStateOf(false) }
    var sendingRequest by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var barcodeEntry by rememberSaveable { mutableStateOf<LibraryBarcodeEntry?>(null) }
    var barcodeFromSearch by rememberSaveable { mutableStateOf("") }
    var requestedBarcode by rememberSaveable { mutableStateOf("") }
    var requestedPackLevel by rememberSaveable { mutableStateOf<ProductLibraryPackLevel?>(null) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = { if (!sendingRequest) onDismiss() }, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(.9f).imePadding().padding(horizontal = SequoDesign.ScreenGutter),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val selected = selectedPack
            if (selected != null || requestProduct || history) {
                TextButton(onClick = { selectedPack = null; requestProduct = false; history = false }, enabled = !sendingRequest) {
                    Text(appText(Res.string.catalog_library_back))
                }
            }
            when {
                selected != null -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            LibraryHeading(appText(Res.string.catalog_library_confirm_title))
                            Text(appText(Res.string.catalog_library_confirm_explain))
                        }
                        item { LibraryPackCard(selected, actions.loadImage) }
                        item {
                            SequoActionButton(onClick = { onConfirm(selected) }, modifier = Modifier.fillMaxWidth()) {
                                Text(appText(Res.string.catalog_library_confirm))
                            }
                        }
                    }
                }
                requestProduct -> LibraryRequestForm(
                    initialName = query.takeUnless { requestedBarcode.isNotEmpty() || it.all(Char::isDigit) }.orEmpty(),
                    initialBarcode = requestedBarcode,
                    packLevel = requestedPackLevel,
                    category = category.takeIf { requestedBarcode.isEmpty() },
                    actions = actions,
                    sending = sendingRequest,
                    onSending = { sendingRequest = it },
                    onSubmitted = {
                        requestProduct = false
                        requestSent = true
                        history = true
                    },
                )
                history -> LibraryRequestHistory(actions, requestSent)
                barcodeEntry != null -> ProductLibraryBarcodeFlow(
                    actions = actions,
                    initialCode = barcodeFromSearch,
                    startWithCamera = barcodeEntry == LibraryBarcodeEntry.Camera,
                    onBack = { barcodeEntry = null },
                    onConfirm = onConfirm,
                    onRequest = { code, level ->
                        requestedBarcode = code
                        requestedPackLevel = level
                        barcodeEntry = null
                        requestProduct = true
                    },
                )
                else -> ProductLibraryBrowse(
                    actions = actions,
                    loadCategories = loadCategories,
                    query = query,
                    onQuery = { query = it },
                    category = category,
                    onCategory = { category = it },
                    onChoose = { selectedPack = it },
                    onRequest = {
                        requestedBarcode = ""
                        requestedPackLevel = null
                        requestProduct = true
                    },
                    onScan = {
                        barcodeFromSearch = ""
                        barcodeEntry = LibraryBarcodeEntry.Camera
                    },
                    onEnterBarcode = { code ->
                        barcodeFromSearch = code
                        barcodeEntry = LibraryBarcodeEntry.Typed
                    },
                    onHistory = { history = true },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ProductLibraryBrowse(
    actions: ProductLibraryActions,
    loadCategories: suspend () -> List<CatalogCategory>,
    query: String,
    onQuery: (String) -> Unit,
    category: String?,
    onCategory: (String?) -> Unit,
    onChoose: (ProductLibraryItem) -> Unit,
    onRequest: () -> Unit,
    onScan: () -> Unit,
    onEnterBarcode: (String) -> Unit,
    onHistory: () -> Unit,
) {
    var categories by remember { mutableStateOf<List<CatalogCategory>>(emptyList()) }
    val language = LocalAppLanguage.current
    var entries by remember(query, category) { mutableStateOf<List<ProductLibraryItem>>(emptyList()) }
    var page by remember(query, category) { mutableStateOf(0) }
    var hasMore by remember(query, category) { mutableStateOf(false) }
    var loading by remember(query, category) { mutableStateOf(true) }
    var failure by remember(query, category) { mutableStateOf<ApiFailure?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        categories = try { loadCategories() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { emptyList() }
    }
    val barcodeQuery = query.trim().takeIf { it.length >= 8 && it.all { digit -> digit in '0'..'9' } }
    LaunchedEffect(query, category, page, reload) {
        if (barcodeQuery != null) return@LaunchedEffect
        loading = true
        failure = null
        if (page == 0 && query.isNotBlank()) delay(250)
        when (val result = actions.find(query, category, page)) {
            is ApiResult.Success -> {
                entries = (entries + result.value.items).distinctBy(ProductLibraryItem::id)
                hasMore = result.value.hasMore
            }
            is ApiResult.Failure -> failure = result.error
        }
        loading = false
    }
    LibraryHeading(appText(Res.string.catalog_library_title))
    CatalogEditorInput(query, { onQuery(it.take(160)) }, Res.string.catalog_library_search, enabled = true)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SequoOutlineButton(onClick = onScan, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(appText(Res.string.catalog_library_scan_barcode), Modifier.padding(start = 6.dp))
        }
        SequoOutlineButton(onClick = { onEnterBarcode(barcodeQuery.orEmpty()) }, modifier = Modifier.weight(1f)) {
            Text(appText(Res.string.catalog_library_enter_barcode))
        }
    }
    if (barcodeQuery != null) {
        Text(appText(Res.string.catalog_library_barcode_exact_hint), style = MaterialTheme.typography.bodyMedium)
        return
    }
    if (categories.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { VendorChip(appText(Res.string.catalog_essentials_all), category == null, { onCategory(null) }) }
            items(categories, key = { it.key }) { option ->
                VendorChip(catalogCategoryLabel(option.key, language, option.title), category == option.key, { onCategory(option.key) })
            }
        }
    }
    LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(entries, key = { it.id }) { pack -> LibraryPackCard(pack, actions.loadImage) { onChoose(pack) } }
        if (loading) item { VendorLoadingIndicator(appText(Res.string.catalog_loading)) }
        failure?.let { error ->
            item {
                VendorInlineError(appText(error.userMessage))
                TextButton(onClick = { reload++ }) { Text(appText(Res.string.catalog_refresh)) }
            }
        }
        if (!loading && failure == null && entries.isEmpty()) item { Text(appText(Res.string.catalog_library_no_results)) }
        if (!loading && failure == null && hasMore) item {
            SequoOutlineButton(onClick = {
                if (!loading) {
                    loading = true
                    page++
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.catalog_library_more))
            }
        }
    }
    SequoOutlineButton(onClick = onRequest, modifier = Modifier.fillMaxWidth()) { Text(appText(Res.string.catalog_library_request)) }
    TextButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) { Text(appText(Res.string.catalog_library_requests)) }
}

@Composable
internal fun LibraryPackCard(
    item: ProductLibraryItem,
    loadImage: suspend (String) -> ByteArray?,
    showBarcode: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    VendorCard(Modifier.then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val image = item.imageUrl?.takeIf { it.startsWith("/api/catalog/packaged-items/${item.id}/images/") }
            if (image != null) CatalogThumbnail(image, Modifier.size(72.dp)) { loadImage(image) }
            ProductLibraryPackDetails(item, showBarcode)
        }
    }
}

@OptIn(ExperimentalUuidApi::class, ExperimentalLayoutApi::class)
@Composable
private fun LibraryRequestForm(
    initialName: String,
    initialBarcode: String,
    packLevel: ProductLibraryPackLevel?,
    category: String?,
    actions: ProductLibraryActions,
    sending: Boolean,
    onSending: (Boolean) -> Unit,
    onSubmitted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(initialName) }
    var brand by rememberSaveable { mutableStateOf("") }
    var barcode by rememberSaveable { mutableStateOf(initialBarcode) }
    var netQuantity by rememberSaveable { mutableStateOf("") }
    var netUnit by rememberSaveable { mutableStateOf<String?>(null) }
    var packCount by rememberSaveable { mutableStateOf(if (packLevel == ProductLibraryPackLevel.Single) "1" else "") }
    val requestId = rememberSaveable { Uuid.random().toString() }
    var showValidation by rememberSaveable { mutableStateOf(false) }
    var failure by remember { mutableStateOf<ApiFailure?>(null) }
    val quantity = netQuantity.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    val count = packCount.trim().toIntOrNull()?.takeIf { it > 0 }
    val barcodeValid = barcode.isBlank() || barcode.isProductLibraryBarcode()
    val packCountValid = if (packLevel == null) packCount.isBlank() || count != null else count?.let(packLevel::matches) == true
    val valid = name.isNotBlank() && barcodeValid && packCountValid &&
        (netQuantity.isBlank() && netUnit == null || quantity != null && netUnit != null)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { LibraryHeading(appText(Res.string.catalog_library_request)) }
        item { Text(appText(Res.string.catalog_library_request_help)) }
        item { CatalogEditorInput(name, { name = it.take(180) }, Res.string.catalog_editor_name, enabled = !sending) }
        item { CatalogEditorInput(brand, { brand = it.take(100) }, Res.string.catalog_library_brand, enabled = !sending) }
        item {
            CatalogEditorInput(barcode, { barcode = it.filter { c -> c in '0'..'9' }.take(14) },
                Res.string.catalog_library_barcode, enabled = !sending, numeric = true,
                error = Res.string.catalog_library_barcode_invalid.takeIf { showValidation && !barcodeValid })
        }
        item {
            CatalogEditorInput(netQuantity, { netQuantity = it.take(12) }, Res.string.catalog_library_net_quantity,
                enabled = !sending, decimal = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ML" to "mL", "L" to "L", "G" to "g", "KG" to "kg", "UNIT" to appText(Res.string.catalog_library_unit)).forEach { (key, label) ->
                    VendorChip(label, netUnit == key, { if (!sending) netUnit = key.takeUnless { netUnit == key } })
                }
            }
        }
        item {
            CatalogEditorInput(
                packCount, { packCount = it.take(5) },
                if (packLevel == null) Res.string.catalog_library_pack_count else Res.string.catalog_library_barcode_pack_count,
                enabled = !sending, numeric = true,
                error = Res.string.catalog_library_barcode_pack_count_invalid.takeIf { showValidation && !packCountValid && packLevel != null },
            )
        }
        if (showValidation && !valid) item { VendorInlineError(appText(Res.string.catalog_library_request_invalid)) }
        failure?.let { error -> item { VendorInlineError(appText(error.userMessage)) } }
        item {
            SequoActionButton(onClick = {
                showValidation = true
                if (!valid) return@SequoActionButton
                onSending(true)
                failure = null
                scope.launch {
                    try {
                        when (val result = actions.submit(ProductLibraryRequestInput(
                            name = name.trim(),
                            idempotencyKey = requestId,
                            category = category,
                            brand = brand.trim().takeIf(String::isNotEmpty),
                            netQuantity = quantity,
                            netUnit = netUnit,
                            packCount = count,
                            barcode = barcode.takeIf(String::isNotEmpty),
                        ))) {
                            is ApiResult.Success -> onSubmitted()
                            is ApiResult.Failure -> failure = result.error
                        }
                    } finally { onSending(false) }
                }
            }, enabled = !sending, modifier = Modifier.fillMaxWidth()) {
                Text(appText(if (sending) Res.string.catalog_loading else Res.string.catalog_library_request_send))
            }
        }
    }
}

@Composable
private fun LibraryRequestHistory(actions: ProductLibraryActions, sent: Boolean) {
    var requests by remember { mutableStateOf<List<ProductLibraryRequest>?>(null) }
    var failure by remember { mutableStateOf<ApiFailure?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        failure = null
        when (val result = actions.requests()) {
            is ApiResult.Success -> requests = result.value
            is ApiResult.Failure -> failure = result.error
        }
    }
    LibraryHeading(appText(Res.string.catalog_library_requests))
    if (sent) Text(appText(Res.string.catalog_library_request_sent))
    failure?.let { error ->
        VendorInlineError(appText(error.userMessage))
        TextButton(onClick = { reload++ }) { Text(appText(Res.string.catalog_refresh)) }
    }
    if (requests == null && failure == null) VendorLoadingIndicator(appText(Res.string.catalog_loading))
    if (requests?.isEmpty() == true) Text(appText(Res.string.catalog_library_requests_empty))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(requests.orEmpty(), key = { it.id }) { request ->
            VendorCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(request.name, style = MaterialTheme.typography.titleMedium)
                    val status = when (request.status) {
                        "PENDING" -> Res.string.catalog_library_request_pending
                        "NEEDS_DETAILS" -> Res.string.catalog_library_request_needs_details
                        "RESOLVED" -> Res.string.catalog_library_request_resolved
                        else -> null
                    }
                    status?.let { Text(appText(it)) }
                    request.message?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
internal fun LibraryHeading(title: String) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun PublishedPackPhotos(offer: CatalogProduct?, loadPhoto: (suspend (CatalogProduct) -> ByteArray?)?) {
    Text(appText(Res.string.catalog_library_managed_photos), style = MaterialTheme.typography.titleMedium)
    val sources = offer?.let { (listOfNotNull(it.imageUrl) + it.imageUrls).distinct() }.orEmpty()
    if (offer == null || sources.isEmpty() || loadPhoto == null) {
        Text(appText(Res.string.catalog_library_managed_photo_unavailable), style = MaterialTheme.typography.bodyMedium)
        return
    }
    var selected by rememberSaveable(offer.id) { mutableStateOf<String?>(null) }
    val visible = selected?.takeIf(sources::contains) ?: sources.first()
    CatalogThumbnail(visible, Modifier.fillMaxWidth().height(192.dp)) { loadPhoto(offer.copy(imageUrl = visible)) }
    if (sources.size > 1) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sources, key = { it }) { source ->
                val label = appText(Res.string.catalog_library_photo_number).replace("{number}", (sources.indexOf(source) + 1).toString())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CatalogThumbnail(source, Modifier.size(60.dp)) { loadPhoto(offer.copy(imageUrl = source)) }
                    TextButton(onClick = { selected = source }) { Text(label) }
                }
            }
        }
    }
}
