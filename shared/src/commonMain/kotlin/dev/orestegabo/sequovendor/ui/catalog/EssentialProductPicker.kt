package dev.orestegabo.sequovendor.ui.catalog

import dev.orestegabo.sequovendor.ui.components.EmptyStateVisual
import dev.orestegabo.sequovendor.ui.components.SequoEmptyState
import dev.orestegabo.sequovendor.ui.components.VendorChip
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequo.design.SequoDesign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.core.catalog.CatalogProductReference
import dev.orestegabo.sequovendor.core.catalog.filterEssentials
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogCategory
import kotlinx.coroutines.CancellationException
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import sequovendor.shared.generated.resources.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EssentialProductPicker(load: suspend () -> List<CatalogProductReference>, taxonomy: List<CatalogCategory>, onDismiss: () -> Unit,
    onSelected: (CatalogProductReference) -> Unit) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var products by remember { mutableStateOf<List<CatalogProductReference>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    val currentLoad by rememberUpdatedState(load)
    val focusManager = LocalFocusManager.current
    LaunchedEffect(retry) {
        loading = true; failed = false
        try { products = currentLoad() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
        finally { loading = false }
    }
    val french = LocalAppLanguage.current == AppLanguage.French
    fun categoryName(key: String) = taxonomy.categoryFor(key)?.displayTitle(french) ?: key
    val referenceCategories = products.map(CatalogProductReference::category).distinct().sortedBy(::categoryName)
    val matches = remember(products, query, category) { products.filterEssentials(query, category) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).imePadding().padding(horizontal = SequoDesign.ScreenGutter),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(appText(Res.string.catalog_essentials_title), modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall)
                }
                item {
                    VendorTextField(
                        query, { query = it.take(180) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text(appText(Res.string.catalog_essentials_search)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    )
                }
                item {
                    Text(appText(Res.string.catalog_essentials_picker_hint), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!loading && !failed) item {
                    LazyRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { VendorChip(appText(Res.string.catalog_essentials_all), category == null, { category = null }) }
                        items(referenceCategories, key = { it }) { key ->
                            VendorChip(categoryName(key), category == key, { category = key })
                        }
                    }
                }
                when {
                    loading -> item { VendorLoadingIndicator(appText(Res.string.catalog_loading)) }
                    failed -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            VendorInlineError(appText(Res.string.catalog_essentials_failed),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            SequoOutlineButton(onClick = { retry++ }) { Text(appText(Res.string.catalog_refresh)) }
                        }
                    }
                    matches.isEmpty() -> item {
                        SequoEmptyState(
                            visual = EmptyStateVisual.Search,
                            title = appText(Res.string.catalog_filtered_empty_title),
                            detail = appText(Res.string.catalog_essentials_empty),
                            compact = true,
                        )
                    }
                    else -> items(matches, key = { it.id }) { reference ->
                        ListItem(
                            headlineContent = { Text(reference.name) },
                            supportingContent = { Text(categoryName(reference.category)) },
                            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                focusManager.clearFocus()
                                onSelected(reference)
                            },
                        )
                        HorizontalDivider()
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Text(appText(Res.string.catalog_editor_cancel))
            }
        }
    }
}
