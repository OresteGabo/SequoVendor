package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.sequoBrandSymbolPainter
import dev.orestegabo.sequovendor.core.designsystem.component.Package2
import dev.orestegabo.sequovendor.core.designsystem.component.SequoShapes
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.support.SellerSupportLink
import dev.orestegabo.sequovendor.ui.support.SellerSupportPage
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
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
    testAccountsAvailable: suspend () -> Boolean,
    onTestAccountLogin: suspend (String, String) -> Unit,
    onLocalTestAccountsClick: (() -> Unit)?,
    authenticationNotice: String?,
    modifier: Modifier = Modifier,
    applicantSignInRequired: Boolean = false,
    approvedApplication: Boolean = false,
    onBackToApplication: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val sessionChanged = appText(Res.string.onboarding_session_changed)

    Box(
        modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(colors.primaryContainer.copy(alpha = 0.86f), colors.background, colors.surfaceContainerLow),
            ),
        ),
    ) {
        AuthBackgroundIcons()
        BoxWithConstraints(Modifier.fillMaxSize().safeContentPadding(), contentAlignment = Alignment.TopCenter) {
            val contentHeight = maxHeight
            Column(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).heightIn(min = contentHeight)
                    .padding(horizontal = SequoDesign.ScreenGutter, vertical = 22.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                AuthBrandBar(
                    language = language,
                    onLanguageChange = onLanguageChange,
                    openFixtureAccounts = onLocalTestAccountsClick?.takeUnless { busy },
                )
                if (applicantSignInRequired) {
                    VendorApplicationCard {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                appText(Res.string.vendor_application_sign_in_again),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                if (approvedApplication) appText(Res.string.vendor_application_approved_reconnect)
                                else sessionChanged,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                            if (onBackToApplication != null) {
                                TextButton(onClick = onBackToApplication, enabled = !busy) {
                                    Text(appText(Res.string.vendor_application_reconnect_back))
                                }
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth()) {
                    if (!applicantSignInRequired) {
                        SellerWelcomePager()
                        Spacer(Modifier.height(24.dp))
                    }
                    SellerSignInActions(
                        showTitle = !applicantSignInRequired,
                        busy = busy,
                        signingIn = signingIn,
                        onGoogleLogin = onGoogleLogin,
                        onAppleLogin = onAppleLogin,
                        testAccountsAvailable = testAccountsAvailable,
                        onTestAccountLogin = onTestAccountLogin,
                        authenticationNotice = authenticationNotice.takeUnless {
                            applicantSignInRequired && it == sessionChanged
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthBrandBar(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    openFixtureAccounts: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val mark = Modifier.size(82.dp)
        val fixtureLabel = appText(Res.string.auth_local_test_accounts)
        Image(
            painter = sequoBrandSymbolPainter(),
            contentDescription = appText(Res.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = if (openFixtureAccounts == null) mark else mark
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
        LanguageFlagSwitch(language, onLanguageChange)
    }
}

private data class SellerWelcomeSlide(
    val title: StringResource,
    val subtitle: StringResource,
    val illustration: DrawableResource,
)

private val sellerWelcomeSlides = listOf(
    SellerWelcomeSlide(
        Res.string.vendor_welcome_shop_title,
        Res.string.vendor_welcome_shop_detail,
        Res.drawable.vendor_sticker_shop_setup,
    ),
    SellerWelcomeSlide(
        Res.string.vendor_welcome_catalog_title,
        Res.string.vendor_welcome_catalog_detail,
        Res.drawable.vendor_sticker_catalog,
    ),
    SellerWelcomeSlide(
        Res.string.vendor_welcome_orders_title,
        Res.string.vendor_welcome_orders_detail,
        Res.drawable.vendor_sticker_handoff,
    ),
)

@Composable
private fun SellerWelcomePager() {
    val colors = MaterialTheme.colorScheme
    val pagerState = rememberPagerState(pageCount = { sellerWelcomeSlides.size })
    val scope = rememberCoroutineScope()
    val page = pagerState.settledPage
    val position = appText(Res.string.onboarding_slide_position)
        .replace("{current}", (page + 1).toString())
        .replace("{total}", sellerWelcomeSlides.size.toString())

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalPager(pagerState, Modifier.fillMaxWidth(), pageSpacing = 14.dp) { index ->
            val slide = sellerWelcomeSlides[index]
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(
                    painterResource(slide.illustration),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().height(166.dp).padding(bottom = 8.dp),
                    contentScale = ContentScale.Fit,
                )
                Text(
                    appText(slide.title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    appText(slide.subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    minLines = 2,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                enabled = page > 0 && !pagerState.isScrollInProgress,
                onClick = { scope.launch { pagerState.animateScrollToPage(page - 1) } },
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, appText(Res.string.onboarding_previous_slide))
            }
            Row(
                Modifier.padding(horizontal = 10.dp).semantics { contentDescription = position },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sellerWelcomeSlides.indices.forEach { index ->
                    val selected = index == page
                    Box(
                        Modifier.size(width = if (selected) 22.dp else 8.dp, height = 8.dp)
                            .background(
                                if (selected) colors.primary else colors.outline.copy(alpha = 0.45f),
                                SequoShapes.IconCapsule,
                            ),
                    )
                }
            }
            IconButton(
                enabled = page < sellerWelcomeSlides.lastIndex && !pagerState.isScrollInProgress,
                onClick = { scope.launch { pagerState.animateScrollToPage(page + 1) } },
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, appText(Res.string.onboarding_next_slide))
            }
        }
    }
}

@Composable
private fun SellerSignInActions(
    showTitle: Boolean,
    busy: Boolean,
    signingIn: Boolean,
    onGoogleLogin: () -> Unit,
    onAppleLogin: (() -> Unit)?,
    testAccountsAvailable: suspend () -> Boolean,
    onTestAccountLogin: suspend (String, String) -> Unit,
    authenticationNotice: String?,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showTitle) {
            Text(
                appText(Res.string.auth_title),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
        }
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
        TestAccountLoginEntry(
            available = testAccountsAvailable,
            onSignIn = onTestAccountLogin,
            modifier = Modifier.fillMaxWidth(),
            canOpen = !busy,
        )
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                appText(Res.string.auth_terms_prefix),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                SellerSupportLink(SellerSupportPage.Terms)
                SellerSupportLink(SellerSupportPage.Privacy)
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
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight),
        shape = SequoDesign.ControlShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.surface,
            contentColor = colors.onSurface,
            disabledContainerColor = colors.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, colors.outlineVariant),
        enabled = enabled,
    ) {
        icon()
        Spacer(Modifier.width(10.dp))
        Text(appText(label), textAlign = TextAlign.Center)
    }
}

@Composable
private fun LanguageFlagSwitch(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val useEnglish = language == AppLanguage.English
    val next = if (useEnglish) AppLanguage.French else AppLanguage.English
    val label = appText(if (useEnglish) Res.string.auth_language_to_french else Res.string.auth_language_to_english)

    Surface(
        modifier = Modifier.size(width = 84.dp, height = 48.dp).semantics {
            contentDescription = label
            role = Role.Button
        },
        onClick = { onLanguageChange(next) },
        shape = SequoShapes.NavItem,
        color = colors.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Box(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            contentAlignment = if (useEnglish) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    FlagIcon(LanguageFlag.French, Modifier.alpha(0.40f))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    FlagIcon(LanguageFlag.British, Modifier.alpha(0.40f))
                }
            }
            Surface(
                modifier = Modifier.size(36.dp),
                shape = SequoShapes.IconCapsule,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.34f)),
                shadowElevation = 2.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    FlagIcon(if (useEnglish) LanguageFlag.British else LanguageFlag.French)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.AuthBackgroundIcons() {
    val colors = MaterialTheme.colorScheme
    Icon(
        Icons.Filled.Package2,
        contentDescription = null,
        tint = colors.primary.copy(alpha = 0.11f),
        modifier = Modifier.align(Alignment.TopEnd).offset(x = 28.dp, y = 88.dp).rotate(14f).size(132.dp),
    )
    Icon(
        Icons.Filled.QrCodeScanner,
        contentDescription = null,
        tint = colors.tertiary.copy(alpha = 0.13f),
        modifier = Modifier.align(Alignment.CenterStart).offset(x = (-26).dp, y = (-40).dp).rotate(-12f).size(92.dp),
    )
    Icon(
        Icons.Filled.Lock,
        contentDescription = null,
        tint = colors.primary.copy(alpha = 0.08f),
        modifier = Modifier.align(Alignment.BottomEnd).offset(x = 30.dp, y = (-130).dp).rotate(-10f).size(116.dp),
    )
}

@Composable
private fun FlagIcon(
    flag: LanguageFlag,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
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

internal val GoogleIcon: ImageVector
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

internal val AppleIcon: ImageVector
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
