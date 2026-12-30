package dev.orestegabo.sequovendor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign

internal val VendorFormFieldShape = RoundedCornerShape(8.dp)

@Composable
internal fun VendorFieldLabel(
    label: String,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    enabled: Boolean = true,
) {
    val errorColor = MaterialTheme.colorScheme.error
    Text(
        buildAnnotatedString {
            append(label)
            if (required) withStyle(SpanStyle(color = errorColor)) { append(" *") }
        },
        modifier = modifier,
        style = MaterialTheme.typography.titleSmall,
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
    )
}

@Composable
internal fun VendorLabeledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    required: Boolean = false,
    muted: Boolean = false,
    unit: String? = null,
    placeholder: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    minLines: Int = 1,
    groupWholeAmount: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val theme = MaterialTheme.colorScheme
    val background = if (muted) theme.surfaceContainerLow else theme.surface
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = theme.surface,
        unfocusedContainerColor = background,
        disabledContainerColor = background,
        errorContainerColor = background,
        unfocusedBorderColor = theme.outlineVariant,
    )
    val singleLine = minLines == 1
    val format = if (groupWholeAmount) WholeAmountTransformation else VisualTransformation.None
    val hintColor = theme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.65f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        VendorFieldLabel(label, Modifier.clearAndSetSemantics {}, required, enabled)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.heightIn(min = SequoDesign.ControlHeight)
                .semantics { contentDescription = label },
            enabled = enabled,
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = keyboardOptions,
            visualTransformation = format,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = theme.onSurface.copy(alpha = if (enabled) 1f else 0.6f),
            ),
            cursorBrush = SolidColor(if (isError) theme.error else theme.primary),
            interactionSource = interaction,
            decorationBox = { inner ->
                OutlinedTextFieldDefaults.DecorationBox(
                    value = value,
                    innerTextField = inner,
                    enabled = enabled,
                    singleLine = singleLine,
                    visualTransformation = format,
                    interactionSource = interaction,
                    isError = isError,
                    placeholder = placeholder?.let { { Text(it, color = hintColor) } },
                    suffix = unit?.let { { Text(it, color = hintColor) } },
                    trailingIcon = trailingIcon,
                    supportingText = supportingText,
                    colors = fieldColors,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    container = {
                        OutlinedTextFieldDefaults.Container(
                            enabled = enabled,
                            isError = isError,
                            interactionSource = interaction,
                            colors = fieldColors,
                            shape = VendorFormFieldShape,
                        )
                    },
                )
            },
        )
    }
}

internal val WholeAmountTransformation = VisualTransformation { input ->
    if (input.length < 4 || input.any { it !in '0'..'9' }) {
        TransformedText(input, OffsetMapping.Identity)
    } else {
        val separators = (input.length - 1) / 3
        val originalOffsets = IntArray(input.length + 1)
        val formattedOffsets = IntArray(input.length + separators + 1)
        val formatted = buildAnnotatedString {
            input.forEachIndexed { index, digit ->
                if (index > 0 && (input.length - index) % 3 == 0) {
                    append(' ')
                    formattedOffsets[length] = index
                }
                originalOffsets[index] = length
                append(digit)
                formattedOffsets[length] = index + 1
            }
            originalOffsets[input.length] = length
        }
        TransformedText(formatted, object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = originalOffsets[offset]
            override fun transformedToOriginal(offset: Int) = formattedOffsets[offset]
        })
    }
}

@Composable
internal fun VendorFormButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val buttonModifier = modifier.heightIn(min = SequoDesign.ControlHeight)
    if (primary) {
        Button(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            shape = VendorFormFieldShape,
            contentPadding = contentPadding,
            content = content,
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            shape = VendorFormFieldShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = if (enabled) 1f else 0.55f)),
            contentPadding = contentPadding,
            content = content,
        )
    }
}
