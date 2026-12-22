package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.inbox_clear_search
import sequovendor.shared.generated.resources.inbox_close_search

private val InboxControlShape = RoundedCornerShape(14.dp)

@Composable
internal fun VendorInboxSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    searchLabel: String,
    searchAvailable: Boolean = true,
    actions: @Composable RowScope.() -> Unit,
) {
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val expanded = searchOpen || query.isNotBlank()
    var requestFocus by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(expanded, requestFocus, searchAvailable) {
        if (expanded && requestFocus && searchAvailable) {
            focusRequester.requestFocus()
            requestFocus = false
        }
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (searchAvailable && expanded) {
            InboxSearchField(query, onQueryChange, searchLabel, Modifier.weight(1f).focusRequester(focusRequester))
        }
        if (searchAvailable) {
            VendorInboxIconButton(
                icon = if (expanded) Icons.Filled.Close else Icons.Filled.Search,
                label = if (expanded) appText(Res.string.inbox_close_search) else searchLabel,
                onClick = {
                    if (expanded) {
                        focusManager.clearFocus()
                        onQueryChange("")
                    } else {
                        requestFocus = true
                    }
                    searchOpen = !expanded
                },
            )
        }
        actions()
    }
}

@Composable
private fun InboxSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
        singleLine = true,
        textStyle = style.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        decorationBox = { input ->
            Row(
                Modifier.heightIn(min = SequoDesign.ControlHeight)
                    .background(colors.surface, InboxControlShape)
                    .border(1.dp, if (focused) colors.primary else colors.outlineVariant, InboxControlShape)
                    .padding(start = 11.dp, end = if (query.isEmpty()) 11.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, Modifier.size(19.dp), tint = colors.onSurfaceVariant)
                Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    if (query.isEmpty()) {
                        Text(label, Modifier.clearAndSetSemantics {}, style = style, color = colors.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    input()
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, appText(Res.string.inbox_clear_search), Modifier.size(18.dp))
                    }
                }
            }
        },
    )
}

@Composable
internal fun VendorInboxIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp),
        shape = InboxControlShape,
        colors = IconButtonDefaults.outlinedIconButtonColors(
            containerColor = if (selected) colors.primaryContainer else colors.surface,
            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        ),
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Icon(icon, label, Modifier.size(21.dp))
    }
}

@Composable
internal fun VendorInboxItemIcon(icon: ImageVector, tone: VendorStatusTone? = null) {
    val colors = MaterialTheme.colorScheme
    val accent = when (tone) {
        VendorStatusTone.Attention -> colors.onTertiaryContainer
        VendorStatusTone.Critical -> colors.onErrorContainer
        VendorStatusTone.Neutral, null -> colors.onSurfaceVariant
        else -> colors.primary
    }
    val container = when (tone) {
        VendorStatusTone.Attention -> colors.tertiaryContainer
        VendorStatusTone.Critical -> colors.errorContainer
        VendorStatusTone.Neutral, null -> colors.surfaceContainerLow
        else -> colors.primaryContainer
    }
    Surface(Modifier.size(42.dp), shape = MaterialTheme.shapes.small, color = container, contentColor = accent) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(21.dp)) }
    }
}

@Composable
internal fun VendorInboxTile(
    title: String,
    metadata: String,
    status: String,
    tone: VendorStatusTone,
    icon: ImageVector,
    actionLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chevron: ImageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
    trailing: (@Composable (Modifier) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier.fillMaxWidth().heightIn(min = 84.dp)
            .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        val stackTrailing = maxWidth.value / LocalDensity.current.fontScale < 280f
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            VendorInboxItemIcon(icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (metadata.isNotBlank()) {
                    Text(metadata, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                VendorStatusBadge(status, tone)
                if (stackTrailing) trailing?.invoke(Modifier)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!stackTrailing) trailing?.invoke(Modifier.widthIn(max = 106.dp))
                Icon(chevron, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            }
        }
    }
}
