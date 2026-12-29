package dev.orestegabo.sequovendor.ui.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequo.design.SequoPageHeader
import dev.orestegabo.sequovendor.core.catalog.CatalogProductDto
import dev.orestegabo.sequovendor.core.catalog.FirstShopPublicStorefront
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadiness
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadinessProduct
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.catalogCategorySummary
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.catalog.PhotoPreviewState
import dev.orestegabo.sequovendor.ui.catalog.rememberPhotoPreview
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal sealed interface FirstShopNextStep {
    data object AwaitApproval : FirstShopNextStep
    data object ReviewVisibility : FirstShopNextStep
    data class SetPublicProfile(val canEdit: Boolean) : FirstShopNextStep
    data class ReviewHours(val status: String?, val acceptingOrders: Boolean) : FirstShopNextStep
    data class StartProduct(val draftId: String?) : FirstShopNextStep
    data class FinishProduct(val product: FirstShopReadinessProduct) : FirstShopNextStep
    data object PreviewStorefront : FirstShopNextStep
}

internal enum class ShopOrderingStatus { Hidden, NotAccepting, Accepting, ScheduledOnly }

internal fun FirstShopReadiness.shopOrderingStatus(): ShopOrderingStatus = when {
    !storefrontVisible -> ShopOrderingStatus.Hidden
    orderingStatus == "SCHEDULED_ONLY" -> ShopOrderingStatus.ScheduledOnly
    orderingStatus == "ACCEPTING_ORDERS" -> ShopOrderingStatus.Accepting
    orderingStatus == "NOT_ACCEPTING" -> ShopOrderingStatus.NotAccepting
    storeStatus == "OUTSIDE_HOURS" && storefront?.canAcceptOrders == true -> ShopOrderingStatus.ScheduledOnly
    storefront?.canAcceptOrders == true || (canAcceptOrders && products.any { it.orderable }) -> ShopOrderingStatus.Accepting
    else -> ShopOrderingStatus.NotAccepting
}

internal fun FirstShopReadiness.dashboardNextStep(localDraftId: String?): FirstShopNextStep {
    if (approvalStatus != "APPROVED") return FirstShopNextStep.AwaitApproval
    if ("STOREFRONT_HIDDEN" in requirements) return FirstShopNextStep.ReviewVisibility
    if (!storefrontProfileConfigured) return FirstShopNextStep.SetPublicProfile(canEditStorefrontProfile)
    val publishedProduct = products.firstOrNull { it.published }.takeIf { storefrontVisible && storefront != null }
    if (!storeConfigured && (!canAcceptOrders || publishedProduct != null)) {
        return FirstShopNextStep.ReviewHours(storeStatus, canAcceptOrders)
    }
    if (publishedProduct != null) {
        return if (!canAcceptOrders || products.any { it.published && it.orderable }) FirstShopNextStep.PreviewStorefront
        else FirstShopNextStep.FinishProduct(publishedProduct)
    }
    val product = products.firstOrNull { it.status != "ARCHIVED" }
    return if (product == null) FirstShopNextStep.StartProduct(localDraftId) else FirstShopNextStep.FinishProduct(product)
}

@Composable
internal fun FirstShopChecklist(
    readiness: FirstShopReadiness?,
    localDraft: CatalogProduct?,
    loading: Boolean,
    failure: ApiFailure?,
    onRefresh: () -> Unit,
    onProfile: () -> Unit,
    onStore: () -> Unit,
    onAddProduct: () -> Unit,
    onEditProduct: (String) -> Unit,
    onPreview: () -> Unit,
) {
    val step = readiness?.dashboardNextStep(localDraft?.id)
    if (!loading && failure == null && step == FirstShopNextStep.PreviewStorefront) {
        VendorCard {
            SequoOutlineButton(onClick = onPreview, modifier = Modifier.fillMaxWidth().padding(SequoDesign.CardPadding)) {
                Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.padding(end = 7.dp).size(18.dp))
                Text(appText(Res.string.first_shop_preview))
            }
        }
        return
    }

    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                failure != null -> {
                    Text(appText(Res.string.first_shop_title), style = MaterialTheme.typography.titleMedium)
                    VendorInlineError(appText(failure.userMessage))
                    TextButton(onClick = onRefresh, enabled = !loading) { Text(appText(Res.string.catalog_refresh)) }
                }
                loading || step == null -> VendorLoadingIndicator(appText(Res.string.first_shop_loading))
                else -> when (step) {
                    FirstShopNextStep.AwaitApproval -> FirstShopStep(
                        Res.string.first_shop_approval,
                        Res.string.first_shop_approval_pending,
                    )
                    FirstShopNextStep.ReviewVisibility -> FirstShopStep(
                        Res.string.first_shop_public_status,
                        Res.string.first_shop_visibility_review,
                    )
                    is FirstShopNextStep.SetPublicProfile -> FirstShopStep(
                        Res.string.first_shop_profile,
                        if (step.canEdit) Res.string.first_shop_profile_missing else Res.string.first_shop_profile_owner,
                        action = Res.string.storefront_edit.takeIf { step.canEdit },
                        onAction = onProfile,
                    )
                    is FirstShopNextStep.ReviewHours -> FirstShopStep(
                        Res.string.first_shop_availability,
                        if (step.acceptingOrders) Res.string.first_shop_review_hours else shopStatus(step.status, false),
                        action = Res.string.first_shop_review_settings,
                        onAction = onStore,
                    )
                    is FirstShopNextStep.StartProduct -> FirstShopStep(
                        Res.string.first_shop_title,
                        if (step.draftId == null) Res.string.first_shop_product_needed else Res.string.catalog_local_draft_badge,
                        action = if (step.draftId == null) Res.string.catalog_add else Res.string.catalog_resume_draft,
                        onAction = { if (step.draftId == null) onAddProduct() else onEditProduct(step.draftId) },
                    )
                    is FirstShopNextStep.FinishProduct -> FirstProductStep(step.product, onEditProduct)
                    FirstShopNextStep.PreviewStorefront -> Unit
                }
            }
        }
    }
}

@Composable
private fun FirstShopStep(
    title: StringResource,
    detail: StringResource,
    action: StringResource? = null,
    productName: String? = null,
    onAction: () -> Unit = {},
) {
    Text(appText(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    if (productName != null) Text(productName, style = MaterialTheme.typography.bodyMedium)
    Text(appText(detail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (action != null) {
        SequoActionButton(onClick = onAction, modifier = Modifier.fillMaxWidth()) { Text(appText(action)) }
    }
}

@Composable
private fun FirstProductStep(product: FirstShopReadinessProduct, onEdit: (String) -> Unit) {
    val (detail, action) = when {
        product.photoRequired && !product.photoReady -> Res.string.first_shop_photo_required to Res.string.first_shop_add_photo
        "PRICE_REQUIRED" in product.requirements -> Res.string.first_shop_price_required to Res.string.first_shop_set_price
        "OUT_OF_STOCK" in product.requirements -> Res.string.catalog_out_of_stock to Res.string.catalog_edit
        "REQUIRED_CHOICES_UNAVAILABLE" in product.requirements -> Res.string.catalog_options_unavailable to Res.string.catalog_edit
        product.canActivate -> Res.string.first_shop_product_unpublished to Res.string.first_shop_review_publication
        product.published -> Res.string.first_shop_product_unorderable to Res.string.catalog_edit
        product.status == "ACTIVE" -> Res.string.first_shop_product_hidden to Res.string.catalog_edit
        else -> Res.string.first_shop_product_unpublished to Res.string.catalog_edit
    }
    FirstShopStep(Res.string.first_shop_first_product, detail, action, product.name) { onEdit(product.productId) }
}

@Composable
internal fun PublicStorefrontPreview(
    readiness: FirstShopReadiness?,
    initialProductId: String?,
    loading: Boolean,
    failure: ApiFailure?,
    loadImage: suspend (String) -> ByteArray?,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
) {
    var productId by remember(initialProductId) { mutableStateOf(initialProductId) }
    val storefront = readiness?.storefront?.takeIf { readiness.storefrontVisible }
    val selected = storefront?.products?.firstOrNull { it.id == productId }
    val onBack: () -> Unit = { if (productId != null) productId = null else onClose() }
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeContentPadding()) {
                SequoPageHeader(
                    title = appText(if (productId != null) Res.string.first_shop_preview_product else Res.string.first_shop_preview),
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, appText(Res.string.cd_back)) }
                    },
                    actions = {
                        IconButton(onClick = onRefresh, enabled = !loading) {
                            Icon(Icons.Filled.Refresh, appText(Res.string.catalog_refresh))
                        }
                    },
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = SequoDesign.ScreenGutter),
                    verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
                ) {
                    if (loading || failure != null) item(key = "preview-progress") {
                        if (loading) VendorLoadingIndicator(appText(Res.string.first_shop_loading))
                        if (failure != null) {
                            VendorInlineError(appText(failure.userMessage))
                            if (storefront != null) Text(appText(Res.string.first_shop_cached), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    when {
                        storefront == null && !loading && failure == null -> item(key = "not-published") {
                            Text(appText(Res.string.first_shop_unpublished))
                        }
                        storefront != null && productId == null -> {
                            item(key = "storefront") { PublicStoreHeader(storefront, readiness, loadImage) }
                            items(storefront.products, key = { "public-product-${it.id}" }) { product ->
                                val revision = readiness.products.firstOrNull { it.productId == product.id }?.revision
                                PublicProductRow(product, revision, loadImage) { productId = product.id }
                            }
                        }
                        selected != null -> item(key = "product-detail-${selected.id}") {
                            val revision = readiness.products.firstOrNull { it.productId == selected.id }?.revision
                            PublicProductDetails(selected, storefront, revision, loadImage)
                        }
                        productId != null && !loading && failure == null -> item(key = "product-not-public") {
                            Text(appText(Res.string.first_shop_product_not_public))
                            TextButton(onClick = { productId = null }) { Text(appText(Res.string.first_shop_preview)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicStoreHeader(
    storefront: FirstShopPublicStorefront,
    readiness: FirstShopReadiness,
    loadImage: suspend (String) -> ByteArray?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        storefront.coverUrl?.let { url ->
            PublicImage(url, Res.string.storefront_cover, Modifier.fillMaxWidth().height(132.dp), loadImage)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            storefront.logoUrl?.let { url -> PublicImage(url, Res.string.storefront_logo, Modifier.size(52.dp), loadImage) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(storefront.name, style = MaterialTheme.typography.headlineSmall)
                storefront.area?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        storefront.description?.let { Text(it) }
        storefront.contactEmail?.let { KeyValueRow(appText(Res.string.storefront_email), it) }
        storefront.contactPhone?.let { KeyValueRow(appText(Res.string.storefront_phone), it) }
        val ordering = readiness.shopOrderingStatus()
        val status = when (ordering) {
            ShopOrderingStatus.Hidden -> Res.string.shop_orders_hidden
            ShopOrderingStatus.ScheduledOnly -> Res.string.shop_orders_scheduled
            else -> shopStatus(readiness.storeStatus, ordering == ShopOrderingStatus.Accepting)
        }
        VendorStatusBadge(appText(status),
            if (ordering == ShopOrderingStatus.Accepting) VendorStatusTone.Active else VendorStatusTone.Attention)
        ReferenceRow(Res.string.first_shop_shop_reference, storefront.publicReference)
    }
}

@Composable
private fun PublicProductRow(product: CatalogProductDto, revision: Long?, loadImage: suspend (String) -> ByteArray?, onOpen: () -> Unit) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val image = product.imageUrl ?: product.imageUrls.firstOrNull()
                PublicImage(image, Res.string.first_shop_product_image, Modifier.size(54.dp), loadImage, revision)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium)
                    Text(product.priceCfa?.formatCfa() ?: appText(Res.string.first_shop_price_required))
                }
            }
            TextButton(onClick = onOpen) { Text(appText(Res.string.first_shop_preview_product)) }
        }
    }
}

@Composable
private fun PublicProductDetails(
    product: CatalogProductDto,
    storefront: FirstShopPublicStorefront,
    revision: Long?,
    loadImage: suspend (String) -> ByteArray?,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val images = (listOfNotNull(product.imageUrl) + product.imageUrls).filter(String::isNotBlank).distinct()
        val current = images.firstOrNull()
        if (images.size <= 1) {
            PublicImage(current, Res.string.first_shop_product_image, Modifier.fillMaxWidth().height(202.dp), loadImage, revision)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(images, key = { it }) { url ->
                    PublicImage(url, Res.string.first_shop_product_image, Modifier.width(226.dp).height(190.dp), loadImage, revision)
                }
            }
        }
        Text(product.name, style = MaterialTheme.typography.headlineSmall)
        Text(product.priceCfa?.formatCfa() ?: appText(Res.string.first_shop_price_required),
            style = MaterialTheme.typography.titleLarge)
        val category = catalogCategorySummary(product.category, product.subcategory, LocalAppLanguage.current)
        if (category.isNotEmpty()) {
            KeyValueRow(appText(Res.string.catalog_category_label), category)
        }
        product.detail?.let { Text(it) }
        product.optionHint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (product.cameraVerified) {
            VendorStatusBadge(appText(Res.string.catalog_camera_verified), VendorStatusTone.Active)
        }
        val orderable = product.canAcceptOrders == true
        val orderStatus = when {
            product.outOfStock -> Res.string.catalog_out_of_stock
            orderable -> Res.string.first_shop_product_orderable
            else -> Res.string.first_shop_product_unorderable
        }
        VendorStatusBadge(appText(orderStatus), if (orderable) VendorStatusTone.Active else VendorStatusTone.Attention)
        HorizontalDivider()
        Text(storefront.name, style = MaterialTheme.typography.titleSmall)
        ReferenceRow(Res.string.first_shop_shop_reference, storefront.publicReference)
        ReferenceRow(Res.string.first_shop_product_reference, product.publicReference)
    }
}

@Composable
private fun ReferenceRow(label: StringResource, reference: String?) {
    if (!reference.isNullOrBlank()) SelectionContainer { KeyValueRow(appText(label), reference) }
}

@Composable
private fun PublicImage(
    url: String?,
    label: StringResource,
    modifier: Modifier,
    load: suspend (String) -> ByteArray?,
    revision: Long? = null,
) {
    val preview = if (url == null) PhotoPreviewState.Unavailable else rememberPhotoPreview(url to revision) { load(url) }
    Surface(modifier, shape = SequoDesign.ControlShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (preview) {
                is PhotoPreviewState.Ready -> Image(preview.bitmap, appText(label), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                PhotoPreviewState.Loading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                PhotoPreviewState.Unavailable -> Icon(Icons.Outlined.Image, appText(Res.string.first_shop_photo_unavailable))
            }
        }
    }
}

private fun shopStatus(status: String?, canAcceptOrders: Boolean): StringResource = when (status) {
    "PAUSED" -> Res.string.store_state_paused
    "NOT_ACCEPTING_ORDERS" -> Res.string.store_state_orders_paused
    "TEMPORARILY_CLOSED" -> Res.string.store_state_temporary
    "CLOSED_BY_EXCEPTION" -> Res.string.store_state_exception
    "OUTSIDE_HOURS" -> Res.string.store_state_outside
    "MERCHANT_INACTIVE" -> Res.string.store_state_inactive
    "NOT_CONFIGURED" -> if (canAcceptOrders) Res.string.store_state_open else Res.string.store_state_setup
    else -> if (canAcceptOrders) Res.string.store_state_open else Res.string.store_state_unavailable
}
