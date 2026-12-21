package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.auth.CurrentUser
import dev.orestegabo.sequovendor.core.auth.VendorApplicationCorrection
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationProgress
import dev.orestegabo.sequovendor.core.auth.VendorApplicationState
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStatus
import dev.orestegabo.sequovendor.core.auth.belongsTo
import dev.orestegabo.sequovendor.core.auth.correctionProgress
import dev.orestegabo.sequovendor.core.auth.correctionSteps
import dev.orestegabo.sequovendor.core.auth.rememberVendorApplicationDraftStore
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import dev.orestegabo.sequovendor.ui.navigation.VendorBackHandler
import kotlinx.coroutines.CancellationException
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import sequovendor.shared.generated.resources.*

@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun VendorOnboardingContent(
    user: CurrentUser,
    application: VendorApplicationStatus?,
    isChecking: Boolean,
    isSubmitting: Boolean,
    failure: String?,
    onRefresh: () -> Unit,
    onSubmit: (VendorApplicationDraft, VendorApplicationCorrection?) -> Unit,
    onAccountChange: () -> Unit,
    onSignInAgain: () -> Unit,
    rejectedCorrectionKey: String? = null,
) {
    val correctionProgress = application?.correctionProgress()
    val correction = correctionProgress?.correction
    val isCorrection = correction != null
    val stepOrder = if (isCorrection) requireNotNull(application).correctionSteps() + VendorApplicationStep.REVIEW
        else VendorApplicationStep.entries
    var existingShop by rememberSaveable(user.id, correction) { mutableStateOf(false) }
    var awaitingApplicationStart by rememberSaveable(user.id) { mutableStateOf(true) }
    val store = rememberVendorApplicationDraftStore(user.id, NetworkConfig.BaseUrl, correction)
    val initialProgress = remember(user.id) {
        VendorApplicationProgress(
            VendorApplicationDraft(
                displayName = user.backendDisplayName?.takeIf(String::isNotBlank) ?: user.name.orEmpty(),
                businessName = "",
                city = "",
                neighborhood = "",
                acknowledged = false,
            ),
        )
    }
    val defaultProgress = correctionProgress ?: initialProgress
    var progress by remember(user.id, correction) { mutableStateOf<VendorApplicationProgress?>(null) }
    var savedProgress by remember(user.id, correction) { mutableStateOf<VendorApplicationProgress?>(null) }
    var destination by remember(user.id, correction) { mutableStateOf<VendorApplicationProgress?>(null) }
    var submitAfterSave by remember(user.id, correction) { mutableStateOf(false) }
    var loadFailed by remember(user.id, correction) { mutableStateOf(false) }
    var saveFailed by remember(user.id, correction) { mutableStateOf(false) }
    var loadAttempt by remember(user.id, correction) { mutableStateOf(0) }
    var saveAttempt by remember(user.id, correction) { mutableStateOf(0) }
    val busy = isChecking || isSubmitting || destination != null
    val canApply = isCorrection || application?.let { it.state == VendorApplicationState.NEW && it.contactAvailable } == true
    val provisioned = application?.state == VendorApplicationState.ALREADY_PROVISIONED
    val showExistingShop = existingShop || provisioned
    val current = progress
    val showLanding = !showExistingShop && canApply && !isCorrection && current != null &&
        (awaitingApplicationStart || current.paused)
    val review = application?.takeUnless {
        showExistingShop || it.state == VendorApplicationState.NEW || (isCorrection && current?.paused == false)
    }
    val confirmed = application?.state?.let { it != VendorApplicationState.NEW && it != VendorApplicationState.ACTION_NEEDED } == true
    val scrollState = key(user.id, correction, showExistingShop, review != null, showLanding, current?.step, current?.paused) {
        rememberScrollState()
    }
    val focusManager = LocalFocusManager.current

    fun saveAndGo(target: VendorApplicationProgress) {
        if (destination == null && !isChecking && !isSubmitting && progress != target) {
            focusManager.clearFocus()
            destination = target
        }
    }

    LaunchedEffect(store, canApply, loadAttempt) {
        if (canApply && progress == null) {
            loadFailed = false
            try {
                savedProgress = store.load()?.takeIf { it.belongsTo(defaultProgress) }
                progress = savedProgress ?: defaultProgress
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadFailed = true
            }
        }
    }
    LaunchedEffect(store, canApply, progress, destination, saveAttempt) {
        val next = destination
        val target = next ?: progress ?: return@LaunchedEffect
        if (!canApply || (next == null && (
                target == savedProgress || (target == defaultProgress && savedProgress == null && saveAttempt == 0)
            ))) return@LaunchedEffect
        try {
            store.save(target)
            savedProgress = target
            saveFailed = false
            if (next != null) {
                progress = target
                destination = null
                if (submitAfterSave) {
                    submitAfterSave = false
                    onSubmit(target.draft, target.correction)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            saveFailed = true
            submitAfterSave = false
            if (next != null) destination = null
        }
    }
    LaunchedEffect(rejectedCorrectionKey, current?.correction?.idempotencyKey, busy) {
        val intent = current?.correction
        if (!busy && intent?.idempotencyKey != null && intent.idempotencyKey == rejectedCorrectionKey) {
            saveAndGo(current.copy(draft = current.draft.copy(acknowledged = false), correction = intent.copy(idempotencyKey = null)))
        }
    }
    LaunchedEffect(store, confirmed) {
        if (confirmed) {
            try {
                store.clearAfterSubmission()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Receipt and access still come from the server. Try cleanup again on next sign-in.
            }
        }
    }
    val previousStep = current?.step?.let { stepOrder.getOrNull(stepOrder.indexOf(it) - 1) }
    val correctionPending = current?.correction?.idempotencyKey != null
    val canGoBack = current?.paused == false && (previousStep != null || current.returnToReview) &&
        !showExistingShop && !showLanding && canApply && !correctionPending
    VendorBackHandler(enabled = !provisioned && !busy && (existingShop || canGoBack), onBack = {
        if (existingShop) {
            existingShop = false
        } else if (current != null) {
            val step = if (current.returnToReview) VendorApplicationStep.REVIEW else previousStep
            if (step != null) saveAndGo(current.copy(step = step, returnToReview = false))
        }
    })

    Box(Modifier.fillMaxSize().safeContentPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(scrollState)
                .padding(SequoDesign.ScreenGutter),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            if (review != null) {
                VendorApplicationReview(
                    review, busy, failure, onRefresh,
                    onAccountChange = if (review.state == VendorApplicationState.APPROVED) onSignInAgain else onAccountChange,
                    onCorrect = current?.takeIf { isCorrection }?.let { saved ->
                        { saveAndGo(saved.copy(paused = false)) }
                    },
                    correctionStarted = isCorrection && savedProgress != null,
                )
                if (loadFailed || saveFailed) {
                    OnboardingError(appText(if (loadFailed) Res.string.vendor_application_draft_open_failed
                        else Res.string.vendor_application_draft_unavailable))
                    if (loadFailed) {
                        TextButton(onClick = { loadAttempt++ }, enabled = !busy) {
                            Text(appText(Res.string.vendor_application_retry_open))
                        }
                    }
                }
                return@Column
            }

            val active = !showExistingShop && canApply && current != null
            val showAccountActions = !isCorrection && (!active || showLanding || current?.step == VendorApplicationStep.ACCOUNT)
            when {
                showLanding -> ApplicationLandingHeader()
                active && current != null && !current.paused ->
                    ApplicationStepHeader(current.step, stepOrder, busy, isCorrection) { saveAndGo(current.copy(paused = true)) }
                else -> Text(
                    appText(if (showExistingShop) Res.string.vendor_application_existing_title else Res.string.auth_no_shop_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
            }

            if (saveFailed) {
                OnboardingError(appText(Res.string.vendor_application_draft_unavailable))
                TextButton(onClick = { saveAttempt++ }, enabled = !busy) {
                    Text(appText(Res.string.vendor_application_retry_draft))
                }
            }

            VendorCard {
                Column(
                    Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (failure != null && (!active || showLanding || current?.step != VendorApplicationStep.REVIEW)) {
                        OnboardingError(failure)
                    }
                    when {
                        showExistingShop -> {
                            OnboardingDescription(
                                if (provisioned) Res.string.vendor_application_provisioned else Res.string.vendor_application_existing_detail,
                            )
                            SequoActionButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text(appText(Res.string.auth_refresh_shop_access))
                            }
                            if (!provisioned) {
                                TextButton(onClick = { existingShop = false }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Text(appText(Res.string.vendor_application_back))
                                }
                            }
                        }
                        application == null -> {
                            if (!isChecking) {
                                SequoOutlineButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Text(appText(Res.string.vendor_application_refresh))
                                }
                            }
                        }
                        !canApply -> OnboardingDescription(Res.string.onboarding_contact_required)
                        loadFailed -> {
                            OnboardingError(appText(Res.string.vendor_application_draft_open_failed))
                            SequoOutlineButton(onClick = { loadAttempt++ }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text(appText(Res.string.vendor_application_retry_open))
                            }
                        }
                        current == null -> VendorLoadingIndicator(appText(Res.string.vendor_application_draft_loading))
                        showLanding -> ApplicationLandingActions(
                            savedStep = savedProgress?.step,
                            busy = busy,
                            onContinue = {
                                awaitingApplicationStart = false
                                if (current.paused) saveAndGo(current.copy(paused = false))
                            },
                            onFinishLater = if (current.paused) null else ({ saveAndGo(current.copy(paused = true)) }),
                        )
                        current.step == VendorApplicationStep.REVIEW -> VendorApplicationAnswers(
                            current.draft, application, busy, failure,
                            steps = stepOrder.dropLast(1),
                            isCorrection = isCorrection,
                            correctionPending = correctionPending,
                            onDraftChange = { progress = current.copy(draft = it) },
                            onEdit = { step -> saveAndGo(current.copy(step = step, returnToReview = true)) },
                            onRefresh = onRefresh,
                            onSubmit = { draft ->
                                val request = current.correction
                                if (request == null || request.idempotencyKey != null) {
                                    onSubmit(draft, request)
                                } else {
                                    submitAfterSave = true
                                    saveAndGo(current.copy(correction = request.copy(idempotencyKey = Uuid.random().toString())))
                                }
                            },
                        )
                        else -> key(current.step) {
                            VendorApplicationForm(
                                current.step, current.draft, busy, current.returnToReview, isCorrection,
                                onDraftChange = { progress = current.copy(draft = it.copy(acknowledged = false)) },
                                onBack = if (canGoBack) ({
                                    val back = if (current.returnToReview) VendorApplicationStep.REVIEW else previousStep
                                    if (back != null) saveAndGo(current.copy(step = back, returnToReview = false))
                                }) else null,
                                onNext = {
                                    val next = if (current.returnToReview) VendorApplicationStep.REVIEW
                                    else stepOrder[stepOrder.indexOf(current.step) + 1]
                                    saveAndGo(current.copy(step = next, returnToReview = false))
                                },
                            )
                        }
                    }
                    when {
                        isSubmitting -> VendorLoadingIndicator(appText(Res.string.vendor_application_submitting))
                        isChecking -> VendorLoadingIndicator(appText(Res.string.vendor_application_checking))
                        destination != null -> VendorLoadingIndicator(appText(Res.string.vendor_application_saving_progress))
                        active && !showLanding && current != null && !current.paused && current == savedProgress && !saveFailed ->
                            OnboardingDescription(Res.string.vendor_application_draft_saved)
                    }
                }
            }

            if (showLanding) ApplicationLandingGuide()

            if (showAccountActions) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (canApply && !showExistingShop) {
                        TextButton(onClick = { existingShop = true }, enabled = !busy) {
                            Text(appText(Res.string.vendor_application_existing_action))
                        }
                    }
                    TextButton(onClick = onAccountChange, enabled = !busy) {
                        Text(appText(Res.string.auth_use_another_account))
                    }
                }
            }
        }
    }
}

@Composable
private fun ApplicationLandingHeader() {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                appText(Res.string.vendor_application_form_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            OnboardingDescription(Res.string.vendor_application_landing_intro)
        }
        Image(
            painterResource(Res.drawable.vendor_sticker_shop_setup),
            contentDescription = null,
            modifier = Modifier.size(82.dp),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun ApplicationLandingActions(
    savedStep: VendorApplicationStep?,
    busy: Boolean,
    onContinue: () -> Unit,
    onFinishLater: (() -> Unit)?,
) {
    if (savedStep != null) {
        ApplicationLandingInfo(
            Icons.Outlined.EditNote,
            appText(Res.string.vendor_application_step_position)
                .replace("{current}", (savedStep.ordinal + 1).toString())
                .replace("{total}", VendorApplicationStep.entries.size.toString()) + " · " + appText(savedStep.appearance().title),
            Res.string.vendor_application_draft_saved,
        )
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SequoActionButton(onClick = onContinue, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(appText(if (savedStep == null) Res.string.vendor_application_landing_start else Res.string.vendor_application_resume))
        }
        if (onFinishLater != null) {
            TextButton(onClick = onFinishLater, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.vendor_application_finish_later))
            }
        }
    }
}

@Composable
private fun ApplicationLandingGuide() {
    VendorCard {
        Column(Modifier.padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ApplicationLandingInfo(
                Icons.Outlined.Storefront,
                appText(Res.string.vendor_application_landing_prepare_title),
                Res.string.vendor_application_landing_prepare_detail,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ApplicationLandingInfo(
                Icons.Outlined.FactCheck,
                appText(Res.string.vendor_application_landing_review_title),
                Res.string.vendor_application_landing_review_detail,
            )
        }
    }
}

@Composable
private fun ApplicationLandingInfo(icon: ImageVector, title: String, description: StringResource) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(36.dp).background(colors.secondaryContainer, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.onSecondaryContainer)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            OnboardingDescription(description)
        }
    }
}

internal data class ApplicationStepAppearance(val title: StringResource, val detail: StringResource, val icon: ImageVector)

internal fun VendorApplicationStep.appearance() = when (this) {
    VendorApplicationStep.ACCOUNT -> ApplicationStepAppearance(
        Res.string.vendor_application_step_account_title, Res.string.vendor_application_step_account_detail, Icons.Outlined.Person,
    )
    VendorApplicationStep.SHOP -> ApplicationStepAppearance(
        Res.string.vendor_application_step_shop_title, Res.string.vendor_application_step_shop_detail, Icons.Outlined.Storefront,
    )
    VendorApplicationStep.AREA -> ApplicationStepAppearance(
        Res.string.vendor_application_step_area_title, Res.string.vendor_application_step_area_detail, Icons.Outlined.Place,
    )
    VendorApplicationStep.PICKUP -> ApplicationStepAppearance(
        Res.string.vendor_application_step_pickup_title, Res.string.vendor_application_step_pickup_detail, Icons.Outlined.Inventory2,
    )
    VendorApplicationStep.REVIEW -> ApplicationStepAppearance(
        Res.string.vendor_application_review_answers, Res.string.vendor_application_step_review_detail, Icons.Outlined.FactCheck,
    )
}

@Composable
private fun ApplicationStepHeader(
    step: VendorApplicationStep,
    steps: List<VendorApplicationStep>,
    busy: Boolean,
    isCorrection: Boolean,
    onFinishLater: () -> Unit,
) {
    val appearance = step.appearance()
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                appText(if (isCorrection) Res.string.vendor_application_update_title else Res.string.vendor_application_form_title),
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
            )
            TextButton(onClick = onFinishLater, enabled = !busy) {
                Text(appText(Res.string.vendor_application_finish_later))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEach { entry ->
                val color = when {
                    entry == step -> colors.primary
                    entry.ordinal < step.ordinal -> colors.secondaryContainer
                    else -> colors.surfaceContainerHigh
                }
                Box(Modifier.weight(1f).height(5.dp).background(color, CircleShape))
            }
        }
        Text(
            appText(Res.string.vendor_application_step_position)
                .replace("{current}", (steps.indexOf(step) + 1).toString())
                .replace("{total}", steps.size.toString()),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(colors.primaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(appearance.icon, contentDescription = null, tint = colors.onPrimaryContainer)
            }
            Text(appText(appearance.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        }
        OnboardingDescription(appearance.detail)
    }
}

internal enum class VendorApplicationIssue { Name, Role, Shop, Categories, City, Neighborhood, Directions, Confirmation }

private val shopRoleLabels = mapOf(
    "OWNER" to Res.string.vendor_application_role_owner,
    "MANAGER" to Res.string.vendor_application_role_manager,
    "REPRESENTATIVE" to Res.string.vendor_application_role_representative,
)

private val shopCategoryLabels = mapOf(
    "FOOD" to Res.string.vendor_application_category_food,
    "GROCERY" to Res.string.vendor_application_category_grocery,
    "FASHION" to Res.string.vendor_application_category_fashion,
    "SHOES" to Res.string.vendor_application_category_shoes,
    "BEAUTY" to Res.string.vendor_application_category_beauty,
    "ELECTRONICS" to Res.string.vendor_application_category_electronics,
    "HOME" to Res.string.vendor_application_category_home,
    "OTHER" to Res.string.vendor_application_category_other,
)

internal fun VendorApplicationDraft.firstMissingRequiredField(
    includeConfirmation: Boolean = true,
): VendorApplicationIssue? = VendorApplicationStep.entries.firstNotNullOfOrNull { step ->
    if (step == VendorApplicationStep.REVIEW && !includeConfirmation) null else firstMissingInStep(step)
}

internal fun VendorApplicationDraft.firstMissingInStep(
    step: VendorApplicationStep,
    isCorrection: Boolean = false,
): VendorApplicationIssue? = when (step) {
    VendorApplicationStep.ACCOUNT -> when {
        displayName.isBlank() -> VendorApplicationIssue.Name
        !isCorrection && shopRole !in shopRoleLabels -> VendorApplicationIssue.Role
        else -> null
    }
    VendorApplicationStep.SHOP -> when {
        businessName.isBlank() -> VendorApplicationIssue.Shop
        isCorrection && shopRole !in shopRoleLabels -> VendorApplicationIssue.Role
        categories.size !in 1..3 || categories.distinct().size != categories.size ||
            categories.any { it !in shopCategoryLabels } -> VendorApplicationIssue.Categories
        else -> null
    }
    VendorApplicationStep.AREA -> when {
        city.isBlank() -> VendorApplicationIssue.City
        neighborhood.isBlank() -> VendorApplicationIssue.Neighborhood
        else -> null
    }
    VendorApplicationStep.PICKUP -> if (landmark.isNullOrBlank()) VendorApplicationIssue.Directions else null
    VendorApplicationStep.REVIEW -> if (!acknowledged) VendorApplicationIssue.Confirmation else null
}

@Composable
private fun VendorApplicationForm(
    step: VendorApplicationStep,
    draft: VendorApplicationDraft,
    busy: Boolean,
    returningToReview: Boolean,
    isCorrection: Boolean,
    onDraftChange: (VendorApplicationDraft) -> Unit,
    onBack: (() -> Unit)?,
    onNext: () -> Unit,
) {
    val focus = remember { VendorApplicationIssue.entries.associateWith { FocusRequester() } }
    var showValidation by remember { mutableStateOf(false) }
    val enabled = !busy

    when (step) {
        VendorApplicationStep.ACCOUNT -> {
            ApplicationRequiredField(
                draft.displayName, { onDraftChange(draft.copy(displayName = it.take(160))) },
                Res.string.vendor_application_responsible, focus.getValue(VendorApplicationIssue.Name), enabled, showValidation,
            )
            if (!isCorrection) ApplicationChoices(
                Res.string.vendor_application_role, shopRoleLabels, listOfNotNull(draft.shopRole), 1, enabled,
                showValidation, focus.getValue(VendorApplicationIssue.Role),
            ) { onDraftChange(draft.copy(shopRole = it)) }
        }
        VendorApplicationStep.SHOP -> {
            ApplicationRequiredField(
                draft.businessName, { onDraftChange(draft.copy(businessName = it.take(160))) },
                Res.string.vendor_application_business, focus.getValue(VendorApplicationIssue.Shop), enabled, showValidation,
            )
            if (isCorrection) ApplicationChoices(
                Res.string.vendor_application_role, shopRoleLabels, listOfNotNull(draft.shopRole), 1, enabled,
                showValidation, focus.getValue(VendorApplicationIssue.Role),
            ) { onDraftChange(draft.copy(shopRole = it)) }
            ApplicationChoices(
                Res.string.vendor_application_sell, shopCategoryLabels, draft.categories, 3, enabled,
                showValidation, focus.getValue(VendorApplicationIssue.Categories),
            ) { code ->
                val categories = if (code in draft.categories) draft.categories - code else draft.categories + code
                onDraftChange(draft.copy(categories = categories))
            }
        }
        VendorApplicationStep.AREA -> {
            ApplicationRequiredField(
                draft.city, { onDraftChange(draft.copy(city = it.take(128))) },
                Res.string.vendor_application_city, focus.getValue(VendorApplicationIssue.City), enabled, showValidation,
            )
            ApplicationRequiredField(
                draft.neighborhood, { onDraftChange(draft.copy(neighborhood = it.take(128))) },
                Res.string.vendor_application_neighborhood, focus.getValue(VendorApplicationIssue.Neighborhood), enabled,
                showValidation,
            )
        }
        VendorApplicationStep.PICKUP -> {
            ApplicationRequiredField(
                draft.landmark.orEmpty(), { onDraftChange(draft.copy(landmark = it.take(500))) },
                Res.string.vendor_application_pickup_directions, focus.getValue(VendorApplicationIssue.Directions), enabled,
                showValidation, multiline = true,
            )
            VendorApplicationLocationField(draft.latitude, draft.longitude, enabled) { latitude, longitude ->
                onDraftChange(draft.copy(latitude = latitude, longitude = longitude))
            }
        }
        VendorApplicationStep.REVIEW -> return
    }
    val nextLabel = if (returningToReview || step == VendorApplicationStep.PICKUP) Res.string.vendor_application_review_answers
    else Res.string.vendor_application_next_step
    SequoActionButton(
        onClick = {
            val issue = draft.firstMissingInStep(step, isCorrection)
            if (issue == null) onNext()
            else {
                showValidation = true
                focus.getValue(issue).requestFocus()
            }
        },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(appText(nextLabel)) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (onBack == null) Arrangement.End else Arrangement.SpaceBetween,
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack, enabled = enabled) { Text(appText(Res.string.vendor_application_previous_step)) }
        }
        TextButton(onClick = onNext, enabled = enabled) { Text(appText(Res.string.vendor_application_skip_step)) }
    }
}

@Composable
private fun ApplicationChoices(
    title: StringResource,
    labels: Map<String, StringResource>,
    selected: List<String>,
    limit: Int,
    enabled: Boolean,
    showValidation: Boolean,
    focusRequester: FocusRequester,
    onSelect: (String) -> Unit,
) {
    val invalid = showValidation && selected.isEmpty()
    val missing = appText(Res.string.vendor_application_choose_option)
    Column(
        Modifier.semantics { if (invalid) error(missing) },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(appText(title), style = MaterialTheme.typography.titleSmall)
        if (limit > 1) OnboardingDescription(Res.string.vendor_application_choose_categories)
        FlowRow(
            modifier = if (limit == 1) Modifier.selectableGroup() else Modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            labels.entries.forEachIndexed { index, (code, resource) ->
                val checked = code in selected
                FilterChip(
                    selected = checked,
                    onClick = { onSelect(code) },
                    label = { Text(appText(resource)) },
                    enabled = enabled && (limit == 1 || checked || selected.size < limit),
                    modifier = if (index == 0) Modifier.focusRequester(focusRequester) else Modifier,
                )
            }
        }
        if (invalid) Text(
            missing, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun VendorApplicationAnswers(
    draft: VendorApplicationDraft,
    application: VendorApplicationStatus,
    busy: Boolean,
    failure: String?,
    steps: List<VendorApplicationStep>,
    isCorrection: Boolean,
    correctionPending: Boolean,
    onDraftChange: (VendorApplicationDraft) -> Unit,
    onEdit: (VendorApplicationStep) -> Unit,
    onRefresh: () -> Unit,
    onSubmit: (VendorApplicationDraft) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var privacyUnavailable by remember { mutableStateOf(false) }
    val privacyUrl = appText(Res.string.vendor_application_privacy_url)
    val missing = steps.filter { draft.firstMissingInStep(it, isCorrection) != null }
    if (missing.isNotEmpty()) OnboardingDescription(Res.string.vendor_application_complete_steps)
    steps.forEach { step ->
        val title = appText(step.appearance().title)
        if (step in missing) {
            SequoOutlineButton(onClick = { onEdit(step) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.vendor_application_complete_section).replace("{section}", title))
            }
        } else {
            val value = when (step) {
                VendorApplicationStep.ACCOUNT -> if (isCorrection) draft.displayName else listOfNotNull(
                    draft.displayName, shopRoleLabels[draft.shopRole]?.let { appText(it) },
                ).joinToString(" · ")
                VendorApplicationStep.SHOP -> listOfNotNull(
                    draft.businessName,
                    shopRoleLabels[draft.shopRole]?.takeIf { isCorrection }?.let { appText(it) },
                    draft.categories.mapNotNull(shopCategoryLabels::get).map { appText(it) }.joinToString(", "),
                ).joinToString("\n")
                VendorApplicationStep.AREA -> listOf(draft.neighborhood, draft.city).joinToString(", ")
                VendorApplicationStep.PICKUP -> draft.landmark.orEmpty()
                VendorApplicationStep.REVIEW -> ""
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.labelLarge)
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                    if (step == VendorApplicationStep.PICKUP && draft.latitude != null && draft.longitude != null) {
                        OnboardingDescription(Res.string.vendor_application_pin_attached)
                    }
                }
                val editSectionDescription = appText(Res.string.vendor_application_edit_section_label).replace("{section}", title)
                if (!correctionPending) TextButton(
                    onClick = { onEdit(step) },
                    enabled = !busy,
                    modifier = Modifier.semantics {
                        contentDescription = editSectionDescription
                    },
                ) { Text(appText(Res.string.vendor_application_edit_section)) }
            }
        }
    }
    if (missing.isNotEmpty()) return

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    OnboardingDescription(Res.string.vendor_application_account_contact)
    listOfNotNull(application.accountEmail, application.accountPhone).forEach {
        Text(it, style = MaterialTheme.typography.bodyMedium)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight)
            .toggleable(
                value = draft.acknowledged,
                enabled = !busy && !correctionPending,
                role = Role.Checkbox,
                onValueChange = { onDraftChange(draft.copy(acknowledged = it)) },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = draft.acknowledged, onCheckedChange = null, enabled = !busy && !correctionPending)
        Text(appText(Res.string.vendor_application_acknowledge), style = MaterialTheme.typography.bodyMedium)
    }
    TextButton(
        onClick = { privacyUnavailable = runCatching { uriHandler.openUri(privacyUrl) }.isFailure },
        modifier = Modifier.heightIn(min = SequoDesign.ControlHeight),
    ) { Text(appText(Res.string.vendor_application_privacy)) }
    if (privacyUnavailable) OnboardingError(appText(Res.string.vendor_application_privacy_unavailable))
    failure?.let { OnboardingError(it) }
    SequoActionButton(
        onClick = { onSubmit(draft) },
        enabled = !busy && draft.acknowledged,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(appText(when {
            correctionPending -> Res.string.vendor_application_retry_correction
            isCorrection -> Res.string.vendor_application_submit_correction
            else -> Res.string.vendor_application_submit
        }))
    }
    if (correctionPending) {
        TextButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(appText(Res.string.vendor_application_review_refresh))
        }
    }
}

@Composable
private fun ApplicationRequiredField(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    focusRequester: FocusRequester,
    enabled: Boolean,
    showValidation: Boolean,
    multiline: Boolean = false,
) {
    val invalid = showValidation && value.isBlank()
    val fieldError = appText(Res.string.vendor_application_required_field)
    VendorTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).semantics { if (invalid) error(fieldError) },
        enabled = enabled,
        label = { Text(appText(label)) },
        supportingText = if (invalid) ({ Text(fieldError) }) else null,
        isError = invalid,
        singleLine = !multiline,
        minLines = if (multiline) 2 else 1,
        keyboardOptions = KeyboardOptions(
            capitalization = if (multiline) KeyboardCapitalization.Sentences else KeyboardCapitalization.Words,
            imeAction = if (multiline) ImeAction.Default else ImeAction.Next,
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OnboardingError(message: String) {
    val location = remember { BringIntoViewRequester() }
    VendorInlineError(message, Modifier.bringIntoViewRequester(location).semantics { liveRegion = LiveRegionMode.Polite })
    LaunchedEffect(message) { location.bringIntoView() }
}

@Composable
private fun OnboardingDescription(resource: StringResource) {
    Text(appText(resource), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}
