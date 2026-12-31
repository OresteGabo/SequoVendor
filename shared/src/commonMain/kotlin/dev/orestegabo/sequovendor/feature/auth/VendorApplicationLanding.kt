package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.account.VendorAccountDeletionAction
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorApplicationLanding(
    scrollState: ScrollState,
    savedStep: VendorApplicationStep?,
    busy: Boolean,
    failure: String?,
    onRetrySave: (() -> Unit)?,
    status: StringResource?,
    onContinue: () -> Unit,
    onFinishLater: (() -> Unit)?,
    onExistingShop: () -> Unit,
    onAccountChange: () -> Unit,
    onRequestAccountDeletion: (() -> Unit)? = null,
) {
    VendorApplicationPage(scrollState) {
        ApplicationLandingHeader()
        onRetrySave?.let { VendorApplicationDraftSaveError(busy, it) }

        VendorApplicationCard {
            val actionSpacing = if (savedStep == null) 10.dp else 16.dp
            Column(verticalArrangement = Arrangement.spacedBy(actionSpacing)) {
                failure?.let { OnboardingError(it) }
                savedStep?.let { SavedApplicationSummary(it) }
                ApplicationLandingActions(savedStep != null, busy, onContinue, onFinishLater)
                status?.let { VendorLoadingIndicator(appText(it)) }
            }
        }
        ApplicationLandingGuide()
        ApplicationLandingAccountActions(busy, onExistingShop, onAccountChange, onRequestAccountDeletion)
    }
}

@Composable
internal fun VendorApplicationPage(
    scrollState: ScrollState,
    topBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                if (topBar != null) Box(Modifier.padding(start = 8.dp)) { topBar() }
                Column(
                    Modifier.fillMaxWidth().verticalScroll(scrollState)
                        .padding(horizontal = SequoDesign.ScreenGutter, vertical = SequoDesign.SectionGap),
                    verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun VendorApplicationDraftSaveError(busy: Boolean, onRetrySave: () -> Unit) {
    Column {
        OnboardingError(appText(Res.string.vendor_application_draft_unavailable))
        TextButton(onClick = onRetrySave, enabled = !busy) {
            Text(appText(Res.string.vendor_application_retry_draft))
        }
    }
}

@Composable
private fun ApplicationLandingHeader() {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                appText(Res.string.vendor_application_form_title),
                modifier = Modifier.semantics { heading() },
                color = colors.onBackground,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                appText(Res.string.vendor_application_landing_intro),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Image(
            painterResource(Res.drawable.vendor_sticker_shop_setup),
            contentDescription = null,
            modifier = Modifier.size(width = 96.dp, height = 82.dp),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun ApplicationLandingActions(
    hasDraft: Boolean,
    busy: Boolean,
    onContinue: () -> Unit,
    onFinishLater: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val shape = SequoDesign.ControlShape
    Button(
        onClick = onContinue,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight),
        shape = shape,
    ) {
        ApplicationLandingLinkLabel(
            if (hasDraft) Res.string.vendor_application_resume else Res.string.vendor_application_landing_start,
        )
    }
    if (!hasDraft && onFinishLater != null) {
        OutlinedButton(
            onClick = onFinishLater,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight),
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.surfaceContainerLow,
                contentColor = colors.primary,
            ),
            border = BorderStroke(
                1.dp,
                if (busy) colors.outlineVariant.copy(alpha = 0.55f) else colors.outlineVariant,
            ),
        ) {
            Text(appText(Res.string.vendor_application_finish_later), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SavedApplicationSummary(step: VendorApplicationStep) {
    val colors = MaterialTheme.colorScheme
    val currentStep = step.ordinal + 1
    val stepCount = VendorApplicationStep.entries.size
    val position = appText(Res.string.vendor_application_step_position)
        .replace("{current}", currentStep.toString())
        .replace("{total}", stepCount.toString())

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ApplicationLandingIcon(Icons.Outlined.EditNote)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "$position · ${appText(step.appearance().title)}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).background(colors.onSurfaceVariant.copy(alpha = 0.65f), CircleShape))
                    Text(
                        appText(Res.string.vendor_application_draft_saved),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        // The text above already exposes the step to accessibility services.
        val track = lerp(colors.primaryContainer, colors.outlineVariant, 0.35f)
        Box(Modifier.fillMaxWidth().height(8.dp).background(track, CircleShape)) {
            Spacer(
                Modifier.fillMaxWidth(currentStep.toFloat() / stepCount)
                    .fillMaxHeight().background(colors.primary, CircleShape),
            )
        }
    }
}

@Composable
private fun ApplicationLandingGuide() {
    VendorApplicationCard {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                appText(Res.string.vendor_application_landing_guide_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            ApplicationLandingInfo(
                Icons.Outlined.Storefront,
                appText(Res.string.vendor_application_landing_prepare_title),
                Res.string.vendor_application_landing_prepare_detail,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ApplicationLandingInfo(
                Icons.AutoMirrored.Outlined.FactCheck,
                appText(Res.string.vendor_application_landing_review_title),
                Res.string.vendor_application_landing_review_detail,
            )
        }
    }
}

@Composable
internal fun VendorApplicationCard(
    contentPadding: Dp = SequoDesign.CardPadding,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SequoDesign.CardShape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .8f)),
        shadowElevation = 1.dp,
    ) {
        Box(Modifier.padding(contentPadding)) { content() }
    }
}

@Composable
private fun ApplicationLandingInfo(icon: ImageVector, title: String, description: StringResource) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ApplicationLandingIcon(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(appText(description), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ApplicationLandingIcon(icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(40.dp).background(colors.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp), tint = colors.onPrimaryContainer)
    }
}

@Composable
private fun ApplicationLandingAccountActions(
    busy: Boolean,
    onExistingShop: () -> Unit,
    onAccountChange: () -> Unit,
    onRequestAccountDeletion: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextButton(
            onClick = onExistingShop,
            enabled = !busy,
            shape = CircleShape,
            colors = ButtonDefaults.textButtonColors(
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ),
        ) {
            ApplicationLandingLinkLabel(Res.string.vendor_application_existing_action)
        }
        VendorApplicationSwitchAccount(busy, onAccountChange)
        VendorAccountDeletionAction(onRequestAccountDeletion, enabled = !busy)
    }
}

@Composable
internal fun VendorApplicationSwitchAccount(busy: Boolean, onAccountChange: () -> Unit) {
    TextButton(
        onClick = onAccountChange,
        enabled = !busy,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
    ) {
        Text(appText(Res.string.auth_use_another_account), textAlign = TextAlign.Center)
    }
}

@Composable
private fun RowScope.ApplicationLandingLinkLabel(label: StringResource) {
    Text(
        appText(label),
        modifier = Modifier.weight(1f, fill = false),
        textAlign = TextAlign.Center,
    )
    Icon(
        Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = null,
        modifier = Modifier.padding(start = 8.dp).size(18.dp),
    )
}
