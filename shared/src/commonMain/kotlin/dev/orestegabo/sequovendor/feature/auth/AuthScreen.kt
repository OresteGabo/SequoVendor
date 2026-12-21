package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequo.design.sequoBrandSymbolPainter
import dev.orestegabo.sequovendor.core.designsystem.component.SequoShapes
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.support.SellerSupportLink
import dev.orestegabo.sequovendor.ui.support.SellerSupportPage
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun AuthScreen(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    busy: Boolean,
    signingIn: Boolean,
    onGoogleLogin: () -> Unit,
    onAppleLogin: (() -> Unit)?,
    onLocalTestAccountsClick: (() -> Unit)?,
    authenticationNotice: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(
        modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(colors.primaryContainer.copy(alpha = 0.60f), colors.background)),
        ).safeContentPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val contentHeight = maxHeight
        val artworkHeight = (contentHeight * 0.28f).coerceIn(112.dp, 218.dp)
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = contentHeight)
                .padding(horizontal = SequoDesign.ScreenGutter, vertical = SequoDesign.SectionGap),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val openFixtureAccounts = onLocalTestAccountsClick?.takeUnless { busy }
                    val fixtureLabel = appText(Res.string.auth_local_test_accounts)
                    val mark = Modifier.size(60.dp)
                    SequoMark(
                        if (openFixtureAccounts == null) mark else mark
                            .pointerInput(openFixtureAccounts) {
                                detectTapGestures(onLongPress = { openFixtureAccounts() })
                            }
                            .semantics {
                                customActions = listOf(CustomAccessibilityAction(fixtureLabel) {
                                    openFixtureAccounts()
                                    true
                                })
                            },
                    )
                    LanguageFlagSwitch(language, onLanguageChange, Modifier.weight(1f, fill = false))
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        appText(Res.string.auth_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        appText(Res.string.auth_seller_sign_in_detail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            Image(
                painterResource(Res.drawable.onboarding_save_time),
                contentDescription = null,
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .padding(vertical = 16.dp).widthIn(max = 320.dp).fillMaxWidth().height(artworkHeight),
                contentScale = ContentScale.Fit,
            )

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                authenticationNotice?.let {
                    VendorInlineError(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                if (signingIn) {
                    Text(
                        appText(Res.string.auth_signing_in),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                ProviderAction(Res.string.auth_continue_google, !busy, onGoogleLogin) {
                    Icon(GoogleIcon, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(22.dp))
                }
                onAppleLogin?.let { signIn ->
                    ProviderAction(Res.string.auth_continue_apple, !busy, signIn) {
                        Icon(AppleIcon, contentDescription = null, modifier = Modifier.size(22.dp))
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    SellerSupportLink(SellerSupportPage.Terms)
                    SellerSupportLink(SellerSupportPage.Privacy)
                }
            }
        }
    }
}

@Composable
private fun ProviderAction(
    label: StringResource,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    SequoOutlineButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
        icon()
        Spacer(Modifier.width(10.dp))
        Text(appText(label), textAlign = TextAlign.Center)
    }
}

@Composable
private fun LanguageFlagSwitch(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val next = if (language == AppLanguage.English) AppLanguage.French else AppLanguage.English
    TextButton(onClick = { onLanguageChange(next) }, modifier = modifier.heightIn(min = SequoDesign.ControlHeight)) {
        FlagIcon(if (next == AppLanguage.French) LanguageFlag.French else LanguageFlag.British)
        Spacer(Modifier.width(8.dp))
        Text(appText(if (next == AppLanguage.French) Res.string.auth_language_to_french else Res.string.auth_language_to_english))
    }
}

@Composable
private fun SequoMark(modifier: Modifier = Modifier) {
    Image(
        painter = sequoBrandSymbolPainter(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}

@Composable
private fun FlagIcon(
    flag: LanguageFlag,
) {
    Canvas(
        modifier = Modifier
            .size(width = 22.dp, height = 16.dp)
            .clip(SequoShapes.Small),
    ) {
        when (flag) {
            LanguageFlag.French -> {
                drawRect(Color(0xFF1B3F8B), size = Size(size.width / 3f, size.height))
                drawRect(
                    Color.White,
                    topLeft = Offset(size.width / 3f, 0f),
                    size = Size(size.width / 3f, size.height),
                )
                drawRect(
                    Color(0xFFE23D3D),
                    topLeft = Offset(size.width * 2f / 3f, 0f),
                    size = Size(size.width / 3f, size.height),
                )
            }
            LanguageFlag.British -> {
                drawRect(Color(0xFF163B7A))
                drawLine(
                    color = Color.White,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = 5.dp.toPx(),
                )
                drawLine(
                    color = Color.White,
                    start = Offset(size.width, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = 5.dp.toPx(),
                )
                drawLine(
                    color = Color(0xFFC8102E),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
                drawLine(
                    color = Color(0xFFC8102E),
                    start = Offset(size.width, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
                drawRect(
                    Color.White,
                    topLeft = Offset(size.width / 2f - 2.5.dp.toPx(), 0f),
                    size = Size(5.dp.toPx(), size.height),
                )
                drawRect(
                    Color.White,
                    topLeft = Offset(0f, size.height / 2f - 2.5.dp.toPx()),
                    size = Size(size.width, 5.dp.toPx()),
                )
                drawRect(
                    Color(0xFFC8102E),
                    topLeft = Offset(size.width / 2f - 1.4.dp.toPx(), 0f),
                    size = Size(2.8.dp.toPx(), size.height),
                )
                drawRect(
                    Color(0xFFC8102E),
                    topLeft = Offset(0f, size.height / 2f - 1.4.dp.toPx()),
                    size = Size(size.width, 2.8.dp.toPx()),
                )
            }
        }
    }
}

private enum class LanguageFlag {
    French,
    British,
}

private val GoogleIcon: ImageVector
    get() {
        if (_googleIcon != null) {
            return _googleIcon!!
        }
        _googleIcon = ImageVector.Builder(
            name = "Brand.Google",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color(0xFF4285F4))) {
                moveTo(23.49f, 12.27f)
                curveTo(23.49f, 11.48f, 23.42f, 10.73f, 23.3f, 10f)
                horizontalLineTo(12f)
                verticalLineTo(14.51f)
                horizontalLineTo(18.47f)
                curveTo(18.19f, 15.96f, 17.36f, 17.19f, 16.11f, 18.02f)
                verticalLineTo(20.95f)
                horizontalLineTo(19.89f)
                curveTo(22.09f, 18.92f, 23.49f, 15.93f, 23.49f, 12.27f)
                close()
            }
            path(fill = SolidColor(Color(0xFF34A853))) {
                moveTo(12f, 24f)
                curveTo(15.24f, 24f, 17.95f, 22.93f, 19.89f, 20.95f)
                lineTo(16.11f, 18.02f)
                curveTo(15.06f, 18.72f, 13.72f, 19.13f, 12f, 19.13f)
                curveTo(8.87f, 19.13f, 6.22f, 17.02f, 5.27f, 14.18f)
                horizontalLineTo(1.36f)
                verticalLineTo(17.2f)
                curveTo(3.29f, 21.04f, 7.26f, 24f, 12f, 24f)
                close()
            }
            path(fill = SolidColor(Color(0xFFFBBC05))) {
                moveTo(5.27f, 14.18f)
                curveTo(5.03f, 13.48f, 4.9f, 12.74f, 4.9f, 12f)
                curveTo(4.9f, 11.26f, 5.03f, 10.52f, 5.27f, 9.82f)
                verticalLineTo(6.8f)
                horizontalLineTo(1.36f)
                curveTo(0.57f, 8.38f, 0.11f, 10.14f, 0.11f, 12f)
                curveTo(0.11f, 13.86f, 0.57f, 15.62f, 1.36f, 17.2f)
                lineTo(5.27f, 14.18f)
                close()
            }
            path(fill = SolidColor(Color(0xFFEA4335))) {
                moveTo(12f, 4.87f)
                curveTo(13.76f, 4.87f, 15.35f, 5.48f, 16.59f, 6.67f)
                lineTo(19.97f, 3.29f)
                curveTo(17.94f, 1.4f, 15.23f, 0f, 12f, 0f)
                curveTo(7.26f, 0f, 3.29f, 2.96f, 1.36f, 6.8f)
                lineTo(5.27f, 9.82f)
                curveTo(6.22f, 6.98f, 8.87f, 4.87f, 12f, 4.87f)
                close()
            }
        }.build()
        return _googleIcon!!
    }

private var _googleIcon: ImageVector? = null

private val AppleIcon: ImageVector
    get() {
        if (_appleIcon != null) {
            return _appleIcon!!
        }
        _appleIcon = ImageVector.Builder(
            name = "Brand.Apple",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17.05f, 12.54f)
                curveTo(17.02f, 9.95f, 19.16f, 8.71f, 19.25f, 8.65f)
                curveTo(18.04f, 6.88f, 16.17f, 6.64f, 15.53f, 6.62f)
                curveTo(13.96f, 6.46f, 12.44f, 7.56f, 11.64f, 7.56f)
                curveTo(10.83f, 7.56f, 9.61f, 6.64f, 8.29f, 6.67f)
                curveTo(6.59f, 6.7f, 5.0f, 7.69f, 4.13f, 9.25f)
                curveTo(2.33f, 12.36f, 3.67f, 16.94f, 5.39f, 19.45f)
                curveTo(6.25f, 20.67f, 7.25f, 22.04f, 8.55f, 21.99f)
                curveTo(9.82f, 21.94f, 10.3f, 21.18f, 11.84f, 21.18f)
                curveTo(13.37f, 21.18f, 13.82f, 21.99f, 15.15f, 21.96f)
                curveTo(16.52f, 21.94f, 17.38f, 20.73f, 18.21f, 19.49f)
                curveTo(19.2f, 18.08f, 19.6f, 16.68f, 19.62f, 16.61f)
                curveTo(19.58f, 16.59f, 17.08f, 15.63f, 17.05f, 12.54f)
                close()
                moveTo(14.5f, 4.95f)
                curveTo(15.2f, 4.09f, 15.67f, 2.93f, 15.54f, 1.75f)
                curveTo(14.53f, 1.8f, 13.27f, 2.45f, 12.54f, 3.29f)
                curveTo(11.89f, 4.04f, 11.31f, 5.25f, 11.47f, 6.38f)
                curveTo(12.61f, 6.47f, 13.77f, 5.79f, 14.5f, 4.95f)
                close()
            }
        }.build()
        return _appleIcon!!
    }

private var _appleIcon: ImageVector? = null
