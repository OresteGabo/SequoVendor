package dev.orestegabo.sequovendor.ui.returns

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.core.activity.MerchantReturnIssue
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import kotlinx.coroutines.launch
import sequovendor.shared.generated.resources.*
import kotlin.uuid.Uuid

private const val MaxNoteLength = 600
private val noteLineBreak = Regex("[\\r\\n\\t]+")

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
@Composable
internal fun ReturnIssueDialog(
    item: MerchantReturnSnapshot,
    onDismiss: () -> Unit,
    onSubmit: suspend (note: String, idempotencyKey: String) -> ApiResult<MerchantReturnIssue>,
) {
    var note by rememberSaveable(item.id) { mutableStateOf("") }
    var previousNote by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var retryKey by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var busy by remember(item.id) { mutableStateOf(false) }
    var failure by remember(item.id) { mutableStateOf<ApiFailure?>(null) }
    val receipt = item.issueReport
    val scope = rememberCoroutineScope()
    val normalizedNote = note.trim().replace(noteLineBreak, " ")
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(appText(if (receipt == null) Res.string.returns_report_issue else Res.string.returns_issue_recorded)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectionContainer { KeyValueRow(appText(Res.string.returns_reference), item.displayReference) }
                SelectionContainer { KeyValueRow(appText(Res.string.order_id), item.displayOrderReference) }
                if (receipt == null) {
                    Text(appText(Res.string.returns_issue_intro))
                    VendorTextField(
                        value = note,
                        onValueChange = { note = it.take(MaxNoteLength) },
                        label = { Text(appText(Res.string.returns_issue_note)) },
                        supportingText = { Text(appText(Res.string.returns_issue_note_limit)) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    failure?.let { VendorInlineError(appText(it.userMessage)) }
                } else {
                    SelectionContainer { KeyValueRow(appText(Res.string.returns_issue_reference), receipt.id) }
                    Text(appText(Res.string.returns_issue_received))
                }
            }
        },
        confirmButton = {
            if (receipt == null) {
                TextButton(
                    enabled = normalizedNote.isNotEmpty() && !busy,
                    onClick = {
                        val key = retryKey?.takeIf { previousNote == normalizedNote } ?: Uuid.random().toString()
                        retryKey = key
                        previousNote = normalizedNote
                        failure = null
                        busy = true
                        scope.launch {
                            try {
                                when (val result = onSubmit(normalizedNote, key)) {
                                    is ApiResult.Success -> Unit
                                    is ApiResult.Failure -> failure = result.error
                                }
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { Text(appText(if (busy) Res.string.returns_issue_sending else Res.string.returns_issue_send)) }
            } else {
                TextButton(onClick = onDismiss) { Text(appText(Res.string.returns_issue_done)) }
            }
        },
        dismissButton = {
            if (receipt == null) {
                TextButton(onClick = onDismiss, enabled = !busy) { Text(appText(Res.string.catalog_editor_cancel)) }
            }
        },
    )
}
