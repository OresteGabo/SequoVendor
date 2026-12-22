package dev.orestegabo.sequovendor.ui.moderation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.moderation.VendorModerationCase
import dev.orestegabo.sequovendor.core.moderation.VendorModerationSnapshot
import dev.orestegabo.sequovendor.core.moderation.VendorShopSuspension
import dev.orestegabo.sequovendor.core.store.storeLocalTimestamp
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.support.SellerSupportLink
import dev.orestegabo.sequovendor.ui.support.SellerSupportPage
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorAccountSuspended(onBack: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(SequoDesign.ScreenGutter),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            Text(
                appText(Res.string.vendor_moderation_global_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(appText(Res.string.vendor_moderation_global_body))
            SellerSupportLink(SellerSupportPage.Contact)
            TextButton(onClick = onBack) { Text(appText(Res.string.vendor_moderation_back_signin)) }
        }
    }
}

@Composable
internal fun VendorModerationBanner(
    snapshot: VendorModerationSnapshot,
    timeZone: String,
    onOpen: () -> Unit,
) {
    val suspension = snapshot.suspension
    val hasOpenNotice = snapshot.cases.any { it.status == "AWAITING_VENDOR" || it.status == "OPEN" }
    if (suspension == null && !hasOpenNotice) return
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = if (suspension == null) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            if (suspension != null) {
                Text(
                    appText(Res.string.vendor_moderation_shop_suspended),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "${appText(Res.string.vendor_moderation_ends)} · ${moderationDate(suspension.endsAt, timeZone)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(appText(Res.string.vendor_moderation_overview_pending), style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onOpen) { Text(appText(Res.string.vendor_moderation_open)) }
        }
    }
}

@Composable
internal fun VendorModerationContent(
    state: VendorModerationState,
    timeZone: String,
    isOwner: Boolean,
    onRefresh: () -> Unit,
    onReply: (VendorModerationCase) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(
            start = SequoDesign.ScreenGutter,
            end = SequoDesign.ScreenGutter,
            bottom = SequoDesign.SectionGap,
        ),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        item("summary") {
            Column {
                Text(appText(Res.string.vendor_moderation_overview))
                TextButton(onClick = onRefresh, enabled = !state.loading) {
                    Text(appText(if (state.loading) Res.string.vendor_moderation_loading else Res.string.vendor_moderation_refresh))
                }
                if (state.loadFailure != null) {
                    VendorInlineError(appText(Res.string.vendor_moderation_load_error))
                    SellerSupportLink(SellerSupportPage.Contact)
                } else if (snapshot?.cases?.isEmpty() == true && snapshot.suspension == null) {
                    Text(appText(Res.string.vendor_moderation_empty))
                }
            }
        }
        snapshot?.suspension?.let { suspension ->
            item("suspension") { SuspensionCard(suspension, timeZone) }
        }
        items(snapshot?.cases.orEmpty(), key = { "case-${it.id}" }) { case ->
            ModerationCaseCard(case, state, timeZone, isOwner, onReply)
        }
    }
}

@Composable
private fun SuspensionCard(suspension: VendorShopSuspension, timeZone: String) {
    VendorCard {
        Column(
            Modifier.padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                appText(Res.string.vendor_moderation_shop_suspended),
                Modifier.semantics { heading() },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(appText(Res.string.vendor_moderation_reason), style = MaterialTheme.typography.labelLarge)
            Text(suspension.reason)
            Text(appText(Res.string.vendor_moderation_ends), style = MaterialTheme.typography.labelLarge)
            Text(moderationDate(suspension.endsAt, timeZone))
            Text(appText(Res.string.vendor_moderation_shop_effect))
            Text(appText(Res.string.vendor_moderation_details))
            SellerSupportLink(SellerSupportPage.Contact)
        }
    }
}

@Composable
private fun ModerationCaseCard(
    case: VendorModerationCase,
    state: VendorModerationState,
    timeZone: String,
    isOwner: Boolean,
    onReply: (VendorModerationCase) -> Unit,
) {
    VendorCard {
        Column(
            Modifier.padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                appText(when (case.status) {
                    "AWAITING_VENDOR" -> Res.string.vendor_moderation_awaiting
                    "RESOLVED" -> Res.string.vendor_moderation_resolved
                    else -> Res.string.vendor_moderation_open_case
                }),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "${appText(Res.string.vendor_moderation_case_ref)} · ${case.id}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (entry in case.entries) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(appText(moderationEntryLabel(entry.kind)), style = MaterialTheme.typography.titleSmall)
                    Text(
                        moderationDate(entry.createdAt, timeZone),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(entry.message)
                    entry.endsAt?.let {
                        Text(
                            "${appText(Res.string.vendor_moderation_ends)} · ${moderationDate(it, timeZone)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            state.replyFailures[case.id]?.let {
                val label = if (it.statusCode == 409) Res.string.vendor_moderation_conflict else it.userMessage
                VendorInlineError(appText(label))
            }
            if (state.sentCases[case.id] == true && case.status != "AWAITING_VENDOR") {
                Text(
                    appText(Res.string.vendor_moderation_sent),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (isOwner && case.canReply) {
                val draft = state.drafts[case.id].orEmpty()
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= ModerationReplyLimit) state.drafts[case.id] = it },
                    label = { Text(appText(Res.string.vendor_moderation_reply)) },
                    supportingText = { Text("${draft.length} / $ModerationReplyLimit") },
                    enabled = state.sendingCase != case.id,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onReply(case) },
                    enabled = draft.isNotBlank() && state.sendingCase == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(appText(if (state.sendingCase == case.id) Res.string.vendor_moderation_sending else Res.string.vendor_moderation_send))
                }
            } else if (!isOwner && case.status == "AWAITING_VENDOR") {
                Text(appText(Res.string.vendor_moderation_owner_reply), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun moderationDate(instant: String, timeZone: String): String =
    storeLocalTimestamp(instant, timeZone)?.let { "$it · $timeZone" } ?: instant

private fun moderationEntryLabel(kind: String): StringResource = when (kind) {
    "REQUEST_EXPLANATION" -> Res.string.vendor_moderation_entry_request_explanation
    "WARN" -> Res.string.vendor_moderation_entry_warn
    "SUSPEND" -> Res.string.vendor_moderation_entry_suspend
    "LIFT_SUSPENSION" -> Res.string.vendor_moderation_entry_lift_suspension
    "VENDOR_REPLY" -> Res.string.vendor_moderation_entry_vendor_reply
    "RESOLVE" -> Res.string.vendor_moderation_entry_resolve
    else -> Res.string.vendor_moderation_entry_update
}
