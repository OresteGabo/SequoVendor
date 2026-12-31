package dev.orestegabo.sequovendor.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.orestegabo.sequovendor.core.orders.IncomingOrderPresentation
import dev.orestegabo.sequovendor.core.orders.VendorOfflineOrderFeed
import dev.orestegabo.sequovendor.core.orders.VendorOfflineOrderScope
import dev.orestegabo.sequovendor.core.orders.rememberVendorOfflineOrderStore
import dev.orestegabo.sequovendor.core.orders.VendorIncomingOrderCoordinator
import dev.orestegabo.sequovendor.core.orders.rememberVendorIncomingOrderAlert
import dev.orestegabo.sequovendor.core.orders.rememberVendorIncomingOrderReceiptStore
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.ui.orders.IncomingOrderDialog
import dev.orestegabo.sequovendor.core.moderation.VendorModerationClient
import dev.orestegabo.sequovendor.ui.moderation.VendorAccountSuspended
import dev.orestegabo.sequovendor.ui.moderation.VendorModerationBanner
import dev.orestegabo.sequovendor.ui.moderation.VendorModerationContent
import dev.orestegabo.sequovendor.ui.moderation.VendorModerationState
import dev.orestegabo.sequovendor.ui.moderation.showModerationSuspension
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.TimeSource
import sequovendor.shared.generated.resources.incoming_order_storage_unavailable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.createVendorWorkspaceClient
import dev.orestegabo.sequovendor.core.auth.completeVendorSignOut
import dev.orestegabo.sequovendor.core.auth.LocalNativeAccount
import dev.orestegabo.sequovendor.core.auth.workspaceKey
import dev.orestegabo.sequovendor.core.auth.AuthApiClient
import dev.orestegabo.sequovendor.core.auth.AppleSignInResult
import dev.orestegabo.sequovendor.core.activity.MerchantActivityApiClient
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutSnapshot
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.auth.AuthApiException
import dev.orestegabo.sequovendor.core.auth.AuthRepository
import dev.orestegabo.sequovendor.core.auth.authorizedMerchantIds
import dev.orestegabo.sequovendor.core.auth.authorizedShops
import dev.orestegabo.sequovendor.core.auth.VerifiedVendorSession
import dev.orestegabo.sequovendor.core.auth.isActiveAccount
import dev.orestegabo.sequovendor.core.store.MerchantStorefrontProfileClient
import dev.orestegabo.sequovendor.core.store.StorefrontPhotoSelection
import dev.orestegabo.sequovendor.ui.store.StorefrontEditorState
import dev.orestegabo.sequovendor.ui.store.StorefrontProfileDialog
import dev.orestegabo.sequovendor.core.auth.AuthUserMessage
import dev.orestegabo.sequovendor.core.auth.CurrentUser
import dev.orestegabo.sequovendor.core.auth.VendorAccessRestore
import dev.orestegabo.sequovendor.core.auth.VendorApplicationCorrection
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocument
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocumentKind
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraftStore
import dev.orestegabo.sequovendor.core.auth.VendorApplicationFollowUp
import dev.orestegabo.sequovendor.core.auth.VendorApplicationFollowUpStore
import dev.orestegabo.sequovendor.core.auth.withStatus
import dev.orestegabo.sequovendor.core.auth.VendorApplicationState
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStatus
import dev.orestegabo.sequovendor.core.auth.GoogleSignInFailureReason
import dev.orestegabo.sequovendor.core.auth.GoogleSignInResult
import dev.orestegabo.sequovendor.core.auth.SecureSessionCache
import dev.orestegabo.sequovendor.core.auth.rememberAuthDeviceId
import dev.orestegabo.sequovendor.core.auth.rememberAuthSessionStore
import dev.orestegabo.sequovendor.core.auth.rememberBiometricAuthenticator
import dev.orestegabo.sequovendor.core.auth.rememberSecureTokenStorage
import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.CatalogCameraUploadTarget
import dev.orestegabo.sequovendor.core.catalog.CatalogDraftState
import dev.orestegabo.sequovendor.core.catalog.CatalogGalleryPreviewClient
import dev.orestegabo.sequovendor.core.catalog.CatalogOptionsWriteResult
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailabilityChange
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailabilityWriteResult
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadiness
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadinessClient
import dev.orestegabo.sequovendor.core.catalog.CatalogProductGallery
import dev.orestegabo.sequovendor.core.catalog.catalogMediaApiCall
import dev.orestegabo.sequovendor.core.catalog.FakeVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogSnapshot
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDrafts
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftResult
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.rememberVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.requiresNewCatalogCapture
import dev.orestegabo.sequovendor.core.catalog.managedGalleryPhotoId
import dev.orestegabo.sequovendor.core.fulfillment.FakeMerchantFulfillmentRepository
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAction
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAttempt
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationUpdate
import dev.orestegabo.sequovendor.core.fulfillment.MerchantHandoffSnapshot
import dev.orestegabo.sequovendor.core.fulfillment.MerchantHandoffState
import dev.orestegabo.sequovendor.core.fulfillment.MerchantFulfillmentApiClient
import dev.orestegabo.sequovendor.core.fulfillment.MerchantFulfillmentRepository
import dev.orestegabo.sequovendor.core.fulfillment.NetworkMerchantFulfillmentRepository
import dev.orestegabo.sequovendor.core.fulfillment.PendingVendorOrderMutation
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderMutationJournal
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseFeedback
import dev.orestegabo.sequovendor.core.fulfillment.isMerchantHistory
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderAction
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseAttempt
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseNotice
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseUpdate
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingAttempt
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingFeedback
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingNotice
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingUpdate
import dev.orestegabo.sequovendor.core.fulfillment.canRespondToMerchantOrder
import dev.orestegabo.sequovendor.core.fulfillment.isValidMerchantCancellationReason
import dev.orestegabo.sequovendor.core.fulfillment.parsePackingPackageCount
import dev.orestegabo.sequovendor.core.fulfillment.readOrderResponse
import dev.orestegabo.sequovendor.core.fulfillment.readPackingAction
import dev.orestegabo.sequovendor.core.fulfillment.submitOrderResponse
import dev.orestegabo.sequovendor.core.fulfillment.submitPackingAction
import dev.orestegabo.sequovendor.core.fulfillment.showsHandoff
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.SequoVendorApiException
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.core.network.safeApiCall
import dev.orestegabo.sequovendor.core.network.toApiFailure
import dev.orestegabo.sequovendor.core.negotiation.FakeVendorNegotiationRepository
import dev.orestegabo.sequovendor.core.negotiation.VendorNegotiationApiClient
import dev.orestegabo.sequovendor.core.negotiation.NetworkVendorNegotiationRepository
import dev.orestegabo.sequovendor.core.negotiation.VendorNegotiationRepository
import dev.orestegabo.sequovendor.core.notifications.FakeVendorNotificationsRepository
import dev.orestegabo.sequovendor.core.notifications.NetworkVendorNotificationsRepository
import dev.orestegabo.sequovendor.core.notifications.VendorNegotiationEvents
import dev.orestegabo.sequovendor.core.notifications.VendorNegotiationSignal
import dev.orestegabo.sequovendor.core.notifications.NotificationsApiClient
import dev.orestegabo.sequovendor.core.notifications.VendorNotificationsRepository
import dev.orestegabo.sequovendor.core.notifications.VendorDevicePushState
import dev.orestegabo.sequovendor.core.notifications.VendorPushBridge
import dev.orestegabo.sequovendor.core.notifications.VendorPushPermission
import dev.orestegabo.sequovendor.core.notifications.canRetryPushRequest
import dev.orestegabo.sequovendor.core.notifications.loadInboxSnapshot
import dev.orestegabo.sequovendor.core.notifications.orderLinkFor
import dev.orestegabo.sequovendor.core.notifications.negotiationLinkFor
import dev.orestegabo.sequovendor.core.store.createVendorStoreRepository
import dev.orestegabo.sequovendor.core.store.VendorStoreApiClient
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.core.store.VendorStoreRepository
import dev.orestegabo.sequovendor.core.store.VendorStoreSettings
import dev.orestegabo.sequovendor.core.store.editableStoreSettings
import dev.orestegabo.sequovendor.feature.auth.AuthScreen
import dev.orestegabo.sequovendor.feature.auth.VendorApplicationReconnectNotice
import dev.orestegabo.sequovendor.feature.auth.VendorApprovalNextSteps
import dev.orestegabo.sequovendor.feature.auth.VendorAccessContent
import dev.orestegabo.sequovendor.feature.auth.VendorOnboardingContent
import dev.orestegabo.sequovendor.feature.auth.VendorDocumentUpload
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.AppThemePreference
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.DemoVendorData
import dev.orestegabo.sequovendor.model.MerchantSlaInfo
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.VendorNotification
import dev.orestegabo.sequovendor.model.VendorNotificationPreference
import dev.orestegabo.sequovendor.model.VendorNotificationPreferenceEventType
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationStatus
import dev.orestegabo.sequovendor.model.VendorSection
import dev.orestegabo.sequovendor.model.VendorSession
import dev.orestegabo.sequovendor.ui.account.AccountContent
import dev.orestegabo.sequovendor.ui.account.SettingsHelpDetails
import dev.orestegabo.sequovendor.ui.account.SettingsProfileDetails
import dev.orestegabo.sequovendor.ui.account.SettingsStaffDetails
import dev.orestegabo.sequovendor.ui.account.VendorAccountDeletionDialog
import dev.orestegabo.sequovendor.ui.account.VendorAccountDeletionState
import dev.orestegabo.sequovendor.ui.account.NegotiationActionSelection
import dev.orestegabo.sequovendor.ui.account.NegotiationDrafts
import dev.orestegabo.sequovendor.ui.account.NegotiationReply
import dev.orestegabo.sequovendor.ui.account.NegotiationsContent
import dev.orestegabo.sequovendor.ui.account.displayProductName
import dev.orestegabo.sequovendor.ui.account.negotiationInboxSubtitle
import dev.orestegabo.sequovendor.ui.navigation.VendorBackHandler
import dev.orestegabo.sequovendor.ui.catalog.CatalogContent
import dev.orestegabo.sequovendor.ui.catalog.CatalogEntryRequest
import dev.orestegabo.sequovendor.ui.catalog.CatalogCameraResult
import dev.orestegabo.sequovendor.ui.catalog.CatalogPhotoUpload
import dev.orestegabo.sequovendor.ui.catalog.CatalogGalleryActions
import dev.orestegabo.sequovendor.ui.catalog.ProductLibraryActions
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.chrome.VendorAmbientBackground
import dev.orestegabo.sequovendor.ui.chrome.VendorBottomBar
import dev.orestegabo.sequovendor.ui.chrome.VendorDrawer
import dev.orestegabo.sequovendor.ui.chrome.VendorPrimarySections
import dev.orestegabo.sequovendor.ui.chrome.VendorOrderDetailHeader
import dev.orestegabo.sequovendor.ui.chrome.VendorTopAppBar
import dev.orestegabo.sequovendor.ui.dashboard.DashboardConnectionState
import dev.orestegabo.sequovendor.ui.dashboard.DashboardContent
import dev.orestegabo.sequovendor.ui.dashboard.DashboardShopHeader
import dev.orestegabo.sequovendor.ui.dashboard.FirstShopChecklist
import dev.orestegabo.sequovendor.ui.dashboard.FirstShopNextStep
import dev.orestegabo.sequovendor.ui.dashboard.dashboardNextStep
import dev.orestegabo.sequovendor.ui.dashboard.PublicStorefrontPreview
import dev.orestegabo.sequovendor.ui.notifications.NotificationSettingsContent
import dev.orestegabo.sequovendor.ui.notifications.NotificationsContent
import dev.orestegabo.sequovendor.ui.returns.ReturnsInboxContent
import dev.orestegabo.sequovendor.getPlatform
import dev.orestegabo.sequovendor.ui.orders.OrdersContent
import dev.orestegabo.sequovendor.ui.orders.OrderCancellationPanelState
import dev.orestegabo.sequovendor.ui.orders.OrderPackingState
import dev.orestegabo.sequovendor.ui.orders.OrderResponseDrafts
import dev.orestegabo.sequovendor.ui.orders.VendorOrdersTab
import dev.orestegabo.sequovendor.ui.orders.mayHaveCancellation
import dev.orestegabo.sequovendor.ui.store.StoreContent
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.nav_dashboard
import sequovendor.shared.generated.resources.negotiations_header_reference
import sequovendor.shared.generated.resources.account_negotiation_thread
import sequovendor.shared.generated.resources.store_sync_loading
import sequovendor.shared.generated.resources.store_sync_conflict
import sequovendor.shared.generated.resources.store_sync_invalid
import sequovendor.shared.generated.resources.store_last_confirmed
import sequovendor.shared.generated.resources.store_pending_confirmation
import sequovendor.shared.generated.resources.store_discard_pending
import sequovendor.shared.generated.resources.vendor_settings_store_hours
import sequovendor.shared.generated.resources.store_retry_save
import sequovendor.shared.generated.resources.auth_local_test_accounts
import sequovendor.shared.generated.resources.auth_local_test_cancel
import sequovendor.shared.generated.resources.app_name
import sequovendor.shared.generated.resources.app_subtitle
import sequovendor.shared.generated.resources.auth_error_account_other_method
import sequovendor.shared.generated.resources.auth_error_apple_failed
import sequovendor.shared.generated.resources.auth_error_apple_unavailable
import sequovendor.shared.generated.resources.auth_error_email_format
import sequovendor.shared.generated.resources.auth_error_email_password
import sequovendor.shared.generated.resources.auth_error_google_could_not_verify
import sequovendor.shared.generated.resources.auth_error_google_expired
import sequovendor.shared.generated.resources.auth_error_google_failed
import sequovendor.shared.generated.resources.auth_error_google_in_progress
import sequovendor.shared.generated.resources.auth_error_google_interrupted
import sequovendor.shared.generated.resources.auth_error_google_missing_email
import sequovendor.shared.generated.resources.auth_error_google_not_configured
import sequovendor.shared.generated.resources.auth_error_google_unavailable
import sequovendor.shared.generated.resources.auth_error_google_unverified_email
import sequovendor.shared.generated.resources.auth_error_profile_load_failed
import sequovendor.shared.generated.resources.auth_error_session_restore_failed
import sequovendor.shared.generated.resources.auth_error_social_failed
import sequovendor.shared.generated.resources.auth_error_social_unavailable
import sequovendor.shared.generated.resources.auth_error_too_many_attempts
import sequovendor.shared.generated.resources.auth_error_unavailable
import sequovendor.shared.generated.resources.auth_merchant_required
import sequovendor.shared.generated.resources.auth_account_inactive
import sequovendor.shared.generated.resources.error_session_detail
import sequovendor.shared.generated.resources.vendor_seller_help_subtitle
import sequovendor.shared.generated.resources.vendor_account_deletion_session_error
import sequovendor.shared.generated.resources.vendor_account_deletion_unconfirmed
import sequovendor.shared.generated.resources.vendor_moderation_global_title
import sequovendor.shared.generated.resources.vendor_settings_help
import sequovendor.shared.generated.resources.vendor_application_changed
import sequovendor.shared.generated.resources.vendor_application_document_photo_invalid
import sequovendor.shared.generated.resources.vendor_application_document_stale
import sequovendor.shared.generated.resources.vendor_application_document_upload_failed
import sequovendor.shared.generated.resources.onboarding_contact_required
import sequovendor.shared.generated.resources.onboarding_invalid_application
import sequovendor.shared.generated.resources.onboarding_request_failed
import sequovendor.shared.generated.resources.onboarding_session_changed
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.StringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SequoVendorShell(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    themePreference: AppThemePreference,
    onThemePreferenceChange: (AppThemePreference) -> Unit,
    onGoogleSignIn: suspend () -> GoogleSignInResult,
    onGoogleSignOut: suspend () -> Unit,
    onAppleSignIn: (suspend (String) -> AppleSignInResult)?,
    onStorefrontPhotoPick: (suspend () -> StorefrontPhotoSelection)?,
    onRequestPushPermission: (() -> Unit)?,
) {
    val deviceId = rememberAuthDeviceId()
    val sessionStore = rememberAuthSessionStore()
    val orderCache = rememberVendorOfflineOrderStore()
    val secureTokenStorage = rememberSecureTokenStorage()
    val biometricAuthenticator = rememberBiometricAuthenticator()
    val authRepository = remember(deviceId, sessionStore, secureTokenStorage, biometricAuthenticator) {
        AuthRepository(
            authApiClient = AuthApiClient(deviceIdProvider = { deviceId }),
            sessionStore = sessionStore,
            secureSessionCache = SecureSessionCache(secureTokenStorage, biometricAuthenticator),
        )
    }
    DisposableEffect(authRepository) { onDispose { authRepository.close() } }
    val authScope = rememberCoroutineScope()
    val unavailableMessage = appText(Res.string.auth_error_unavailable)
    val sessionExpiredMessage by rememberUpdatedState(appText(Res.string.error_session_detail))
    val inactiveAccountMessage = appText(Res.string.auth_account_inactive)
    val merchantRequiredMessage = appText(Res.string.auth_merchant_required)
    val authError = { error: Throwable -> userFacingAuthError(error, unavailableMessage, language) }
    val googleError = { reason: GoogleSignInFailureReason -> appText(reason.stringResource(), language) }
    val appleFailed = appText(Res.string.auth_error_apple_failed)
    val appleUnavailable = appText(Res.string.auth_error_apple_unavailable)

    var session by remember { mutableStateOf<VendorSession?>(null) }
    var workspaceGeneration by remember { mutableStateOf(0L) }
    var draftGeneration by remember { mutableStateOf(0L) }
    var rememberedUser by remember { mutableStateOf<CurrentUser?>(null) }
    var accessUser by remember { mutableStateOf<CurrentUser?>(null) }
    var checkingAccess by remember { mutableStateOf(true) }
    var accessGeneration by remember { mutableStateOf(0L) }
    var reconnectingAccess by remember { mutableStateOf(false) }
    var offlineAccess by remember { mutableStateOf<OfflineOrdersAccess?>(null) }
    var reopenOrdersFor by remember { mutableStateOf<Pair<String, String>?>(null) }
    var accessCheckFailure by remember { mutableStateOf<String?>(null) }
    var application by remember { mutableStateOf<VendorApplicationStatus?>(null) }
    var applicationFailure by remember { mutableStateOf<StringResource?>(null) }
    var documentUpload by remember { mutableStateOf<VendorDocumentUpload?>(null) }
    var documentFailure by remember { mutableStateOf<Pair<VendorApplicationDocumentKind, StringResource>?>(null) }
    var rejectedCorrectionKey by remember { mutableStateOf<String?>(null) }
    var submittingApplication by remember { mutableStateOf(false) }
    var applicantReconnect by rememberSaveable { mutableStateOf<ApplicantReconnect?>(null) }
    var showingApplicantSignIn by rememberSaveable { mutableStateOf(false) }
    var applicationFollowUp by remember { mutableStateOf<VendorApplicationFollowUp?>(null) }
    var authNotice by remember { mutableStateOf<String?>(null) }
    var accountSuspended by remember { mutableStateOf(false) }
    var authActionInProgress by remember { mutableStateOf(false) }
    var accountDeletionUserId by remember { mutableStateOf<String?>(null) }
    var accountDeletionState by remember { mutableStateOf<VendorAccountDeletionState?>(null) }
    var googleSignInInProgress by remember { mutableStateOf(false) }
    var appleSignInInProgress by remember { mutableStateOf(false) }
    var localTestAccounts by remember { mutableStateOf(emptyList<LocalNativeAccount>()) }
    var showLocalTestAccounts by remember { mutableStateOf(false) }
    var shopPickerOpen by remember { mutableStateOf(false) }
    var shopPickerFailure by remember { mutableStateOf<String?>(null) }
    val sectionDrafts = rememberVendorSectionDrafts(draftGeneration)
    val catalogDraftStore = rememberVendorCatalogDraftStore()
    val applicationFollowUpStore = remember(catalogDraftStore) { VendorApplicationFollowUpStore(catalogDraftStore) }

    suspend fun rememberApplicationFollowUp(next: VendorApplicationFollowUp?) {
        if (next == applicationFollowUp) return
        applicationFollowUp = next
        try {
            applicationFollowUpStore.save(next)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The server decision remains usable while local follow-up storage is unavailable.
        }
    }

    suspend fun rememberApplicationStatus(userId: String, status: VendorApplicationStatus) {
        rememberApplicationFollowUp(applicationFollowUp.withStatus(userId, status))
    }

    LaunchedEffect(authRepository) {
        runCatching { authRepository.localDevelopmentAccess() }.onSuccess { access ->
            localTestAccounts = if (access.enabled && access.mode == "LOCAL_FIXTURE") access.accounts else emptyList()
        }
    }

    fun hideAccess() {
        accessGeneration++
        reconnectingAccess = false
        offlineAccess = null
        reopenOrdersFor = null
        accountSuspended = false
        VendorPushBridge.setSessionEligible(false)
        session = null
        accessUser = null
        rememberedUser = null
        draftGeneration++
        shopPickerOpen = false
        shopPickerFailure = null
        accessCheckFailure = null
        application = null
        applicationFailure = null
        documentFailure = null
        rejectedCorrectionKey = null
    }

    fun showApplicantReconnect(approvalConfirmed: Boolean) {
        hideAccess()
        authNotice = null
        showingApplicantSignIn = false
        applicantReconnect = if (approvalConfirmed) ApplicantReconnect.ApprovedShop else ApplicantReconnect.Application
    }

    fun handleExpiredWorkspace(userId: String) {
        val followUp = applicationFollowUp?.takeIf { it.userId == userId && !it.nextStepsOpened }
        if (followUp != null) {
            showApplicantReconnect(approvalConfirmed = followUp.approvalConfirmed)
        } else {
            hideAccess()
            authNotice = sessionExpiredMessage
        }
    }

    fun rememberVerifiedUser(user: CurrentUser?) {
        val prior = rememberedUser
        if (prior?.id != user?.id ||
            prior?.authorizedShops()?.associate { it.merchantId to it.roles } !=
            user?.authorizedShops()?.associate { it.merchantId to it.roles }
        ) draftGeneration++
        rememberedUser = user
    }

    suspend fun clearStoredAccount() {
        val previous = authRepository.clearLocalSession()
        orderCache.clearAll()
        if (previous != null) authScope.launch { authRepository.revokeSession(previous) }
    }

    fun launchAuthAction(action: suspend () -> Unit) {
        if (authActionInProgress) return
        authActionInProgress = true
        authNotice = null
        accountSuspended = false
        authScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if ((failure as? AuthApiException)?.userMessage == AuthUserMessage.AccountSuspended) {
                    hideAccess()
                    accountSuspended = true
                } else {
                    authNotice = authError(failure)
                }
            } finally {
                authActionInProgress = false
            }
        }
    }

    suspend fun clearCurrentAccount() {
        checkingAccess = true
        applicantReconnect = null
        showingApplicantSignIn = false
        hideAccess()
        showLocalTestAccounts = false
        try {
            rememberApplicationFollowUp(null)
            completeVendorSignOut(
                clearStoredSession = ::clearStoredAccount,
                clearWorkspace = ::hideAccess,
                signOutProvider = onGoogleSignOut,
            )
        } finally {
            checkingAccess = false
        }
    }

    fun signOutCurrentWorkspace() {
        if (session?.localMode == true) {
            hideAccess()
            authNotice = null
            return
        }
        launchAuthAction { clearCurrentAccount() }
    }

    fun showAccountDeletion(userId: String) {
        if (authActionInProgress || accountDeletionState != null) return
        accountDeletionUserId = userId
        accountDeletionState = VendorAccountDeletionState.Confirming
    }

    fun confirmAccountDeletion() {
        val userId = accountDeletionUserId ?: return
        val state = accountDeletionState
        if (authActionInProgress ||
            (state != VendorAccountDeletionState.Confirming && state !is VendorAccountDeletionState.Failed)
        ) return

        accountDeletionState = VendorAccountDeletionState.Submitting
        launchAuthAction {
            val receipt = try {
                authRepository.requestAccountDeletion(userId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val status = failure.toApiFailure().statusCode
                val message = if (status == 401 || status == 403) {
                    Res.string.vendor_account_deletion_session_error
                } else {
                    Res.string.vendor_account_deletion_unconfirmed
                }
                accountDeletionState = VendorAccountDeletionState.Failed(message)
                return@launchAuthAction
            }

            if (receipt == null) {
                accountDeletionState = VendorAccountDeletionState.Failed(Res.string.vendor_account_deletion_session_error)
                return@launchAuthAction
            }

            try {
                if (!receipt.accessRevocationDeferred) clearCurrentAccount()
            } finally {
                accountDeletionState = VendorAccountDeletionState.Received(receipt.id, receipt.accessRevocationDeferred)
            }
        }
    }

    suspend fun openMerchantWorkspace(user: CurrentUser, selection: String?, verifiedToken: String? = null) {
        if (!user.isActiveAccount()) {
            hideAccess()
            clearStoredAccount()
            accountSuspended = user.status.equals("SUSPENDED", ignoreCase = true)
            authNotice = inactiveAccountMessage
            return
        }
        rememberVerifiedUser(user)
        accessUser = user
        val authorizedIds = user.authorizedMerchantIds()
        if (authorizedIds.isEmpty()) VendorPushBridge.setSessionEligible(false)
        val merchantId = selection ?: authorizedIds.singleOrNull()
        if (merchantId == null) return
        if (merchantId !in authorizedIds) {
            accessCheckFailure = merchantRequiredMessage
            return
        }
        val token = verifiedToken ?: authRepository.getSavedSession()?.accessToken ?: return
        accessUser = null
        shopPickerOpen = false
        shopPickerFailure = null
        application = null
        applicationFailure = null
        reconnectingAccess = false
        offlineAccess = null
        session = VendorSession(
            merchantId = merchantId,
            displayName = user.displayName,
            accessToken = token,
            authProvider = user.provider,
            localMode = false,
            userId = user.id,
            email = user.email,
            status = user.status,
            workspaceGeneration = ++workspaceGeneration,
        )
        VendorPushBridge.setSessionEligible(true)
        authScope.launch {
            try {
                VendorApplicationDraftStore(catalogDraftStore, user.id, NetworkConfig.BaseUrl).clearAfterSubmission()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Storage cleanup must not prevent a verified shop from opening.
            }
        }
    }

    suspend fun applyApplicationStatus(user: CurrentUser, status: VendorApplicationStatus?) {
        if (accessUser?.id != user.id) return
        if (status == null) {
            val known = applicationFollowUp?.takeIf { it.userId == user.id }
            rememberApplicationFollowUp(known ?: VendorApplicationFollowUp(user.id))
            showApplicantReconnect(approvalConfirmed = known?.approvalConfirmed == true)
        } else {
            applicationFailure = null
            application = status
            rememberApplicationStatus(user.id, status)
        }
    }

    suspend fun readApplication(
        user: CurrentUser,
        draft: VendorApplicationDraft? = null,
        correction: VendorApplicationCorrection? = null,
        quiet: Boolean = false,
    ): VendorApplicationStatus? {
        if (!quiet) applicationFailure = null
        if (correction != null) rejectedCorrectionKey = null
        try {
            val status = when {
                draft == null -> authRepository.vendorApplication(user.id)
                correction == null -> authRepository.submitVendorApplication(user.id, draft)
                else -> authRepository.resubmitVendorApplication(user.id, draft, correction)
            }
            if (accessUser?.id != user.id) return null
            applyApplicationStatus(user, status)
            return status
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (accessUser?.id == user.id) {
                if (!quiet) applicationFailure = vendorApplicationFailure(failure)
                if (correction != null && failure.toApiFailure().statusCode == 400) {
                    rejectedCorrectionKey = correction.idempotencyKey
                }
            }
            return null
        }
    }

    suspend fun verifySavedAccess(selection: String? = null, readApplicantStatus: Boolean = true) {
        val generation = ++accessGeneration
        val offlineShopId = offlineAccess?.selectedShopId
        val priorApplicantId = accessUser?.takeIf { it.authorizedMerchantIds().isEmpty() }?.id
        val followUp = applicationFollowUp?.takeUnless { it.nextStepsOpened }
        checkingAccess = true
        try {
            val restored = authRepository.restoreVendorAccess()
            if (generation != accessGeneration) return
            val previousOffline = offlineAccess
            reconnectingAccess = false
            offlineAccess = null
            accessCheckFailure = null
            when (restored) {
                VendorAccessRestore.NoSession -> {
                    orderCache.clearAll()
                    if (generation != accessGeneration) return
                    if (followUp != null || priorApplicantId != null) {
                        showApplicantReconnect(approvalConfirmed = followUp?.approvalConfirmed == true)
                    } else hideAccess()
                }
                is VendorAccessRestore.ReauthenticationRequired -> {
                    orderCache.clearAll()
                    if (generation != accessGeneration) return
                    val accountId = restored.previousUserId ?: priorApplicantId
                    val known = followUp?.takeIf { accountId == null || it.userId == accountId }
                    if (accountId != null && applicationFollowUp?.userId != accountId) rememberApplicationFollowUp(null)
                    val applicantId = restored.applicantId ?: priorApplicantId?.takeIf { it == accountId }
                    if (known != null || applicantId != null) {
                        if (known == null && applicantId != null) {
                            rememberApplicationFollowUp(VendorApplicationFollowUp(applicantId))
                        }
                        showApplicantReconnect(approvalConfirmed = known?.approvalConfirmed == true)
                    } else {
                        hideAccess()
                        authNotice = sessionExpiredMessage
                    }
                }
                is VendorAccessRestore.Verified -> {
                    var verified = restored.session
                    val userId = verified.user.id
                    if (applicationFollowUp?.userId != userId) rememberApplicationFollowUp(null)
                    applicantReconnect = null
                    showingApplicantSignIn = false
                    if (verified.user.authorizedMerchantIds().isNotEmpty() && applicationFollowUp?.nextStepsOpened == false) {
                        try {
                            val status = authRepository.vendorApplication(userId)
                            if (status == null) {
                                handleExpiredWorkspace(userId)
                                return
                            }
                            rememberApplicationStatus(userId, status)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // The verified workspace can retry a temporarily unavailable application read.
                        }
                        if (authRepository.getSavedSession()?.accessToken != verified.accessToken) {
                            val refreshed = authRepository.restoreWorkspaceSession(userId)
                            if (refreshed == null) {
                                handleExpiredWorkspace(userId)
                                return
                            }
                            verified = refreshed
                        }
                    }
                    val (user, token) = verified
                    if (previousOffline != null && previousOffline.user.id == user.id) {
                        val allowed = user.authorizedMerchantIds()
                        for (merchantId in previousOffline.snapshots.keys - allowed) {
                            orderCache.clear(VendorOfflineOrderScope(NetworkConfig.BaseUrl, user.id, merchantId))
                        }
                    }
                    if (generation != accessGeneration) return
                    val shop = (selection ?: offlineShopId)?.takeIf { it in user.authorizedMerchantIds() }
                        ?: applicationFollowUp?.pendingSetupShop(user)
                    reopenOrdersFor = if (shop != null && previousOffline?.user?.id == user.id && offlineShopId == shop) {
                        user.id to shop
                    } else null
                    openMerchantWorkspace(user, shop, token)
                    if (readApplicantStatus && accessUser?.id == user.id && user.authorizedMerchantIds().isEmpty()) {
                        readApplication(user)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (generation != accessGeneration) return
            val error = failure.toApiFailure()
            reconnectingAccess = error.isTemporaryOrderFailure() && session == null
            if (reconnectingAccess) {
                val user = try {
                    authRepository.rememberedVendorWithLocalSession()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                val snapshots = user?.let { account ->
                    account.authorizedShops().mapNotNull { shop ->
                        val scope = VendorOfflineOrderScope(NetworkConfig.BaseUrl, account.id, shop.merchantId)
                        val saved = orderCache.read(scope)
                        if (saved.active == null && saved.history == null) null else shop.merchantId to saved
                    }.toMap()
                }.orEmpty()
                if (generation != accessGeneration) return
                offlineAccess = if (user != null && snapshots.isNotEmpty()) {
                    OfflineOrdersAccess(
                        user, snapshots, (selection ?: offlineShopId)?.takeIf(snapshots::containsKey)
                            ?: snapshots.keys.singleOrNull(),
                    )
                } else null
            } else {
                offlineAccess = null
                if (error.isOrderAccessDenial()) orderCache.clearAll()
            }
            if (generation == accessGeneration) accessCheckFailure = appText(error.userMessage, language)
        } finally {
            checkingAccess = false
        }
    }

    suspend fun updateApplication(
        user: CurrentUser,
        draft: VendorApplicationDraft? = null,
        correction: VendorApplicationCorrection? = null,
        quiet: Boolean = false,
    ) {
        if (readApplication(user, draft, correction, quiet)?.state == VendorApplicationState.APPROVED) {
            verifySavedAccess(readApplicantStatus = false)
        }
    }

    fun selectApplicationDocument(
        user: CurrentUser,
        document: VendorApplicationDocument,
        pickPhoto: suspend () -> StorefrontPhotoSelection,
    ) = launchAuthAction {
        val generation = accessGeneration
        documentUpload = VendorDocumentUpload(document.kind, uploading = false)
        documentFailure = null
        try {
            val selected = pickPhoto()
            if (generation != accessGeneration || accessUser?.id != user.id) return@launchAuthAction
            when (selected) {
                StorefrontPhotoSelection.Cancelled -> Unit
                StorefrontPhotoSelection.Failed -> {
                    documentFailure = document.kind to Res.string.vendor_application_document_photo_invalid
                }
                is StorefrontPhotoSelection.Selected -> {
                    documentUpload = VendorDocumentUpload(document.kind, uploading = true)
                    val status = authRepository.uploadVendorApplicationDocument(user.id, document, selected.jpeg) { progress ->
                        if (generation == accessGeneration && accessUser?.id == user.id) {
                            documentUpload = VendorDocumentUpload(document.kind, uploading = true, progress = progress.fraction)
                        }
                    }
                    if (generation == accessGeneration) {
                        applyApplicationStatus(user, status)
                        if (status?.state == VendorApplicationState.APPROVED) verifySavedAccess(readApplicantStatus = false)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (generation == accessGeneration && accessUser?.id == user.id) {
                documentFailure = document.kind to when (failure.toApiFailure().statusCode) {
                    409, 412 -> Res.string.vendor_application_document_stale
                    400, 413, 415, 422 -> Res.string.vendor_application_document_photo_invalid
                    else -> Res.string.vendor_application_document_upload_failed
                }
            }
        } finally {
            documentUpload = null
        }
    }

    LaunchedEffect(authRepository, applicationFollowUpStore) {
        applicationFollowUp = try {
            applicationFollowUpStore.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        verifySavedAccess()
        val applicant = accessUser?.takeIf { it.authorizedMerchantIds().isEmpty() }
        if (applicant != null && application?.state == VendorApplicationState.APPROVED) {
            verifySavedAccess(readApplicantStatus = false)
        }
    }

    val accessLifecycle = LocalLifecycleOwner.current.lifecycle
    var accessResumed by remember(accessLifecycle) {
        mutableStateOf(accessLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(accessLifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            accessResumed = accessLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        accessLifecycle.addObserver(observer)
        onDispose { accessLifecycle.removeObserver(observer) }
    }
    LaunchedEffect(accessResumed, session == null) {
        if (!accessResumed || session != null) return@LaunchedEffect
        while (isActive) {
            delay(10_000)
            if (!checkingAccess && !authActionInProgress && session == null && reconnectingAccess) verifySavedAccess()
        }
    }

    accountDeletionState?.let { state ->
        VendorAccountDeletionDialog(
            state = state,
            onDismiss = {
                if (accountDeletionState != VendorAccountDeletionState.Submitting) {
                    accountDeletionState = null
                    accountDeletionUserId = null
                }
            },
            onConfirm = ::confirmAccountDeletion,
        )
    }

    if (session == null && accountSuspended) {
        VendorAccountSuspended(onBack = { accountSuspended = false })
        return
    }

    if (session == null) {
        offlineAccess?.let { saved ->
            val selected = saved.selectedShopId
            val snapshot = selected?.let(saved.snapshots::get)
            if (selected == null || snapshot == null) {
                VendorAccessContent(
                    user = saved.user,
                    shops = saved.user.authorizedShops().filter { it.merchantId in saved.snapshots },
                    isChecking = false,
                    failure = accessCheckFailure,
                    onRefresh = { if (!checkingAccess) launchAuthAction { verifySavedAccess() } },
                    onShopSelected = { offlineAccess = saved.copy(selectedShopId = it) },
                    onAccountChange = ::signOutCurrentWorkspace,
                )
            } else {
                key(saved.user.id, selected) {
                    OfflineOrdersScreen(
                        snapshot = snapshot,
                        shopName = saved.user.authorizedShops().firstOrNull { it.merchantId == selected }?.name,
                        canChangeShop = saved.snapshots.size > 1,
                        checkingConnection = checkingAccess,
                        onChangeShop = { offlineAccess = saved.copy(selectedShopId = null) },
                        onRefresh = { if (!checkingAccess) launchAuthAction { verifySavedAccess(selected) } },
                        onSignOut = ::signOutCurrentWorkspace,
                    )
                }
            }
            return
        }
        val applicant = accessUser?.takeIf { it.authorizedMerchantIds().isEmpty() }
        if (applicant != null) {
            val lifecycleOwner = LocalLifecycleOwner.current
            var applicantResumed by remember(lifecycleOwner, applicant.id) {
                mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            }
            val refreshApplicantOnResume by rememberUpdatedState {
                if (!checkingAccess && !submittingApplication && !authActionInProgress) {
                    launchAuthAction { updateApplication(applicant, quiet = true) }
                }
            }
            DisposableEffect(lifecycleOwner, applicant.id) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_PAUSE) applicantResumed = false
                    if (event == Lifecycle.Event.ON_RESUME && !applicantResumed) {
                        applicantResumed = true
                        refreshApplicantOnResume()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            val pendingReview = application?.state == VendorApplicationState.PENDING
            LaunchedEffect(applicant.id, applicantResumed, pendingReview) {
                if (!applicantResumed || !pendingReview) return@LaunchedEffect
                while (isActive) {
                    delay(10_000)
                    if (application?.state != VendorApplicationState.PENDING) break
                    refreshApplicantOnResume()
                }
            }
            if (application?.state == VendorApplicationState.APPROVED) {
                VendorApprovalNextSteps(
                    businessName = application?.businessName,
                    shopAccess = false,
                    busy = authActionInProgress || checkingAccess,
                    onOpenCatalog = {},
                    onOpenDashboard = {},
                    onReconnect = {
                        showApplicantReconnect(approvalConfirmed = true)
                        showingApplicantSignIn = true
                    },
                    onRefreshAccess = { launchAuthAction { verifySavedAccess() } },
                    onRequestAccountDeletion = { showAccountDeletion(applicant.id) },
                )
                return
            }
            VendorOnboardingContent(
                user = applicant,
                application = application,
                isChecking = checkingAccess,
                isSubmitting = submittingApplication,
                failure = accessCheckFailure ?: applicationFailure?.let { appText(it, language) },
                documentUpload = documentUpload,
                documentFailure = documentFailure,
                onSelectDocument = onStorefrontPhotoPick?.let { pickPhoto ->
                    { document -> selectApplicationDocument(applicant, document, pickPhoto) }
                },
                onRefresh = {
                    launchAuthAction {
                        documentFailure = null
                        checkingAccess = true
                        try {
                            updateApplication(applicant)
                        } finally {
                            checkingAccess = false
                        }
                    }
                },
                onSubmit = { draft, correction ->
                    launchAuthAction {
                        submittingApplication = true
                        try {
                            updateApplication(applicant, draft, correction)
                        } finally {
                            submittingApplication = false
                        }
                    }
                },
                onAccountChange = ::signOutCurrentWorkspace,
                onSignInAgain = {
                    showApplicantReconnect(approvalConfirmed = true)
                    showingApplicantSignIn = true
                },
                rejectedCorrectionKey = rejectedCorrectionKey,
                onRequestAccountDeletion = { showAccountDeletion(applicant.id) },
            )
            return
        }
        if (checkingAccess || accessUser != null || accessCheckFailure != null) {
            VendorAccessContent(
                user = accessUser,
                shops = accessUser?.authorizedShops().orEmpty(),
                isChecking = checkingAccess,
                failure = accessCheckFailure,
                onRefresh = { launchAuthAction { verifySavedAccess() } },
                onShopSelected = { merchantId -> launchAuthAction { verifySavedAccess(merchantId) } },
                onAccountChange = ::signOutCurrentWorkspace,
                onRequestAccountDeletion = accessUser?.id?.let { userId -> { showAccountDeletion(userId) } },
            )
            return
        }
        if (!showingApplicantSignIn && applicantReconnect != null) {
            if (applicantReconnect == ApplicantReconnect.ApprovedShop) {
                VendorApprovalNextSteps(
                    businessName = null,
                    shopAccess = false,
                    busy = authActionInProgress,
                    onOpenCatalog = {},
                    onOpenDashboard = {},
                    onReconnect = { showingApplicantSignIn = true },
                )
            } else {
                VendorApplicationReconnectNotice(
                    busy = authActionInProgress,
                    onReconnect = { showingApplicantSignIn = true },
                )
            }
            return
        }
        AuthScreen(
            language = language,
            onLanguageChange = {
                authNotice = null
                onLanguageChange(it)
            },
            busy = authActionInProgress,
            signingIn = googleSignInInProgress || appleSignInInProgress,
            onGoogleLogin = {
                launchAuthAction {
                    googleSignInInProgress = true
                    try {
                        when (val result = onGoogleSignIn()) {
                            is GoogleSignInResult.Success -> {
                                clearStoredAccount()
                                hideAccess()
                                authRepository.loginWithGoogle(result.idToken)
                                verifySavedAccess()
                            }
                            GoogleSignInResult.Cancelled -> Unit
                            is GoogleSignInResult.Failure -> authNotice = googleError(result.reason)
                        }
                    } finally {
                        googleSignInInProgress = false
                    }
                }
            },
            onAppleLogin = onAppleSignIn?.let { authorize ->
                {
                    launchAuthAction {
                        appleSignInInProgress = true
                        try {
                            val challenge = authRepository.appleSignInChallenge()
                            when (val result = authorize(challenge.nonce)) {
                                is AppleSignInResult.Success -> {
                                    clearStoredAccount()
                                    hideAccess()
                                    authRepository.loginWithApple(result.idToken, challenge.challengeId, result.authorizationCode)
                                    verifySavedAccess()
                                }
                                AppleSignInResult.Cancelled -> Unit
                                AppleSignInResult.Failed -> authNotice = appleFailed
                                AppleSignInResult.Unavailable -> authNotice = appleUnavailable
                            }
                        } finally {
                            appleSignInInProgress = false
                        }
                    }
                }
            },
            testAccountsAvailable = authRepository::testAccountsAvailable,
            onTestAccountLogin = { username, password ->
                check(!authActionInProgress)
                authActionInProgress = true
                authNotice = null
                accountSuspended = false
                try {
                    clearStoredAccount()
                    hideAccess()
                    authRepository.loginWithTestAccount(username, password)
                } finally {
                    authActionInProgress = false
                }
                // Access verification replaces the sign-in screen and must run in the shell's scope.
                launchAuthAction { verifySavedAccess() }
            },
            onLocalTestAccountsClick = if (localTestAccounts.isEmpty()) null else ({
                if (!authActionInProgress) {
                    authNotice = null
                    showLocalTestAccounts = true
                }
            }),
            authenticationNotice = authNotice.takeUnless { showLocalTestAccounts },
            applicantSignInRequired = applicantReconnect != null,
            approvedApplication = applicantReconnect == ApplicantReconnect.ApprovedShop,
            onBackToApplication = if (applicantReconnect == null) null else ({ showingApplicantSignIn = false }),
            modifier = Modifier.fillMaxSize(),
        )
        if (showLocalTestAccounts && localTestAccounts.isNotEmpty()) AlertDialog(
            onDismissRequest = { if (!authActionInProgress) showLocalTestAccounts = false },
            title = { Text(appText(Res.string.auth_local_test_accounts)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                authNotice?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                localTestAccounts.forEach { account ->
                    TextButton(enabled = !authActionInProgress, onClick = {
                        launchAuthAction {
                            clearStoredAccount()
                            hideAccess()
                            authRepository.loginWithDevelopmentAccount(account.key)
                            showLocalTestAccounts = false
                            verifySavedAccess()
                        }
                    }) { Text(account.label) }
                }
            } },
            confirmButton = {
                TextButton(enabled = !authActionInProgress, onClick = { showLocalTestAccounts = false }) {
                    Text(appText(Res.string.auth_local_test_cancel))
                }
            },
        )
        return
    }

    val activeSession = requireNotNull(session)
    val workspaceKey = activeSession.workspaceKey()
    val shops = rememberedUser?.takeIf { it.id == activeSession.userId }?.authorizedShops().orEmpty()
    val activeShop = shops.firstOrNull { it.merchantId == activeSession.merchantId }
    val scope = key(workspaceKey) { rememberCoroutineScope() }
    val drawerState = key(workspaceKey) { rememberDrawerState(DrawerValue.Closed) }
    var catalogSnapshot by remember(workspaceKey, draftGeneration) { mutableStateOf(VendorCatalogSnapshot()) }
    val catalogRequests = remember(workspaceKey) { Mutex() }
    var notifications by remember(workspaceKey) { mutableStateOf(emptyList<VendorNotification>()) }
    val notificationReads = remember(workspaceKey) { Mutex() }
    var negotiations by remember(workspaceKey) { mutableStateOf(emptyList<VendorNegotiationThread>()) }
    var notificationPreference by remember(workspaceKey) {
        mutableStateOf<VendorNotificationPreference?>(if (activeSession.localMode) VendorNotificationPreference() else null)
    }
    var notificationPreferenceLoading by remember(workspaceKey) { mutableStateOf(!activeSession.localMode) }
    var notificationPreferenceSaving by remember(workspaceKey) { mutableStateOf(false) }
    var notificationPreferenceFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var destinations by remember(workspaceKey) {
        mutableStateOf(if (reopenOrdersFor == (activeSession.userId to activeSession.merchantId))
            listOf(VendorSection.Dashboard, VendorSection.Orders) else listOf(VendorSection.Dashboard))
    }
    LaunchedEffect(workspaceKey) { reopenOrdersFor = null }
    var approvedShopSetup by remember(workspaceKey) { mutableStateOf<VendorApplicationStatus?>(null) }
    var ordersWorkspaceShowsBack by remember(workspaceKey) { mutableStateOf(false) }
    val currentSection = destinations.last()
    val dashboardVisible = currentSection == VendorSection.Dashboard
    fun isNegotiationsOpen() = destinations.last() == VendorSection.Negotiations
    val negotiationsOpen = currentSection == VendorSection.Negotiations
    var negotiationActionInProgressId by remember(workspaceKey) { mutableStateOf<String?>(null) }
    fun openSection(section: VendorSection) {
        if (isNegotiationsOpen() && negotiationActionInProgressId != null) return
        val openingOrdersWorkspace = section.isOrdersWorkspace()
        if (openingOrdersWorkspace && destinations.last().isOrdersWorkspace()) {
            destinations = destinations.dropLast(1) + section
            return
        }
        if (openingOrdersWorkspace) ordersWorkspaceShowsBack = section == VendorSection.Returns
        if (section == VendorSection.Returns) {
            // A Returns shortcut should lead Back to the screen it was opened from.
            destinations = destinations.filterNot { it.isOrdersWorkspace() } + section
            return
        }
        val existingIndex = destinations.indexOfFirst { existing ->
            existing == section || (openingOrdersWorkspace && existing.isOrdersWorkspace())
        }
        destinations = if (existingIndex >= 0) destinations.take(existingIndex) + section else destinations + section
    }

    fun unavailableStore() = StoreAvailabilityState(merchantId = activeSession.merchantId, open = false,
        weekdayHours = "", weekendHours = "", configured = false, openStatus = "UNAVAILABLE")
    var store by remember(workspaceKey) {
        mutableStateOf(if (activeSession.localMode) DemoVendorData.store() else unavailableStore())
    }
    var storeBusy by remember(workspaceKey) { mutableStateOf(false) }
    var storeShowLoading by remember(workspaceKey) { mutableStateOf(false) }
    var storeFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var storePendingRetry by remember(workspaceKey) { mutableStateOf(false) }
    var storeMayDiscardPending by remember(workspaceKey) { mutableStateOf(false) }
    val storeChangesEnabled = !storeBusy && !storePendingRetry && storeFailure == null &&
        store.openStatus != "UNAVAILABLE" && store.openStatus != "MERCHANT_INACTIVE"
    var dashboardOrders by remember(workspaceKey) {
        mutableStateOf(if (activeSession.localMode) DemoVendorData.orders().filterNot { it.isMerchantHistory() } else emptyList<MerchantSubOrder>())
    }
    var lastConfirmedDashboardOrders by remember(workspaceKey) { mutableStateOf<List<MerchantSubOrder>?>(null) }
    var ordersCheckedAt by remember(workspaceKey) { mutableStateOf<String?>(null) }
    var ordersReadFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    val orderCacheScope = remember(workspaceKey) {
        VendorOfflineOrderScope(NetworkConfig.BaseUrl, activeSession.userId, activeSession.merchantId)
    }
    var cachedActiveOrders by remember(workspaceKey) { mutableStateOf<VendorOfflineOrderFeed?>(null) }
    var cachedOrderHistory by remember(workspaceKey) { mutableStateOf<VendorOfflineOrderFeed?>(null) }
    var historyCheckedAt by remember(workspaceKey) { mutableStateOf<String?>(null) }
    var financialRecordsRequested by remember(workspaceKey) { mutableStateOf(false) }
    var orderQueueRequested by remember(workspaceKey) { mutableStateOf<VendorOrdersTab?>(null) }
    var merchantOrderHistory by remember(workspaceKey) { mutableStateOf(emptyList<MerchantSubOrder>()) }
    var orderHistoryLoading by remember(workspaceKey) { mutableStateOf(false) }
    var orderHistoryFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var orderHistoryRefresh by remember(workspaceKey) { mutableStateOf(0) }
    var dashboardConnectionState by remember(workspaceKey) {
        mutableStateOf(if (activeSession.localMode) DashboardConnectionState.Demo else DashboardConnectionState.Connected)
    }
    var ordersLoading by remember(workspaceKey) { mutableStateOf(!activeSession.localMode) }
    var orderActionInProgressId by remember(workspaceKey) { mutableStateOf<String?>(null) }
    var orderActionFailed by remember(workspaceKey) { mutableStateOf(false) }
    val orderResponseDrafts = remember(workspaceKey) { OrderResponseDrafts() }
    val orderResponseNotices = remember(workspaceKey) { mutableStateMapOf<String, VendorOrderResponseNotice>() }
    var latestOrderResponseId by remember(workspaceKey) { mutableStateOf<String?>(null) }
    val unresolvedOrderResponses = remember(workspaceKey) { mutableMapOf<String, UnconfirmedMerchantResponse>() }
    val orderCancellations = remember(workspaceKey) { mutableStateMapOf<String, OrderCancellationPanelState>() }
    val orderPacking = remember(workspaceKey) { mutableStateMapOf<String, OrderPackingState>() }
    var detailOrder by remember(workspaceKey) { mutableStateOf<MerchantSubOrder?>(null) }
    var focusedIncomingOrderId by remember(workspaceKey) { mutableStateOf<String?>(null) }
    var detailHandoff by remember(workspaceKey, detailOrder?.id) { mutableStateOf<ApiResult<MerchantHandoffSnapshot>?>(null) }
    var handoffRefresh by remember(workspaceKey) { mutableStateOf(0) }
    var detailSla by remember(workspaceKey) { mutableStateOf<MerchantSlaInfo?>(null) }
    var detailLoading by remember(workspaceKey) { mutableStateOf(false) }
    var detailReadGeneration by remember(workspaceKey) { mutableStateOf(0) }
    var detailOffline by remember(workspaceKey) { mutableStateOf(false) }
    fun closeOrderDetail() {
        detailReadGeneration++
        detailOrder = null
        focusedIncomingOrderId = null
        detailSla = null
        detailLoading = false
        detailOffline = false
    }
    var catalogLoading by remember(workspaceKey, draftGeneration) { mutableStateOf(true) }
    var catalogDraftReadFailure by remember(workspaceKey, draftGeneration) { mutableStateOf<ApiFailure?>(null) }
    var catalogSaveInProgress by remember(workspaceKey) { mutableStateOf(false) }
    var catalogSaveError by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var photoUpload by remember(workspaceKey) { mutableStateOf<CatalogPhotoUpload?>(null) }
    var optionsWriteResult by remember(workspaceKey) { mutableStateOf<CatalogOptionsWriteResult?>(null) }
    var availabilityWriteResult by remember(workspaceKey) { mutableStateOf<CatalogAvailabilityWriteResult?>(null) }
    var photoExpectedRevision by remember(workspaceKey) { mutableStateOf<Long?>(null) }
    var lastCatalogSaveState by remember(workspaceKey) { mutableStateOf<CatalogDraftState?>(null) }
    var lastSavedCatalogProductId by remember(workspaceKey) { mutableStateOf<String?>(null) }
    var notificationsLoading by remember(workspaceKey) { mutableStateOf(!activeSession.localMode) }
    var notificationsOffline by remember(workspaceKey) { mutableStateOf(false) }
    var notificationActionFailed by remember(workspaceKey) { mutableStateOf(false) }
    var notificationPreferenceSaved by remember(workspaceKey) { mutableStateOf(false) }
    var includeArchivedNotifications by remember(workspaceKey) { mutableStateOf(false) }
    val devicePush by VendorPushBridge.deviceState.collectAsState()
    val pushActions by VendorPushBridge.notifications.collectAsState()
    val pushPermission = devicePush.permission
    val pushLocale = if (language == AppLanguage.French) "fr" else "en"
    var confirmedPushState by remember(workspaceKey) { mutableStateOf<Triple<VendorDevicePushState, String, String?>?>(null) }
    var pushSyncFailed by remember(workspaceKey) { mutableStateOf(false) }
    var notificationTapOffline by remember(workspaceKey) { mutableStateOf(false) }
    var notificationTapUnavailable by remember(workspaceKey) { mutableStateOf(false) }
    var processingPushTap by remember(workspaceKey) { mutableStateOf(false) }
    var pushRetry by remember(workspaceKey) { mutableStateOf(0) }
    var selectedNegotiationId by remember(workspaceKey) { mutableStateOf<String?>(null) }
    var selectedNegotiationAction by remember(workspaceKey) { mutableStateOf<NegotiationActionSelection?>(null) }
    var negotiationDetail by remember(workspaceKey) { mutableStateOf<VendorNegotiationThread?>(null) }
    var negotiationDetailCurrent by remember(workspaceKey) { mutableStateOf(false) }
    var negotiationListFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var negotiationDetailFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var negotiationsLoading by remember(workspaceKey) { mutableStateOf(false) }
    var negotiationReadGeneration by remember(workspaceKey) { mutableStateOf(0) }
    val negotiationRequests = remember(workspaceKey) { Mutex() }
    val negotiationDrafts = remember(workspaceKey) { NegotiationDrafts() }
    val negotiationActionFailures = remember(workspaceKey) { mutableStateMapOf<String, ApiFailure>() }
    var negotiationReplyPending by remember(workspaceKey) { mutableStateOf(false) }
    var dashboardNegotiations by remember(workspaceKey) { mutableStateOf<List<VendorNegotiationThread>?>(null) }
    var dashboardNegotiationsLoading by remember(workspaceKey) { mutableStateOf(false) }
    var dashboardNegotiationsFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var dashboardNegotiationsRefresh by remember(workspaceKey) { mutableStateOf(0) }
    var dashboardOrderHistory by remember(workspaceKey) { mutableStateOf<List<MerchantSubOrder>?>(null) }
    var dashboardHistoryLoading by remember(workspaceKey) { mutableStateOf(!activeSession.localMode) }
    var dashboardHistoryFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var activityPayouts by remember(workspaceKey) { mutableStateOf<List<MerchantPayoutSnapshot>?>(null) }
    var activityPayoutsLoading by remember(workspaceKey) { mutableStateOf(!activeSession.localMode) }
    var activityPayoutsFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var activityRefresh by remember(workspaceKey) { mutableStateOf(0) }
    var merchantReturns by remember(workspaceKey) { mutableStateOf<List<MerchantReturnSnapshot>?>(null) }
    var returnsCheckedAt by remember(workspaceKey) { mutableStateOf<String?>(null) }
    var returnsLoading by remember(workspaceKey) { mutableStateOf(false) }
    var returnsFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    var returnsRefresh by remember(workspaceKey) { mutableStateOf(0) }
    var pendingWorkspaceWrites by remember(workspaceKey) { mutableStateOf(0) }
    fun sameMerchantSession(): Boolean = session?.workspaceKey() == workspaceKey
    fun canSwitchShop() = pendingWorkspaceWrites == 0 && !catalogSaveInProgress && !storeBusy &&
        orderActionInProgressId == null && negotiationActionInProgressId == null && !notificationPreferenceSaving

    fun applyVerifiedSession(verified: VerifiedVendorSession) {
        rememberVerifiedUser(verified.user)
        session = session?.copy(
            accessToken = verified.accessToken,
            displayName = verified.user.displayName,
            authProvider = verified.user.provider,
            email = verified.user.email,
            status = verified.user.status,
        )
    }

    suspend fun refreshShopPicker(selection: String? = null) {
        checkingAccess = true
        shopPickerFailure = null
        try {
            val verified = authRepository.restoreWorkspaceSession(activeSession.userId)
            if (!sameMerchantSession()) return
            if (verified == null) {
                handleExpiredWorkspace(activeSession.userId)
                return
            }
            val authorizedIds = verified.user.authorizedMerchantIds()
            if (activeSession.merchantId !in authorizedIds) {
                hideAccess()
                rememberVerifiedUser(verified.user)
                accessUser = verified.user
                if (authorizedIds.isEmpty()) updateApplication(verified.user)
                return
            }
            applyVerifiedSession(verified)
            if (selection != null && pendingWorkspaceWrites == 0) {
                if (selection in authorizedIds) openMerchantWorkspace(verified.user, selection, verified.accessToken)
                else shopPickerFailure = merchantRequiredMessage
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (sameMerchantSession()) shopPickerFailure = appText(failure.toApiFailure().userMessage, language)
        } finally {
            checkingAccess = false
        }
    }
    var orderReadGeneration by remember(workspaceKey) { mutableStateOf(0) }
    val incomingRinger = key(workspaceKey) { rememberVendorIncomingOrderAlert() }
    val incomingReceipts = rememberVendorIncomingOrderReceiptStore()
    val incomingClock = remember(workspaceKey) { TimeSource.Monotonic.markNow() }
    val incomingOrders = remember(workspaceKey, incomingReceipts) {
        VendorIncomingOrderCoordinator(activeSession.merchantId,
            "${NetworkConfig.BaseUrl}|${workspaceKey.userId}|${workspaceKey.merchantId}", incomingReceipts,
            monotonicNowMillis = { incomingClock.elapsedNow().inWholeMilliseconds })
    }
    var incomingPresentation by remember(workspaceKey) { mutableStateOf<IncomingOrderPresentation?>(null) }
    var incomingReceiptIssue by remember(workspaceKey) { mutableStateOf(false) }
    var waitingOrderCount by remember(workspaceKey) { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var workspaceResumed by remember(lifecycleOwner, workspaceKey) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner, workspaceKey, incomingRinger) {
        val observer = LifecycleEventObserver { _, _ ->
            workspaceResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!workspaceResumed) {
                orderReadGeneration++
                detailReadGeneration++
                detailLoading = false
                incomingRinger.stop()
                incomingOrders.invalidate()
                incomingPresentation = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            incomingRinger.stop()
            incomingOrders.invalidate()
        }
    }
    fun silenceIncoming(orderId: String) {
        incomingOrders.silence(orderId)
        if (incomingPresentation?.order?.id == orderId) {
            incomingRinger.stop()
            incomingPresentation = null
        }
    }
    fun pauseIncomingPresentation() {
        incomingOrders.current(presentationAllowed = false)
        incomingRinger.stop()
        incomingPresentation = null
    }
    fun signOutWithAlertsStopped() {
        pauseIncomingPresentation()
        incomingOrders.invalidate()
        signOutCurrentWorkspace()
    }
    val workspaceClient = remember(workspaceKey) {
        if (activeSession.localMode) null else createVendorWorkspaceClient(
            expected = workspaceKey,
            currentSession = { session },
            restoreSession = { authRepository.restoreWorkspaceSession(workspaceKey.userId) },
            onRefreshed = { verified ->
                if (sameMerchantSession()) applyVerifiedSession(verified)
            },
            onWorkspaceRevoked = { user ->
                if (sameMerchantSession()) {
                    authScope.launch {
                        if (user == null) orderCache.clearAll() else orderCache.clear(orderCacheScope)
                    }
                    if (user == null) {
                        handleExpiredWorkspace(activeSession.userId)
                    } else {
                        hideAccess()
                        rememberVerifiedUser(user)
                        accessUser = user
                        authNotice = null
                        if (user.authorizedMerchantIds().isEmpty()) launchAuthAction { verifySavedAccess() }
                    }
                }
            },
            acceptsWrites = { !shopPickerOpen },
            onWriteCountChanged = { pendingWorkspaceWrites += it },
        )
    }
    DisposableEffect(workspaceClient) { onDispose { workspaceClient?.close() } }
    val moderation = remember(workspaceKey, workspaceClient) {
        workspaceClient?.let { VendorModerationState(VendorModerationClient(activeSession.merchantId, it)) }
    }
    LaunchedEffect(moderation, workspaceResumed, currentSection == VendorSection.Moderation) {
        if (moderation == null || !workspaceResumed) return@LaunchedEffect
        while (sameMerchantSession()) {
            moderation.refresh()
            delay(45_000)
        }
    }
    val openModeration: (() -> Unit)? = moderation?.let { { openSection(VendorSection.Moderation) } }
    val moderationTimeZone = store.timezone ?: "Africa/Lome"
    val shopSuspended = moderation?.snapshot?.suspension != null
    val displayedStore = if (shopSuspended) store.showModerationSuspension() else store
    val displayedStoreCurrent = shopSuspended || (storeFailure == null && !storePendingRetry)
    val activityClient = remember(workspaceKey) {
        workspaceClient?.let { MerchantActivityApiClient(httpClient = it) }
    }
    val storefrontClient = remember(workspaceKey) {
        workspaceClient?.let { MerchantStorefrontProfileClient(activeSession.merchantId, it) }
    }
    val storefrontEditor = remember(workspaceKey) { StorefrontEditorState() }
    var storefrontOpen by remember(workspaceKey) { mutableStateOf(false) }
    val firstShopClient = remember(workspaceKey) {
        workspaceClient?.let { FirstShopReadinessClient(activeSession.merchantId, it) }
    }
    var firstShopReadiness by remember(workspaceKey) { mutableStateOf<FirstShopReadiness?>(null) }
    var firstShopFailure by remember(workspaceKey) { mutableStateOf<ApiFailure?>(null) }
    val displayedReadiness = if (shopSuspended) firstShopReadiness?.showModerationSuspension() else firstShopReadiness
    var firstShopLoading by remember(workspaceKey) { mutableStateOf(firstShopClient != null) }
    var firstShopRefresh by remember(workspaceKey) { mutableStateOf(0) }
    var readinessProfileRevision by remember(workspaceKey) { mutableStateOf<String?>(null) }
    var catalogEntryRequest by remember(workspaceKey) { mutableStateOf<CatalogEntryRequest?>(null) }
    var publicPreviewOpen by remember(workspaceKey) { mutableStateOf(false) }
    var publicPreviewProductId by remember(workspaceKey) { mutableStateOf<String?>(null) }
    fun openPublicPreview(productId: String? = null) {
        if (!sameMerchantSession() || shopSuspended) return
        publicPreviewProductId = productId
        publicPreviewOpen = true
    }
    fun operationDraftScope(purpose: String) = VendorCatalogDraftScope(
        environment = "${NetworkConfig.Environment}|${NetworkConfig.BaseUrl}",
        accountId = activeSession.userId,
        merchantId = activeSession.merchantId,
        purpose = purpose,
    )
    val storeRepository: VendorStoreRepository = remember(workspaceKey, draftGeneration) {
        createVendorStoreRepository(
            activeSession.localMode, store, draftStore = catalogDraftStore, draftScope = operationDraftScope("store-write"),
        ) {
            VendorStoreApiClient(requireNotNull(workspaceClient))
        }
    }
    suspend fun updateStore(showLoading: Boolean = true, block: suspend () -> ApiResult<StoreAvailabilityState>) {
        if (storeBusy || !sameMerchantSession()) return
        storeBusy = true
        storeShowLoading = showLoading
        try {
            val result = block()
            if (!sameMerchantSession()) return
            storePendingRetry = storeRepository.hasPending(activeSession.merchantId)
            when (result) {
                is ApiResult.Success -> {
                    store = result.value
                    storeFailure = null
                    storeMayDiscardPending = storePendingRetry
                }
                is ApiResult.Failure -> {
                    storeFailure = result.error
                    if (result.error.kind in setOf(ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired)) {
                        store = unavailableStore()
                    }
                    storeMayDiscardPending = false
                }
            }
        } finally { if (sameMerchantSession()) storeBusy = false }
    }
    LaunchedEffect(storeRepository) {
        updateStore { storeRepository.getAvailability(activeSession.merchantId) }
        val canResumeApprovedSetup = activeShop?.isOwner == true || (activeShop != null && rememberedUser?.merchantMemberships == null)
        if (!sameMerchantSession() || activeSession.localMode || !canResumeApprovedSetup ||
            store.configured || store.openStatus == "UNAVAILABLE"
        ) return@LaunchedEffect
        val status = try {
            authRepository.vendorApplication(activeSession.userId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The Store workspace is still available if the onboarding read is unavailable.
            null
        }
        if (sameMerchantSession() && status?.state == VendorApplicationState.APPROVED &&
            status.approvedMerchantId == activeSession.merchantId
        ) {
            approvedShopSetup = status
            rememberApplicationStatus(activeSession.userId, status)
        }
    }

    val drawerVisible = drawerState.currentValue == DrawerValue.Open || drawerState.targetValue == DrawerValue.Open
    val storeSummaryVisible = currentSection == VendorSection.Store || currentSection == VendorSection.Dashboard ||
        currentSection == VendorSection.Account || drawerVisible
    LaunchedEffect(storeRepository, storeSummaryVisible, workspaceResumed, shopSuspended) {
        if (activeSession.localMode || !storeSummaryVisible || !workspaceResumed) return@LaunchedEffect
        if (store.openStatus == "UNAVAILABLE") delay(30_000)
        while (isActive) {
            if (!storePendingRetry && storeFailure?.kind !in setOf(ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired)) {
                updateStore(showLoading = false) { storeRepository.getAvailability(activeSession.merchantId) }
            }
            delay(30_000)
        }
    }

    val negotiationRepository: VendorNegotiationRepository = remember(workspaceKey) {
        if (activeSession.localMode) FakeVendorNegotiationRepository(DemoVendorData.negotiations())
        else NetworkVendorNegotiationRepository(
            VendorNegotiationApiClient(httpClient = requireNotNull(workspaceClient)), activeSession.merchantId,
            draftStore = catalogDraftStore, draftScope = operationDraftScope("bargaining-reply"),
        )
    }
    val catalogRepository: VendorCatalogRepository = remember(workspaceKey, draftGeneration) {
        if (activeSession.localMode) FakeVendorCatalogRepository(DemoVendorData.products())
        else NetworkVendorCatalogRepository(
            CatalogApiClient(httpClient = requireNotNull(workspaceClient)),
            VendorCatalogDrafts(
                catalogDraftStore,
                VendorCatalogDraftScope(
                    environment = "${NetworkConfig.Environment}|${NetworkConfig.BaseUrl}",
                    accountId = activeSession.userId,
                    merchantId = activeSession.merchantId,
                ),
            ),
        )
    }
    val galleryPreviewClient = remember(workspaceKey) {
        if (activeSession.localMode) null else CatalogGalleryPreviewClient()
    }
    DisposableEffect(galleryPreviewClient) { onDispose { galleryPreviewClient?.close() } }
    val fulfillmentRepository: MerchantFulfillmentRepository = remember(workspaceKey) {
        if (activeSession.localMode) FakeMerchantFulfillmentRepository(DemoVendorData.orders())
        else NetworkMerchantFulfillmentRepository(
            MerchantFulfillmentApiClient(httpClient = requireNotNull(workspaceClient)),
            actorUserId = activeSession.userId,
        )
    }
    val notificationsRepository: VendorNotificationsRepository = remember(workspaceKey) {
        if (activeSession.localMode) FakeVendorNotificationsRepository(DemoVendorData.notifications())
        else NetworkVendorNotificationsRepository(NotificationsApiClient(httpClient = requireNotNull(workspaceClient), workspace = workspaceKey))
    }
    val negotiationEvents = remember(workspaceKey) {
        if (activeSession.localMode) null else VendorNegotiationEvents()
    }
    DisposableEffect(negotiationEvents) { onDispose { negotiationEvents?.close() } }
    val saveStoreSettings: (VendorStoreSettings, String, String?) -> Unit = { settings, reason, revision ->
        if (storeChangesEnabled) scope.launch {
            updateStore { storeRepository.saveSettings(activeSession.merchantId, settings, reason, revision) }
        }
    }

    fun applyLocalCatalogDrafts() {
        val confirmed = catalogSnapshot.products.filterNot { it.syncState == CatalogProductSyncState.LOCAL_DRAFT }
        val drafts = catalogRepository.localDrafts(activeSession.merchantId)
        catalogSnapshot = catalogSnapshot.copy(products = (confirmed + drafts).distinctBy { it.id })
    }

    suspend fun refreshCatalog() {
        if (!sameMerchantSession()) return
        catalogLoading = true
        try {
            catalogRequests.withLock {
                if (!sameMerchantSession()) return
                val localResult = catalogRepository.loadDrafts(activeSession.merchantId)
                if (!sameMerchantSession()) return
                catalogDraftReadFailure = (localResult as? ApiResult.Failure)?.error
                applyLocalCatalogDrafts()
                val result = catalogRepository.listServerProducts(activeSession.merchantId)
                if (!sameMerchantSession()) return
                catalogSnapshot = catalogSnapshot.refreshed(
                    result,
                    catalogRepository.localDrafts(activeSession.merchantId),
                    Clock.System.now(),
                )
                val failedWrite = availabilityWriteResult?.takeIf { it.error != null }
                if (result is ApiResult.Success && failedWrite != null && result.value.any {
                        it.id == failedWrite.productId && it.revision != failedWrite.reviewedRevision
                    }
                ) {
                    availabilityWriteResult = null
                }
            }
        } finally { if (sameMerchantSession()) catalogLoading = false }
    }

    suspend fun readNotificationPreference() {
        notificationPreferenceLoading = true
        try {
            val result = notificationsRepository.effectivePreference(VendorNotificationPreferenceEventType.ORDER_CREATED)
            if (!sameMerchantSession()) return
            when (result) {
                is ApiResult.Success -> {
                    notificationPreference = result.value
                    notificationPreferenceFailure = null
                }
                is ApiResult.Failure -> {
                    notificationPreference = null
                    notificationPreferenceFailure = result.error
                    notificationPreferenceSaved = false
                }
            }
        } finally {
            if (sameMerchantSession()) notificationPreferenceLoading = false
        }
    }

    suspend fun refreshNotifications(showLoading: Boolean = true, expectedMessageId: String? = null) {
        if (!sameMerchantSession()) return
        val requestedIncludeArchived = includeArchivedNotifications
        fun currentRequest() = sameMerchantSession() && requestedIncludeArchived == includeArchivedNotifications
        notificationReads.withLock {
            if (!currentRequest()) return
            if (showLoading) {
                notificationsLoading = true
                notificationActionFailed = false
                notificationPreferenceSaved = false
            }
            try {
                // Foreground order attention depends on its own app preference and the paid queue.
                if (expectedMessageId == null && !notificationPreferenceSaving) {
                    readNotificationPreference()
                    if (!currentRequest()) return
                }
                var snapshot = notificationsRepository.loadInboxSnapshot(requestedIncludeArchived)
                if (!currentRequest()) return
                if (expectedMessageId != null) {
                    // The WebSocket may arrive before the outbox worker commits the inbox row.
                    repeat(2) { attempt ->
                        if (!snapshot.isOffline && snapshot.notifications.none { it.id == expectedMessageId }) {
                            delay((attempt + 1) * 250L)
                            if (!currentRequest()) return
                            snapshot = notificationsRepository.loadInboxSnapshot(requestedIncludeArchived)
                            if (!currentRequest()) return
                        }
                    }
                }
                notifications = snapshot.notifications
                notificationsOffline = snapshot.isOffline
            } finally {
                if (currentRequest()) notificationsLoading = false
            }
        }
    }

    fun replaceNotification(updated: VendorNotification) {
        notifications = notifications.map { if (it.id == updated.id) updated else it }
    }

    fun handleNotificationAction(
        notification: VendorNotification,
        action: suspend (String) -> ApiResult<VendorNotification>,
    ) {
        scope.launch {
            if (!sameMerchantSession()) return@launch
            notificationActionFailed = false
            notificationPreferenceSaved = false
            val result = action(notification.id)
            if (!sameMerchantSession()) return@launch
            when (result) {
                is ApiResult.Success -> replaceNotification(result.value)
                is ApiResult.Failure -> notificationActionFailed = true
            }
        }
    }

    fun saveNotificationPreference(preference: VendorNotificationPreference) {
        if (!sameMerchantSession() || notificationPreferenceLoading || notificationPreferenceSaving ||
            notificationPreference?.eventType != preference.eventType
        ) return
        notificationPreferenceSaving = true
        notificationPreferenceSaved = false
        notificationPreferenceFailure = null
        incomingRinger.stop()
        scope.launch {
            try {
                notificationReads.withLock {
                    if (!sameMerchantSession()) return@withLock
                    val write = notificationsRepository.savePreference(preference)
                    if (!sameMerchantSession()) return@withLock
                    // A missing response can follow a recorded update. Confirm the effective row either way.
                    readNotificationPreference()
                    if (!sameMerchantSession()) return@withLock
                    val confirmed = notificationPreference
                    notificationPreferenceSaved = confirmed?.copy(id = preference.id) == preference
                    if (!notificationPreferenceSaved && confirmed != null) {
                        notificationPreferenceFailure = (write as? ApiResult.Failure)?.error
                            ?: ApiFailure(ApiFailureKind.Unexpected, statusCode = 409)
                    }
                }
            } finally {
                if (sameMerchantSession()) notificationPreferenceSaving = false
            }
        }
    }

    fun selectNegotiation(threadId: String?, action: NegotiationActionSelection? = null) {
        if (negotiationActionInProgressId != null) return
        negotiationReadGeneration++
        selectedNegotiationId = threadId
        selectedNegotiationAction = action
        negotiationDetail = negotiations.firstOrNull { it.id == threadId }
        negotiationReplyPending = false
        negotiationDetailCurrent = false
        negotiationDetailFailure = null
        negotiationsLoading = true
    }

    fun openNegotiations(threadId: String? = null) {
        if (!sameMerchantSession() || shopPickerOpen || negotiationActionInProgressId != null) return
        selectNegotiation(threadId)
        if (!isNegotiationsOpen()) {
            destinations = destinations.filterNot { it == VendorSection.Negotiations } + VendorSection.Negotiations
        }
    }

    suspend fun refreshNegotiations(includeInbox: Boolean = false, afterReply: Boolean = false) {
        if (!sameMerchantSession() || !isNegotiationsOpen() || !workspaceResumed ||
            (!afterReply && negotiationActionInProgressId != null)
        ) return
        val threadId = selectedNegotiationId
        val generation = ++negotiationReadGeneration
        fun current() = sameMerchantSession() && isNegotiationsOpen() && workspaceResumed &&
            negotiationReadGeneration == generation && selectedNegotiationId == threadId
        val readInbox = includeInbox || threadId == null
        negotiationsLoading = true
        if (threadId != null) {
            negotiationDetailCurrent = false
            negotiationDetailFailure = null
        }
        if (readInbox) negotiationListFailure = null
        try {
            negotiationRequests.withLock {
                if (!current()) return
                if (threadId != null) {
                    val pendingBeforeRead = negotiationRepository.pendingReply(threadId)
                    val result = negotiationRepository.getThread(threadId)
                    if (!current()) return
                    when (result) {
                        is ApiResult.Success -> {
                            negotiationDetail = result.value
                            negotiationReplyPending = negotiationRepository.hasPendingReply(threadId)
                            if (pendingBeforeRead != null && !negotiationReplyPending) {
                                negotiationDrafts.clearRetriedReply(threadId, pendingBeforeRead)
                                negotiationActionFailures.remove(threadId)
                            }
                            negotiationDetailCurrent = true
                            negotiations = negotiations.map { if (it.id == threadId) result.value else it }
                        }
                        is ApiResult.Failure -> {
                            negotiationDetailFailure = result.error
                            if (result.error.kind in setOf(ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired, ApiFailureKind.NotFound)) {
                                negotiationDetail = null
                                negotiations = negotiations.filterNot { it.id == threadId }
                                negotiationReplyPending = false
                            }
                        }
                    }
                }
                if (readInbox) {
                    val result = negotiationRepository.listThreads(activeSession.merchantId)
                    if (!current()) return
                    when (result) {
                        is ApiResult.Success -> negotiations = result.value
                        is ApiResult.Failure -> {
                            negotiationListFailure = result.error
                            if (result.error.kind == ApiFailureKind.PermissionDenied || result.error.kind == ApiFailureKind.SessionExpired) {
                                negotiations = emptyList()
                            }
                        }
                    }
                }
            }
        } finally {
            if (sameMerchantSession() && negotiationReadGeneration == generation) negotiationsLoading = false
        }
    }

    fun submitNegotiationReply(reply: NegotiationReply?) {
        val thread = negotiationDetail ?: return
        if (!sameMerchantSession() || !workspaceResumed || !isNegotiationsOpen() || shopPickerOpen ||
            negotiationActionInProgressId != null || negotiationsLoading || selectedNegotiationId != thread.id ||
            thread.merchantId != activeSession.merchantId || !negotiationDetailCurrent
        ) return
        if (reply == null) {
            if (!negotiationReplyPending) return
        } else if (negotiationReplyPending || reply.thread != thread || reply.action !in thread.allowedActions) return
        negotiationActionInProgressId = thread.id
        negotiationDetailCurrent = false
        negotiationActionFailures.remove(thread.id)
        scope.launch {
            try {
                negotiationRequests.withLock {
                    if (!sameMerchantSession()) return@launch
                    val retried = if (reply == null) negotiationRepository.pendingReply(thread.id) else null
                    val result = when (reply?.action) {
                        null -> negotiationRepository.retryPendingReply(thread.id)
                        VendorNegotiationAction.ACCEPT -> negotiationRepository.accept(thread)
                        VendorNegotiationAction.REJECT -> negotiationRepository.reject(thread, reply.message)
                        VendorNegotiationAction.COUNTER_OFFER -> {
                            val amount = reply.amountCfa ?: return@launch
                            negotiationRepository.counter(thread, amount)
                        }
                        VendorNegotiationAction.MESSAGE -> negotiationRepository.message(thread, reply.message)
                    }
                    if (!sameMerchantSession()) return@launch
                    negotiationReplyPending = negotiationRepository.hasPendingReply(thread.id)
                    when (result) {
                        is ApiResult.Success -> {
                            negotiationDetail = result.value
                            negotiations = negotiations.map { if (it.id == thread.id) result.value else it }
                            if (reply != null) negotiationDrafts.clear(reply)
                            else if (retried != null && !negotiationReplyPending) negotiationDrafts.clearRetriedReply(thread.id, retried)
                        }
                        is ApiResult.Failure -> negotiationActionFailures[thread.id] = result.error
                    }
                }
                refreshNegotiations(includeInbox = true, afterReply = true)
            } finally {
                if (sameMerchantSession()) negotiationActionInProgressId = null
            }
        }
    }

    fun changeCatalogProduct(action: suspend () -> ApiResult<VendorCatalogDraftResult>) {
        if (catalogSaveInProgress || !sameMerchantSession()) return
        catalogSaveInProgress = true
        scope.launch {
            lastCatalogSaveState = null
            lastSavedCatalogProductId = null
            catalogSaveError = null
            try {
                catalogRequests.withLock {
                    if (!sameMerchantSession()) return@launch
                    val result = action()
                    if (!sameMerchantSession()) return@launch
                    applyLocalCatalogDrafts()
                    when (result) {
                        is ApiResult.Success -> {
                            result.value.cleanupFailure?.let { catalogDraftReadFailure = it }
                            if (result.value.state == CatalogDraftState.SERVER_SYNCED ||
                                result.value.state == CatalogDraftState.ARCHIVED
                            ) {
                                val saved = result.value.product
                                val updated = catalogSnapshot.products.filterNot { it.id == saved.id } + saved
                                catalogSnapshot = catalogSnapshot.copy(products = updated)
                            }
                            lastSavedCatalogProductId = result.value.product.id
                            lastCatalogSaveState = result.value.state
                        }
                        is ApiResult.Failure -> catalogSaveError = result.error
                    }
                }
            } finally { if (sameMerchantSession()) catalogSaveInProgress = false }
        }
    }

    fun saveProduct(product: CatalogProduct) = changeCatalogProduct {
        catalogRepository.saveProduct(activeSession.merchantId, product)
    }

    fun saveProductDraft(product: CatalogProduct) = changeCatalogProduct {
        catalogRepository.saveDraftLocally(activeSession.merchantId, product)
    }

    fun archiveCatalogProduct(product: CatalogProduct) = changeCatalogProduct {
        catalogRepository.archiveProduct(activeSession.merchantId, product)
    }

    fun retryProductCreate(product: CatalogProduct) = changeCatalogProduct {
        catalogRepository.retryCreate(activeSession.merchantId, product.id)
    }

    fun discardProductDraft(product: CatalogProduct) = changeCatalogProduct {
        when (val result = catalogRepository.discardDraft(activeSession.merchantId, product.id)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> ApiResult.Success(VendorCatalogDraftResult(product, CatalogDraftState.DISCARDED))
        }
    }

    fun changeProductAvailability(
        product: CatalogProduct,
        action: suspend (String) -> ApiResult<CatalogProduct>,
    ) {
        val reviewedRevision = product.revision ?: return
        if (catalogSaveInProgress || !sameMerchantSession()) return
        val merchantId = activeSession.merchantId
        val attempt = CatalogAvailabilityWriteResult(product.id, reviewedRevision)
        val stale = ApiFailure(ApiFailureKind.Unexpected, 409)
        availabilityWriteResult = null
        catalogSaveInProgress = true
        scope.launch {
            try {
                catalogRequests.withLock {
                    if (!sameMerchantSession()) return@launch
                    val current = catalogSnapshot.products.singleOrNull {
                        it.id == product.id && it.syncState == CatalogProductSyncState.SERVER_SYNCED
                    }
                    if (current?.revision != reviewedRevision) {
                        availabilityWriteResult = attempt.copy(error = stale)
                        return@launch
                    }
                    val result = action(merchantId)
                    if (!sameMerchantSession()) return@launch
                    availabilityWriteResult = when (result) {
                        is ApiResult.Failure -> attempt.copy(error = result.error)
                        is ApiResult.Success -> {
                            val confirmed = result.value
                            val revision = confirmed.revision
                            if (confirmed.id != product.id || revision == null || revision < reviewedRevision) {
                                attempt.copy(error = stale)
                            } else {
                                catalogSnapshot = catalogSnapshot.copy(products = catalogSnapshot.products.map {
                                    if (it.id == product.id) confirmed else it
                                })
                                attempt.copy(confirmedRevision = revision)
                            }
                        }
                    }
                }
            } finally { if (sameMerchantSession()) catalogSaveInProgress = false }
        }
    }

    fun setProductActive(product: CatalogProduct, active: Boolean) = changeProductAvailability(product) { merchantId ->
        catalogRepository.setProductActive(merchantId, product, active)
    }

    fun setProductAvailability(product: CatalogProduct, outOfStock: Boolean) = changeProductAvailability(product) { merchantId ->
        catalogRepository.setProductAvailability(merchantId, product, outOfStock)
    }

    fun updateCatalogAvailability(product: CatalogProduct, change: CatalogAvailabilityChange) =
        changeProductAvailability(product) { merchantId ->
            when (val result = catalogRepository.updateAvailability(merchantId, product, change)) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> {
                    if (sameMerchantSession() && result.value.state == CatalogDraftState.ARCHIVED) {
                        result.value.cleanupFailure?.let { catalogDraftReadFailure = it }
                        applyLocalCatalogDrafts()
                    }
                    ApiResult.Success(result.value.product)
                }
            }
        }

    fun saveProductOptions(product: CatalogProduct, reviewedRevision: Long, groups: List<CatalogFoodOptionGroup>) {
        val repository = catalogRepository as? NetworkVendorCatalogRepository ?: return
        if (catalogSaveInProgress || !sameMerchantSession()) return
        val merchantId = activeSession.merchantId
        val attempt = CatalogOptionsWriteResult(product.id, reviewedRevision)
        optionsWriteResult = null
        catalogSaveInProgress = true
        scope.launch {
            try {
                catalogRequests.withLock {
                    if (!sameMerchantSession()) return@launch
                    val result = repository.saveOptions(merchantId, product, reviewedRevision, groups)
                    if (!sameMerchantSession()) return@launch
                    if (result is ApiResult.Failure) {
                        optionsWriteResult = attempt.copy(error = result.error)
                        return@launch
                    }

                    val saved = (result as ApiResult.Success).value
                    val current = catalogSnapshot.products.singleOrNull { it.id == product.id }
                    val confirmedRevision = saved.revision?.takeIf { it >= reviewedRevision && it - reviewedRevision <= 1 }
                    if (current?.revision == reviewedRevision && confirmedRevision != null) {
                        val confirmed = current.copy(foodOptionGroups = saved.groups, revision = confirmedRevision)
                        catalogSnapshot = catalogSnapshot.copy(products = catalogSnapshot.products.map {
                            if (it.id == confirmed.id) confirmed else it
                        })
                        optionsWriteResult = attempt.copy(confirmedRevision = confirmedRevision)
                        return@launch
                    }

                    val readback = repository.listServerProducts(merchantId)
                    if (!sameMerchantSession()) return@launch
                    catalogSnapshot = catalogSnapshot.refreshed(readback, catalogRepository.localDrafts(merchantId), Clock.System.now())
                    optionsWriteResult = when (readback) {
                        is ApiResult.Failure -> attempt.copy(error = readback.error)
                        is ApiResult.Success -> {
                            val confirmed = readback.value.singleOrNull { it.id == product.id }?.takeIf {
                                it.foodOptionGroups == saved.groups && (saved.revision == null || it.revision == saved.revision)
                            }
                            val revision = confirmed?.revision
                            if (revision != null) attempt.copy(confirmedRevision = revision) else {
                                attempt.copy(error = ApiFailure(ApiFailureKind.Unexpected, 409))
                            }
                        }
                    }
                }
            } finally { if (sameMerchantSession()) catalogSaveInProgress = false }
        }
    }

    suspend fun loadConfirmedProductPhoto(product: CatalogProduct): ByteArray? {
        val repository = catalogRepository as? NetworkVendorCatalogRepository ?: return null
        if (!sameMerchantSession()) return null
        val result = repository.confirmedPhoto(activeSession.merchantId, product)
        return (result as? ApiResult.Success)?.value?.takeIf { sameMerchantSession() }
    }

    suspend fun loadProductGallery(product: CatalogProduct): ApiResult<CatalogProductGallery> {
        val repository = catalogRepository as? NetworkVendorCatalogRepository
        if (repository == null || !sameMerchantSession()) return ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
        return repository.gallery(activeSession.merchantId, product)
    }

    suspend fun loadGalleryImage(product: CatalogProduct, source: String): ByteArray? {
        if (!sameMerchantSession() || product.merchantId != activeSession.merchantId) return null
        if (source == "/api/catalog/products/${product.id}/image" || source.managedGalleryPhotoId(product.id) != null) {
            val repository = catalogRepository as? NetworkVendorCatalogRepository ?: return null
            return (repository.confirmedPhoto(activeSession.merchantId, product, source) as? ApiResult.Success)
                ?.value?.takeIf { sameMerchantSession() }
        }
        val result = catalogMediaApiCall { galleryPreviewClient?.load(source) }
        return (result as? ApiResult.Success)?.value?.takeIf { sameMerchantSession() }
    }

    suspend fun writeProductGallery(
        product: CatalogProduct,
        operation: suspend (NetworkVendorCatalogRepository, String) -> ApiResult<CatalogProductGallery>,
    ): ApiResult<CatalogProductGallery> {
        val repository = catalogRepository as? NetworkVendorCatalogRepository
        val unavailable = ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
        if (repository == null || !sameMerchantSession()) return unavailable
        if (catalogSaveInProgress) return ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected))
        catalogSaveInProgress = true
        try {
            return catalogRequests.withLock {
                if (!sameMerchantSession()) return@withLock unavailable
                val merchantId = activeSession.merchantId
                val result = operation(repository, merchantId)
                if (!sameMerchantSession()) return@withLock unavailable
                if (result is ApiResult.Success) {
                    val refreshed = repository.listServerProducts(merchantId)
                    if (!sameMerchantSession()) return@withLock unavailable
                    catalogSnapshot = catalogSnapshot.refreshed(refreshed, catalogRepository.localDrafts(merchantId), Clock.System.now())
                    val confirmed = (refreshed as? ApiResult.Success)?.value?.singleOrNull { it.id == product.id }
                    if (confirmed?.revision == result.value.revision) {
                        photoUpload = CatalogPhotoUpload(product.id, confirmedRevision = result.value.revision)
                    }
                }
                result
            }
        } finally {
            if (sameMerchantSession()) catalogSaveInProgress = false
        }
    }

    fun attachProductPhoto(
        product: CatalogProduct,
        capture: CatalogCameraResult.Captured,
        destination: CatalogCameraUploadTarget,
    ) {
        val repository = catalogRepository as? NetworkVendorCatalogRepository ?: return
        if (catalogSaveInProgress || !sameMerchantSession()) return
        val merchantId = activeSession.merchantId
        val capturedAt = capture.capturedAt
        val priorAttempt = photoUpload
        if (priorAttempt?.productId != product.id || priorAttempt.attemptedCaptureAt != capturedAt) {
            photoExpectedRevision = product.revision
        }
        val expectedRevision = photoExpectedRevision
        val uploading = CatalogPhotoUpload(product.id, uploading = true, attemptedCaptureAt = capturedAt, target = destination)
        photoUpload = uploading
        catalogSaveInProgress = true
        scope.launch {
            var refreshAfterConflict = false
            try {
                catalogRequests.withLock {
                    if (!sameMerchantSession()) return@launch
                    val result = repository.attachCameraPhoto(merchantId, product, capture.jpeg, deviceId, capturedAt, expectedRevision, destination) {
                        if (sameMerchantSession()) photoUpload = uploading.copy(confirming = true)
                    }
                    if (!sameMerchantSession()) return@launch
                    when (result) {
                        is ApiResult.Success -> {
                            catalogSnapshot = catalogSnapshot.copy(products = catalogSnapshot.products.map {
                                if (it.id == result.value.id) result.value else it
                            })
                            photoUpload = uploading.copy(
                                uploading = false,
                                completedCaptureAt = capturedAt,
                                confirmedRevision = result.value.revision,
                            )
                        }
                        is ApiResult.Failure -> {
                            photoUpload = uploading.copy(
                                uploading = false,
                                failure = result.error,
                                requiresNewCapture = result.error.requiresNewCatalogCapture(),
                            )
                            refreshAfterConflict = result.error.code in setOf("camera_photo_conflict", "catalog_gallery_stale")
                        }
                    }
                }
            } finally {
                if (sameMerchantSession()) {
                    if (photoUpload?.uploading == true) photoUpload = null
                    catalogSaveInProgress = false
                }
            }
            if (refreshAfterConflict && sameMerchantSession()) refreshCatalog()
        }
    }

    val orderJournal = remember(workspaceKey) {
        if (activeSession.localMode) null
        else VendorOrderMutationJournal(catalogDraftStore, operationDraftScope("order-mutations"))
    }
    val pendingOrderMutations = remember(workspaceKey) { mutableStateMapOf<String, PendingVendorOrderMutation>() }
    var orderRecoveryReady by remember(workspaceKey) { mutableStateOf(orderJournal == null) }
    var orderRecoveryUnavailable by remember(workspaceKey) { mutableStateOf(false) }
    var orderRecoveryRefresh by remember(workspaceKey) { mutableStateOf(0) }
    val unknownOrderOutcome = ApiFailure(ApiFailureKind.Unexpected)

    suspend fun recordOrderMutation(operation: PendingVendorOrderMutation): Boolean {
        val journal = orderJournal ?: return sameMerchantSession()
        if (!sameMerchantSession() || !orderRecoveryReady) return false
        if (pendingOrderMutations[operation.partId] == operation) return true
        val result = journal.record(operation)
        if (!sameMerchantSession()) return false
        return when (result) {
            is ApiResult.Success -> {
                pendingOrderMutations[operation.partId] = operation
                true
            }
            is ApiResult.Failure -> {
                orderRecoveryReady = false
                orderRecoveryUnavailable = true
                false
            }
        }
    }

    suspend fun clearOrderMutation(operation: PendingVendorOrderMutation) {
        val journal = orderJournal ?: return
        if (!sameMerchantSession() || pendingOrderMutations[operation.partId] != operation) return
        val result = journal.clear(operation)
        if (!sameMerchantSession()) return
        when (result) {
            is ApiResult.Success -> pendingOrderMutations.remove(operation.partId)
            is ApiResult.Failure -> {
                orderRecoveryReady = false
                orderRecoveryUnavailable = true
            }
        }
    }

    fun replaceMerchantOrder(updated: MerchantSubOrder) {
        val closed = updated.isMerchantHistory()
        fun replace(orders: List<MerchantSubOrder>): List<MerchantSubOrder> =
            if (closed) orders.filterNot { it.id == updated.id }
            else orders.map { order -> if (order.id == updated.id) updated else order }

        dashboardOrders = replace(dashboardOrders)
        lastConfirmedDashboardOrders = lastConfirmedDashboardOrders?.let(::replace)
        if (closed) {
            merchantOrderHistory = listOf(updated) + merchantOrderHistory.filterNot { it.id == updated.id }
            orderHistoryRefresh++
        }
    }

    suspend fun applyOrderResponse(
        attempt: VendorOrderResponseAttempt,
        update: VendorOrderResponseUpdate,
        firstSubmission: Boolean = false,
    ) {
        val settled = !update.notice.canCheckStatus && (update.order != null ||
            update.notice.feedback in setOf(VendorOrderResponseFeedback.Expired, VendorOrderResponseFeedback.Changed) ||
            (firstSubmission && update.submissionFailure?.statusCode in setOf(400, 422, 429)))
        if (settled) clearOrderMutation(PendingVendorOrderMutation.Response(attempt))
        if (!sameMerchantSession()) return
        val pending = update.notice.canCheckStatus || pendingOrderMutations[attempt.partId] is PendingVendorOrderMutation.Response
        if (pending) {
            unresolvedOrderResponses[attempt.partId] = UnconfirmedMerchantResponse(attempt, update.submissionFailure ?: unknownOrderOutcome)
        } else {
            unresolvedOrderResponses.remove(attempt.partId)
        }
        val notice = update.notice.copy(canCheckStatus = pending && !settled, canRetry = update.notice.canRetry && !settled)
        if (orderResponseNotices[attempt.partId] != notice) {
            orderResponseNotices[attempt.partId] = notice
            latestOrderResponseId = attempt.partId
        }
        val order = update.order ?: return
        replaceMerchantOrder(order)
        if (!order.canRespondToMerchantOrder()) {
            incomingOrders.onHandled(order.id)
            orderResponseDrafts.clear(order.id)
            activityRefresh++
        }
        if (detailOrder?.id == order.id) {
            detailReadGeneration++
            detailLoading = false
            detailOffline = false
            detailOrder = order
            detailSla = order.sla
        }
    }

    suspend fun applyOrderPacking(attempt: VendorPackingAttempt, update: VendorPackingUpdate, firstSubmission: Boolean = false) {
        val settled = !update.notice.canCheckStatus && (update.order != null ||
            update.notice.feedback == VendorPackingFeedback.Changed ||
            (firstSubmission && (update.notice.feedback == VendorPackingFeedback.InvalidPackageCount ||
                update.submissionFailure?.statusCode in setOf(400, 422, 429))))
        if (settled) clearOrderMutation(PendingVendorOrderMutation.Packing(attempt))
        if (!sameMerchantSession()) return
        val pending = !settled && (update.notice.canCheckStatus || pendingOrderMutations[attempt.partId] is PendingVendorOrderMutation.Packing)
        val previous = orderPacking[attempt.partId] ?: OrderPackingState()
        orderPacking[attempt.partId] = previous.copy(
            running = false,
            attempt = attempt.takeIf { pending },
            notice = update.notice.copy(canCheckStatus = pending, canRetry = pending && update.notice.canRetry),
            submissionFailure = update.submissionFailure,
        )
        val confirmed = update.order ?: return
        replaceMerchantOrder(confirmed)
        activityRefresh++
        if (detailOrder?.id == confirmed.id) {
            detailReadGeneration++
            detailOrder = confirmed
            detailSla = confirmed.sla
            detailLoading = false
            detailOffline = false
        }
    }

    suspend fun reconcilePackingSnapshot(order: MerchantSubOrder): Boolean {
        val state = orderPacking[order.id] ?: return false
        val attempt = state.attempt ?: return false
        if (state.running) return false
        val feedback = attempt.confirmedBy(order)
            ?: VendorPackingFeedback.Changed.takeUnless { attempt.stillAwaitingAction(order) }
            ?: return false
        applyOrderPacking(attempt, VendorPackingUpdate(order, VendorPackingNotice(feedback)))
        return true
    }

    suspend fun cancellationResult(
        attempt: MerchantCancellationAttempt,
        update: MerchantCancellationUpdate,
        firstSubmission: Boolean = false,
    ): OrderCancellationPanelState {
        val operation = PendingVendorOrderMutation.Cancellation(attempt)
        val invalidRequest = firstSubmission && update is MerchantCancellationUpdate.Failed && update.submissionRejected &&
            update.error.statusCode in setOf(400, 422)
        if (update is MerchantCancellationUpdate.Recorded || update is MerchantCancellationUpdate.Changed || invalidRequest) {
            clearOrderMutation(operation)
        }
        return when (update) {
            is MerchantCancellationUpdate.Recorded -> OrderCancellationPanelState(operation = update.operation)
            is MerchantCancellationUpdate.Changed -> OrderCancellationPanelState(
                eligibility = update.eligibility,
                operation = update.existingOperation,
                statusChanged = true,
            )
            is MerchantCancellationUpdate.Unconfirmed -> OrderCancellationPanelState(
                attempt = attempt, failure = update.error, canRetry = update.canRetry,
            )
            is MerchantCancellationUpdate.Failed -> OrderCancellationPanelState(
                attempt = attempt.takeIf { pendingOrderMutations[operation.partId] == operation }, failure = update.error,
            )
        }
    }

    suspend fun readOrderCancellation(order: MerchantSubOrder) {
        if (activeSession.localMode || !sameMerchantSession() || order.merchantId != activeSession.merchantId ||
            (!order.mayHaveCancellation() && order.id !in orderCancellations)
        ) return
        val previous = orderCancellations[order.id] ?: OrderCancellationPanelState()
        if (previous.busy) return
        val loading = previous.copy(busy = true)
        orderCancellations[order.id] = loading
        try {
            val merchantId = activeSession.merchantId
            val attempt = previous.attempt
            val state = if (attempt != null) {
                cancellationResult(attempt, fulfillmentRepository.checkCancellation(attempt))
            } else when (val eligibility = fulfillmentRepository.getCancellationEligibility(order.id, merchantId)) {
                is ApiResult.Success -> when (val history = fulfillmentRepository.getCancellationHistory(order.id, merchantId)) {
                    is ApiResult.Success -> OrderCancellationPanelState(
                        eligibility = eligibility.value,
                        operation = history.value.singleOrNull(),
                        statusChanged = previous.statusChanged,
                    )
                    is ApiResult.Failure -> OrderCancellationPanelState(failure = history.error)
                }
                // Older API deployments expose the paid order detail without cancellation endpoints.
                is ApiResult.Failure -> OrderCancellationPanelState(failure = eligibility.error.takeUnless {
                    it.kind == ApiFailureKind.NotFound && it.code == null
                })
            }
            if (sameMerchantSession() && orderCancellations[order.id] === loading) orderCancellations[order.id] = state
        } finally {
            if (sameMerchantSession() && orderCancellations[order.id] === loading) orderCancellations[order.id] = previous
        }
    }

    fun clearOrderReadAccess(error: ApiFailure) {
        orderReadGeneration++
        orderHistoryRefresh++
        ordersLoading = false
        orderHistoryLoading = false
        incomingOrders.invalidate()
        incomingRinger.stop()
        incomingPresentation = null
        dashboardOrders = emptyList()
        lastConfirmedDashboardOrders = null
        merchantOrderHistory = emptyList()
        dashboardOrderHistory = null
        ordersCheckedAt = null
        historyCheckedAt = null
        cachedActiveOrders = null
        cachedOrderHistory = null
        ordersReadFailure = error
        dashboardConnectionState = DashboardConnectionState.ErrorFallback
        closeOrderDetail()
        if (!activeSession.localMode) authScope.launch { orderCache.clear(orderCacheScope) }
    }

    suspend fun loadOrderDetail(
        subOrderId: String,
        fallback: MerchantSubOrder? = null,
        showLoading: Boolean = true,
        fromNotification: Boolean = false,
    ): ApiResult<MerchantSubOrder>? {
        if (!sameMerchantSession() || !workspaceResumed) return null
        val generation = ++detailReadGeneration
        handoffRefresh++
        fun current() = sameMerchantSession() && workspaceResumed && detailReadGeneration == generation
        if (showLoading) detailLoading = true
        detailOffline = false
        detailOrder = fallback
        detailSla = null
        try {
            val orderResult = fulfillmentRepository.getSubOrder(subOrderId, activeSession.merchantId)
            if (!current()) return null
            if (fromNotification && (destinations.last() != VendorSection.Notifications || shopPickerOpen)) return null
            when (orderResult) {
                is ApiResult.Success -> {
                    if (fromNotification) {
                        focusedIncomingOrderId = orderResult.value.id
                        openSection(VendorSection.Orders)
                    }
                    detailOrder = orderResult.value
                    val slaResult = fulfillmentRepository.getSla(subOrderId, activeSession.merchantId)
                    if (!current()) return null
                    detailSla = when (slaResult) {
                        is ApiResult.Success -> slaResult.value
                        is ApiResult.Failure -> orderResult.value.sla
                    }
                    reconcilePackingSnapshot(orderResult.value)
                    readOrderCancellation(orderResult.value)
                }
                is ApiResult.Failure -> if (orderResult.error.isOrderAccessDenial()) {
                    clearOrderReadAccess(orderResult.error)
                } else if (fromNotification) {
                    notificationActionFailed = true
                } else if (fallback == null || !orderResult.error.isTemporaryOrderFailure()) {
                    closeOrderDetail()
                } else {
                    detailOffline = true
                }
            }
            return orderResult
        } finally {
            if (current()) detailLoading = false
        }
    }

    fun openIncomingOrder(order: MerchantSubOrder, keepFocus: Boolean = false, verifyBeforeActions: Boolean = false): Boolean {
        if (!sameMerchantSession() || !workspaceResumed || order.merchantId != activeSession.merchantId ||
            negotiationActionInProgressId != null
        ) return false
        publicPreviewOpen = false
        if (isNegotiationsOpen()) {
            destinations = destinations.dropLast(1)
            negotiationReadGeneration++
        }
        closeOrderDetail()
        openSection(VendorSection.Orders)
        detailOrder = order
        detailSla = order.sla
        if (keepFocus) {
            focusedIncomingOrderId = order.id
            silenceIncoming(order.id)
            if (verifyBeforeActions) detailLoading = true
            scope.launch { loadOrderDetail(order.id, fallback = order, showLoading = verifyBeforeActions) }
        }
        return true
    }

    suspend fun refreshMerchantOrders(showLoading: Boolean = true) {
        if (!sameMerchantSession() || !workspaceResumed || orderActionInProgressId != null || (!showLoading && ordersLoading)) return
        val requestGeneration = ++orderReadGeneration
        fun current() = sameMerchantSession() && workspaceResumed && requestGeneration == orderReadGeneration
        val detailGeneration = detailReadGeneration
        val selected = detailOrder
        val selectedCouldLeaveQueue = selected != null &&
            (!selected.isMerchantHistory() || dashboardOrders.any { it.id == selected.id })
        if (showLoading) ordersLoading = true
        try {
            val readStarted = TimeSource.Monotonic.markNow()
            val result = fulfillmentRepository.listSubOrders(activeSession.merchantId)
            if (!current()) return
            when (result) {
                is ApiResult.Success -> {
                    val activeIds = result.value.mapTo(hashSetOf()) { it.id }
                    if (dashboardOrders.any { it.id !in activeIds }) orderHistoryRefresh++
                    dashboardOrders = result.value
                    lastConfirmedDashboardOrders = result.value
                    val syncedAt = Clock.System.now().toString()
                    ordersCheckedAt = syncedAt
                    if (ordersReadFailure?.isTemporaryOrderFailure() == true) orderHistoryRefresh++
                    if (!orderRecoveryReady && pendingOrderMutations.isNotEmpty() &&
                        ordersReadFailure?.kind in setOf(ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired)
                    ) orderRecoveryRefresh++
                    ordersReadFailure = null
                    if (!activeSession.localMode) incomingOrders.update(result.value, readStarted.elapsedNow().inWholeMilliseconds)
                    dashboardConnectionState = if (activeSession.localMode) DashboardConnectionState.Demo else DashboardConnectionState.Connected
                    if (!activeSession.localMode) {
                        val saved = orderCache.saveActive(orderCacheScope, result.value, syncedAt)
                        if (!current()) return
                        cachedActiveOrders = saved
                    }
                    for ((partId, pending) in unresolvedOrderResponses.toList()) {
                        val queued = result.value.firstOrNull { it.id == partId }
                        val update = if (queued != null) {
                            VendorOrderResponseUpdate(queued, pending.attempt.readback(queued, pending.failure), pending.failure)
                        } else {
                            // Refused and expired parts can leave the live queue before the client sees the decision.
                            fulfillmentRepository.readOrderResponse(pending.attempt, pending.failure)
                        }
                        if (!current()) return
                        applyOrderResponse(pending.attempt, update)
                    }
                    for (queued in result.value) {
                        if (!reconcilePackingSnapshot(queued)) continue
                        if (detailOrder?.id == queued.id) readOrderCancellation(queued)
                        if (!current()) return
                    }
                    if (selected != null && detailGeneration == detailReadGeneration && !detailLoading) {
                        val confirmed = result.value.firstOrNull { it.id == selected.id }
                        if (showLoading || detailOffline || (confirmed == null && selectedCouldLeaveQueue)) {
                            // Paid parts can move out of the active queue while another shop or device acts.
                            loadOrderDetail(selected.id, fallback = confirmed ?: selected)
                        } else if (confirmed != null) {
                            val stageChanged = confirmed.status != selected.status
                            if (stageChanged || confirmed.sla != selected.sla) detailSla = confirmed.sla
                            detailOrder = confirmed
                            detailOffline = false
                            if (stageChanged) readOrderCancellation(confirmed)
                        }
                    }
                }
                is ApiResult.Failure -> {
                    incomingOrders.invalidate()
                    incomingRinger.stop()
                    incomingPresentation = null
                    dashboardOrders = emptyList()
                    ordersReadFailure = result.error
                    if (result.error.isOrderAccessDenial()) {
                        clearOrderReadAccess(result.error)
                        orderResponseNotices.clear()
                        latestOrderResponseId = null
                        unresolvedOrderResponses.clear()
                        orderCancellations.clear()
                        orderPacking.clear()
                        if (pendingOrderMutations.isNotEmpty()) {
                            orderRecoveryReady = false
                            orderRecoveryUnavailable = true
                        }
                    } else if (detailOrder != null) {
                        if (result.error.isTemporaryOrderFailure()) detailOffline = true else closeOrderDetail()
                    }
                    dashboardConnectionState = DashboardConnectionState.ErrorFallback
                }
            }
        } finally {
            if (current()) ordersLoading = false
        }
    }

    fun openNotificationOrder(notification: VendorNotification) {
        val orderId = notification.orderLinkFor(workspaceKey) ?: return
        if (!sameMerchantSession() || shopPickerOpen) return
        closeOrderDetail()
        notificationActionFailed = false
        scope.launch { loadOrderDetail(orderId, fromNotification = true) }
    }

    fun openNotificationNegotiation(notification: VendorNotification) {
        val threadId = notification.negotiationLinkFor(workspaceKey) ?: return
        if (currentSection != VendorSection.Notifications) return
        openNegotiations(threadId)
    }

    fun canStartOrderOperation(order: MerchantSubOrder): Boolean =
        orderRecoveryReady && orderActionInProgressId == null && sameMerchantSession() && workspaceResumed && !shopPickerOpen && !ordersLoading &&
            dashboardConnectionState != DashboardConnectionState.ErrorFallback &&
            !(detailOffline && detailOrder?.id == order.id) &&
            (activeSession.localMode || order.merchantId == activeSession.merchantId)

    fun runOrderResponse(
        order: MerchantSubOrder,
        attempt: VendorOrderResponseAttempt,
        checkAfterFailure: ApiFailure? = null,
    ) {
        orderReadGeneration++
        orderActionInProgressId = order.id
        orderActionFailed = false
        silenceIncoming(order.id)
        scope.launch {
            try {
                val firstSubmission = checkAfterFailure == null && attempt.partId !in pendingOrderMutations
                if (checkAfterFailure == null && !recordOrderMutation(PendingVendorOrderMutation.Response(attempt))) return@launch
                val update = if (checkAfterFailure != null) fulfillmentRepository.readOrderResponse(attempt, checkAfterFailure)
                else fulfillmentRepository.submitOrderResponse(attempt)
                if (sameMerchantSession()) applyOrderResponse(attempt, update, firstSubmission)
            } finally {
                if (sameMerchantSession()) orderActionInProgressId = null
            }
            if (sameMerchantSession()) refreshMerchantOrders(showLoading = false)
        }
    }

    fun checkOrderResponse(order: MerchantSubOrder) {
        if (!canStartOrderOperation(order)) return
        val pending = unresolvedOrderResponses[order.id] ?: return
        runOrderResponse(order, pending.attempt, checkAfterFailure = pending.failure)
    }

    fun retryOrderResponse(order: MerchantSubOrder) {
        if (!canStartOrderOperation(order) || orderResponseNotices[order.id]?.canRetry != true ||
            !order.canRespondToMerchantOrder() || dashboardConnectionState == DashboardConnectionState.ErrorFallback
        ) return
        val pending = unresolvedOrderResponses[order.id] ?: return
        runOrderResponse(order, pending.attempt)
    }

    fun runOrderCancellation(order: MerchantSubOrder, attempt: MerchantCancellationAttempt, checkOnly: Boolean) {
        if (activeSession.localMode || !canStartOrderOperation(order) || orderCancellations[order.id]?.busy == true) return
        orderReadGeneration++
        orderActionInProgressId = order.id
        orderActionFailed = false
        val working = OrderCancellationPanelState(attempt = attempt, busy = true)
        orderCancellations[order.id] = working
        scope.launch {
            try {
                val firstSubmission = !checkOnly && attempt.subOrderId !in pendingOrderMutations
                if (!checkOnly && !recordOrderMutation(PendingVendorOrderMutation.Cancellation(attempt))) return@launch
                val update = if (checkOnly) fulfillmentRepository.checkCancellation(attempt)
                    else fulfillmentRepository.submitCancellation(attempt)
                if (!sameMerchantSession() || orderCancellations[order.id] !== working) return@launch
                val state = cancellationResult(attempt, update, firstSubmission)
                if (!sameMerchantSession() || orderCancellations[order.id] !== working) return@launch
                orderCancellations[order.id] = state
                when (update) {
                    is MerchantCancellationUpdate.Recorded, is MerchantCancellationUpdate.Changed -> {
                        val readback = fulfillmentRepository.getSubOrder(order.id, activeSession.merchantId)
                        if (!sameMerchantSession()) return@launch
                        if (readback is ApiResult.Success) {
                            replaceMerchantOrder(readback.value)
                            if (detailOrder?.id == order.id) {
                                detailReadGeneration++
                                detailOrder = readback.value
                                detailSla = readback.value.sla
                                detailLoading = false
                                detailOffline = false
                            }
                        }
                        activityRefresh++
                    }
                    is MerchantCancellationUpdate.Unconfirmed, is MerchantCancellationUpdate.Failed -> Unit
                }
            } finally {
                if (sameMerchantSession()) {
                    if (orderCancellations[order.id] === working) orderCancellations[order.id] = working.copy(busy = false)
                    orderActionInProgressId = null
                }
            }
            if (sameMerchantSession()) refreshMerchantOrders(showLoading = false)
        }
    }

    fun submitOrderCancellation(order: MerchantSubOrder, action: MerchantCancellationAction, reason: String) {
        val panel = orderCancellations[order.id] ?: return
        if (order.id in pendingOrderMutations || panel.eligibility?.action != action || panel.holdsFulfillment || panel.failure != null ||
            orderPacking[order.id]?.holdsFulfillment == true ||
            detailLoading || detailOffline || dashboardConnectionState == DashboardConnectionState.ErrorFallback ||
            !isValidMerchantCancellationReason(reason)
        ) return
        runOrderCancellation(
            order,
            MerchantCancellationAttempt(order.id, activeSession.merchantId, activeSession.userId, action, reason),
            checkOnly = false,
        )
    }

    fun checkOrderCancellation(order: MerchantSubOrder) {
        if (!canStartOrderOperation(order)) return
        val attempt = orderCancellations[order.id]?.attempt
        if (attempt != null) runOrderCancellation(order, attempt, checkOnly = true)
        else scope.launch { readOrderCancellation(order) }
    }

    fun retryOrderCancellation(order: MerchantSubOrder) {
        val panel = orderCancellations[order.id]?.takeIf { it.canRetry } ?: return
        val attempt = panel.attempt ?: return
        runOrderCancellation(order, attempt, checkOnly = false)
    }

    fun runPackingAction(order: MerchantSubOrder, attempt: VendorPackingAttempt, checkOnly: Boolean) {
        val previous = orderPacking[order.id] ?: OrderPackingState()
        if (!canStartOrderOperation(order) || previous.running ||
            (!checkOnly && orderCancellations[order.id]?.holdsFulfillment == true)
        ) return
        orderReadGeneration++
        orderActionInProgressId = order.id
        orderActionFailed = false
        val working = previous.copy(running = true, attempt = attempt, notice = null)
        orderPacking[order.id] = working
        scope.launch {
            try {
                val firstSubmission = !checkOnly && attempt.partId !in pendingOrderMutations
                if (!checkOnly && !recordOrderMutation(PendingVendorOrderMutation.Packing(attempt))) return@launch
                val update = if (checkOnly) fulfillmentRepository.readPackingAction(attempt, previous.submissionFailure)
                    else fulfillmentRepository.submitPackingAction(attempt)
                if (!sameMerchantSession() || orderPacking[order.id] !== working) return@launch
                applyOrderPacking(attempt, update, firstSubmission)
                if (detailOrder?.id == order.id) {
                    update.order?.let { readOrderCancellation(it) }
                }
            } finally {
                if (sameMerchantSession()) {
                    if (orderPacking[order.id] === working) orderPacking[order.id] = previous
                    orderActionInProgressId = null
                }
            }
            if (sameMerchantSession()) refreshMerchantOrders(showLoading = false)
        }
    }

    fun checkPackingAction(order: MerchantSubOrder) {
        val state = orderPacking[order.id] ?: return
        val attempt = state.attempt ?: return
        if (state.notice?.canCheckStatus == true) runPackingAction(order, attempt, checkOnly = true)
    }

    fun retryPackingAction(order: MerchantSubOrder) {
        val state = orderPacking[order.id] ?: return
        val attempt = state.attempt ?: return
        if (state.notice?.canRetry == true) runPackingAction(order, attempt, checkOnly = false)
    }

    fun handleOrderAction(
        order: MerchantSubOrder,
        action: VendorOrderAction,
        reason: String?,
    ) {
        if (!canStartOrderOperation(order) || order.id in pendingOrderMutations || orderCancellations[order.id]?.holdsFulfillment == true ||
            orderPacking[order.id]?.holdsFulfillment == true
        ) return
        if (!activeSession.localMode &&
            (dashboardConnectionState == DashboardConnectionState.ErrorFallback || (detailOffline && detailOrder?.id == order.id))
        ) {
            orderActionFailed = true
            return
        }
        if (action == VendorOrderAction.Accept || action == VendorOrderAction.Reject) {
            if (!order.canRespondToMerchantOrder() || order.id in unresolvedOrderResponses) return
            val reasonToSend = reason?.trim()?.takeIf(String::isNotBlank)
            if (action == VendorOrderAction.Reject && reasonToSend == null) return
            runOrderResponse(order, VendorOrderResponseAttempt(order.id, activeSession.merchantId, order.displayReference, action, reasonToSend))
            return
        }
        val count = if (action == VendorOrderAction.MarkPacked) parsePackingPackageCount(reason) ?: return else null
        runPackingAction(order, VendorPackingAttempt(order.id, activeSession.merchantId, order.displayReference, action, count), checkOnly = false)
    }

    LaunchedEffect(orderJournal, workspaceResumed, orderRecoveryRefresh) {
        val journal = orderJournal ?: return@LaunchedEffect
        if (!workspaceResumed || orderRecoveryReady || !sameMerchantSession()) return@LaunchedEffect
        orderRecoveryUnavailable = false
        val restored = journal.load()
        if (!sameMerchantSession()) return@LaunchedEffect
        when (restored) {
            is ApiResult.Success -> {
                pendingOrderMutations.clear()
                for (operation in restored.value) {
                    pendingOrderMutations[operation.partId] = operation
                    when (operation) {
                        is PendingVendorOrderMutation.Response -> {
                            val attempt = operation.attempt
                            unresolvedOrderResponses[operation.partId] = UnconfirmedMerchantResponse(attempt, unknownOrderOutcome)
                            orderResponseNotices[operation.partId] = attempt.withoutReadback(unknownOrderOutcome)
                            latestOrderResponseId = operation.partId
                        }
                        is PendingVendorOrderMutation.Packing -> {
                            orderPacking[operation.partId] = OrderPackingState(
                                attempt = operation.attempt,
                                notice = VendorPackingNotice(VendorPackingFeedback.Unconfirmed, canCheckStatus = true),
                            )
                        }
                        is PendingVendorOrderMutation.Cancellation -> {
                            orderCancellations[operation.partId] = OrderCancellationPanelState(attempt = operation.attempt)
                        }
                    }
                }
                orderRecoveryReady = true
                if (restored.value.isNotEmpty()) refreshMerchantOrders(showLoading = false)
                val selected = detailOrder
                if (sameMerchantSession() && selected != null && selected.id in pendingOrderMutations) {
                    loadOrderDetail(selected.id, fallback = selected)
                }
            }
            is ApiResult.Failure -> orderRecoveryUnavailable = true
        }
    }

    LaunchedEffect(activityClient, dashboardVisible, workspaceResumed, activityRefresh, orderHistoryRefresh) {
        val client = activityClient ?: return@LaunchedEffect
        if (!dashboardVisible || !workspaceResumed || !sameMerchantSession()) return@LaunchedEffect
        val request = activityRefresh
        val historyRequest = orderHistoryRefresh
        fun current() = sameMerchantSession() && workspaceResumed &&
            destinations.last() == VendorSection.Dashboard && activityRefresh == request &&
            orderHistoryRefresh == historyRequest
        dashboardHistoryLoading = true
        try {
            val result = client.loadOrderHistory(activeSession.merchantId)
            if (!current()) return@LaunchedEffect
            when (result) {
                is ApiResult.Success -> {
                    dashboardOrderHistory = result.value
                    dashboardHistoryFailure = null
                }
                is ApiResult.Failure -> {
                    dashboardHistoryFailure = result.error
                    if (result.error.isOrderAccessDenial()) dashboardOrderHistory = null
                }
            }
        } finally {
            if (current()) dashboardHistoryLoading = false
        }
    }

    LaunchedEffect(activityClient, dashboardVisible, workspaceResumed, activityRefresh) {
        val client = activityClient ?: return@LaunchedEffect
        if (!dashboardVisible || !workspaceResumed || !sameMerchantSession()) return@LaunchedEffect
        val request = activityRefresh
        fun current() = sameMerchantSession() && workspaceResumed &&
            destinations.last() == VendorSection.Dashboard && activityRefresh == request
        activityPayoutsLoading = true
        try {
            val result = client.loadPayouts(activeSession.merchantId)
            if (!current()) return@LaunchedEffect
            when (result) {
                is ApiResult.Success -> {
                    activityPayouts = result.value
                    activityPayoutsFailure = null
                }
                is ApiResult.Failure -> {
                    activityPayouts = null
                    activityPayoutsFailure = result.error
                }
            }
        } finally {
            if (current()) activityPayoutsLoading = false
        }
    }

    LaunchedEffect(activityClient, currentSection, workspaceResumed, returnsRefresh) {
        val client = activityClient ?: return@LaunchedEffect
        if ((!dashboardVisible && currentSection != VendorSection.Returns) ||
            !workspaceResumed || !sameMerchantSession()
        ) return@LaunchedEffect
        val request = returnsRefresh
        fun current() = sameMerchantSession() && workspaceResumed &&
            destinations.last() == currentSection && returnsRefresh == request
        returnsLoading = true
        returnsFailure = null
        try {
            val result = client.loadReturns(activeSession.merchantId)
            if (!current()) return@LaunchedEffect
            when (result) {
                is ApiResult.Success -> {
                    merchantReturns = result.value
                    returnsCheckedAt = Clock.System.now().toString()
                }
                is ApiResult.Failure -> {
                    returnsFailure = result.error
                    if (result.error.kind == ApiFailureKind.PermissionDenied || result.error.kind == ApiFailureKind.SessionExpired) {
                        merchantReturns = null
                        returnsCheckedAt = null
                    }
                }
            }
        } finally {
            if (current()) returnsLoading = false
        }
    }

    LaunchedEffect(fulfillmentRepository, workspaceKey, workspaceResumed) {
        if (!workspaceResumed) {
            incomingOrders.invalidate()
            incomingPresentation = null
            incomingRinger.stop()
            return@LaunchedEffect
        }
        try {
            if (!activeSession.localMode && ordersReadFailure?.isOrderAccessDenial() != true) {
                val saved = orderCache.read(orderCacheScope)
                if (sameMerchantSession()) {
                    cachedActiveOrders = cachedActiveOrders ?: saved.active
                    cachedOrderHistory = cachedOrderHistory ?: saved.history
                }
            }
            refreshMerchantOrders(showLoading = true)
            if (!activeSession.localMode) while (isActive) {
                delay(5_000)
                refreshMerchantOrders(showLoading = false)
            }
        } finally {
            incomingOrders.invalidate()
            incomingPresentation = null
            incomingRinger.stop()
        }
    }

    val ordersVisible = currentSection == VendorSection.Orders
    val orderQueueOffline = ordersReadFailure?.isTemporaryOrderFailure() == true
    val handoffOrder = detailOrder?.takeIf {
        ordersVisible && workspaceResumed && !orderQueueOffline && !detailOffline && it.showsHandoff()
    }
    LaunchedEffect(workspaceKey, handoffOrder?.id, handoffOrder?.status, handoffOrder?.deliveredAt, handoffRefresh, workspaceResumed) {
        detailHandoff = null
        val part = handoffOrder ?: return@LaunchedEffect
        while (isActive && sameMerchantSession() && workspaceResumed && detailOrder?.id == part.id) {
            val result = fulfillmentRepository.getHandoff(part.id, activeSession.merchantId)
            if (!sameMerchantSession() || !workspaceResumed || detailOrder?.id != part.id) return@LaunchedEffect
            detailHandoff = result
            if (result is ApiResult.Success && result.value.handoffState == MerchantHandoffState.COLLECTED) break
            if (result is ApiResult.Failure && (result.error.statusCode == 405 || result.error.kind in setOf(
                    ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired, ApiFailureKind.NotFound,
                ))) break
            delay(5_000)
        }
    }
    val orderAccessDenied = ordersReadFailure?.isOrderAccessDenial() == true
    LaunchedEffect(fulfillmentRepository, ordersVisible, workspaceResumed, orderHistoryRefresh, orderQueueOffline, orderAccessDenied) {
        if (!ordersVisible || !workspaceResumed || !sameMerchantSession() || orderQueueOffline || orderAccessDenied
        ) {
            orderHistoryLoading = false
            return@LaunchedEffect
        }
        val request = orderHistoryRefresh
        fun current() = sameMerchantSession() && workspaceResumed &&
            destinations.last() == VendorSection.Orders && orderHistoryRefresh == request
        orderHistoryLoading = true
        orderHistoryFailure = null
        try {
            val result = fulfillmentRepository.listSubOrders(activeSession.merchantId, history = true)
            if (!current()) return@LaunchedEffect
            when (result) {
                is ApiResult.Success -> {
                    val history = result.value.filter { it.isMerchantHistory() }
                    merchantOrderHistory = history
                    val syncedAt = Clock.System.now().toString()
                    historyCheckedAt = syncedAt
                    if (!activeSession.localMode) {
                        val saved = orderCache.saveHistory(orderCacheScope, history, syncedAt)
                        if (current()) cachedOrderHistory = saved
                    }
                }
                is ApiResult.Failure -> {
                    orderHistoryFailure = result.error
                    if (result.error.isOrderAccessDenial()) clearOrderReadAccess(result.error)
                }
            }
        } finally {
            if (sameMerchantSession() && orderHistoryRefresh == request) orderHistoryLoading = false
        }
    }

    val incomingVisualEnabled = workspaceResumed && !activeSession.localMode && !authActionInProgress &&
        !shopPickerOpen && !storefrontOpen && !processingPushTap &&
        !notificationPreferenceSaving && notificationPreference?.inAppEnabled == true &&
        dashboardConnectionState == DashboardConnectionState.Connected && orderActionInProgressId == null &&
        negotiationActionInProgressId == null &&
        (focusedIncomingOrderId == null || focusedIncomingOrderId != detailOrder?.id)
    val currentIncomingVisualEnabled by rememberUpdatedState(incomingVisualEnabled)
    LaunchedEffect(workspaceKey, workspaceResumed, incomingOrders) {
        try {
            if (workspaceResumed && !activeSession.localMode) while (isActive) {
                incomingPresentation = incomingOrders.current(presentationAllowed = currentIncomingVisualEnabled)
                incomingReceiptIssue = !incomingOrders.receiptStorageAvailable
                waitingOrderCount = incomingOrders.waitingCount()
                delay(250)
            }
        } finally {
            incomingPresentation = null
            incomingRinger.stop()
        }
    }

    val incomingSoundEnabled = incomingVisualEnabled && notificationPreference?.pushEnabled == true
    LaunchedEffect(workspaceKey, incomingPresentation?.order?.id, incomingPresentation?.remainingRingMillis, incomingSoundEnabled) {
        val incoming = incomingPresentation
        if (incoming != null && incomingSoundEnabled && sameMerchantSession()) {
            incomingRinger.start(incoming.order.id, incoming.remainingRingMillis)
        } else incomingRinger.stop()
    }

    LaunchedEffect(catalogRepository, activeSession.merchantId) {
        refreshCatalog()
    }

    val readinessProductVersions = remember(catalogSnapshot.products) {
        catalogSnapshot.products.filter { it.syncState == CatalogProductSyncState.SERVER_SYNCED }
            .map { it.id to it.revision }.sortedBy { it.first }
    }
    val firstShopSection = currentSection in setOf(
        VendorSection.Dashboard, VendorSection.Store, VendorSection.Catalog, VendorSection.Account,
    )
    LaunchedEffect(firstShopClient, currentSection, workspaceResumed, publicPreviewOpen, firstShopRefresh,
        store.updatedAt, store.openStatus, readinessProductVersions, shopSuspended) {
        val client = firstShopClient ?: return@LaunchedEffect
        if ((!firstShopSection && !publicPreviewOpen) || !workspaceResumed || !sameMerchantSession()) return@LaunchedEffect
        firstShopLoading = true
        firstShopFailure = null
        try {
            val result = safeApiCall { client.get() }
            if (!sameMerchantSession()) return@LaunchedEffect
            when (result) {
                is ApiResult.Success -> firstShopReadiness = result.value
                is ApiResult.Failure -> {
                    if (result.error.kind == ApiFailureKind.PermissionDenied || result.error.kind == ApiFailureKind.SessionExpired) {
                        firstShopReadiness = null
                    }
                    firstShopFailure = result.error
                }
            }
        } finally {
            if (sameMerchantSession()) firstShopLoading = false
        }
    }

    fun openCatalogEntry(request: CatalogEntryRequest) {
        if (!sameMerchantSession()) return
        catalogEntryRequest = request
        openSection(VendorSection.Catalog)
        if (request is CatalogEntryRequest.Edit && !catalogLoading) {
            val saved = catalogSnapshot.products.firstOrNull { it.id == request.productId }
            val serverRevision = firstShopReadiness?.products?.firstOrNull { it.productId == request.productId }?.revision
            if (saved == null || (serverRevision != null && saved.revision != serverRevision)) {
                scope.launch { refreshCatalog() }
            }
        }
    }

    val publicPreviewIds = displayedReadiness?.takeIf { it.storefrontVisible }?.storefront?.products
        ?.map { it.id }?.toSet().orEmpty()

    val notificationSection = currentSection.takeIf {
        it == VendorSection.Notifications || it == VendorSection.NotificationSettings
    }
    val pushTimezone = remember(workspaceResumed) { runCatching { TimeZone.currentSystemDefault().id }.getOrNull() }
    val requestedPushState = Triple(devicePush, pushLocale, pushTimezone)
    LaunchedEffect(notificationsRepository, includeArchivedNotifications, notificationSection, workspaceResumed) {
        if (workspaceResumed) refreshNotifications(showLoading = true)
    }
    fun retryNotifications() {
        notificationTapUnavailable = false
        if (pushPermission == VendorPushPermission.GRANTED && devicePush.token == null) {
            onRequestPushPermission?.invoke()
        }
        pushRetry++
        scope.launch { refreshNotifications(showLoading = true) }
    }
    LaunchedEffect(workspaceKey, requestedPushState, workspaceResumed, shopPickerOpen, pushRetry) {
        if (activeSession.localMode || !workspaceResumed || shopPickerOpen || !sameMerchantSession()) return@LaunchedEffect
        if (requestedPushState == confirmedPushState) {
            pushSyncFailed = false
            return@LaunchedEffect
        }
        pushSyncFailed = false
        val token = requestedPushState.first.token
        val shouldRegister = pushPermission == VendorPushPermission.GRANTED && token != null
        val shouldRevoke = pushPermission == VendorPushPermission.DENIED
        if (!shouldRegister && !shouldRevoke) return@LaunchedEffect
        val platform = getPlatform().notificationPlatform
        while (sameMerchantSession() && workspaceResumed && !shopPickerOpen) {
            val result = if (shouldRevoke) notificationsRepository.revokeDevice(deviceId)
                else notificationsRepository.registerFcmToken(deviceId, requireNotNull(token), platform, pushLocale, pushTimezone)
            if (!sameMerchantSession() || requestedPushState.first != VendorPushBridge.deviceState.value) return@LaunchedEffect
            when (result) {
                is ApiResult.Success -> {
                    confirmedPushState = requestedPushState
                    pushSyncFailed = false
                    return@LaunchedEffect
                }
                is ApiResult.Failure -> {
                    pushSyncFailed = true
                    if (!result.error.canRetryPushRequest()) return@LaunchedEffect
                    delay(result.error.retryAfterMillis?.coerceAtLeast(10_000L) ?: 30_000L)
                }
            }
        }
    }

    LaunchedEffect(workspaceKey, pushActions.lastDelivery, workspaceResumed) {
        if (!activeSession.localMode && workspaceResumed && pushActions.lastDelivery != null) {
            refreshNotifications(showLoading = false)
        }
    }
    LaunchedEffect(workspaceKey, pushActions.pendingTap, workspaceResumed, shopPickerOpen, pushRetry, negotiationActionInProgressId) {
        val id = pushActions.pendingTap ?: return@LaunchedEffect
        if (activeSession.localMode || !workspaceResumed || shopPickerOpen || !sameMerchantSession() ||
            negotiationActionInProgressId != null
        ) return@LaunchedEffect
        fun currentTap() = sameMerchantSession() && workspaceResumed && !shopPickerOpen &&
            negotiationActionInProgressId == null && VendorPushBridge.notifications.value.pendingTap == id
        fun settleTap(failure: ApiFailure? = null) {
            if (!currentTap()) return
            notificationTapOffline = failure?.canRetryPushRequest() == true
            notificationTapUnavailable = failure != null && !notificationTapOffline
            if (!notificationTapOffline) VendorPushBridge.finishTap(id)
        }
        processingPushTap = true
        notificationTapOffline = false
        notificationTapUnavailable = false
        try {
            val result = notificationsRepository.notification(id)
            if (!currentTap()) return@LaunchedEffect
            openSection(VendorSection.Notifications)
            when (result) {
                is ApiResult.Success -> {
                    val notification = result.value
                    if (notification.archived) {
                        settleTap(ApiFailure(ApiFailureKind.NotFound))
                    } else {
                        val orderId = notification.orderLinkFor(workspaceKey)
                        val threadId = notification.negotiationLinkFor(workspaceKey)
                        if (orderId != null) {
                            closeOrderDetail()
                            notificationActionFailed = false
                            val orderReadback = loadOrderDetail(orderId, fromNotification = true)
                            if (!currentTap()) return@LaunchedEffect
                            when (orderReadback) {
                                is ApiResult.Success -> settleTap()
                                is ApiResult.Failure -> {
                                    notificationActionFailed = false
                                    settleTap(orderReadback.error)
                                }
                                null -> if (destinations.last() != VendorSection.Notifications) settleTap()
                            }
                        } else {
                            if (threadId != null) openNegotiations(threadId)
                            settleTap()
                        }
                    }
                }
                is ApiResult.Failure -> settleTap(result.error)
            }
        } finally {
            processingPushTap = false
        }
    }

    LaunchedEffect(negotiationRepository, negotiationsOpen, selectedNegotiationId, workspaceResumed) {
        if (negotiationsOpen && workspaceResumed) refreshNegotiations()
        else negotiationDetailCurrent = false
    }
    LaunchedEffect(negotiationRepository, dashboardVisible, workspaceResumed, dashboardNegotiationsRefresh) {
        if (!dashboardVisible || !workspaceResumed || !sameMerchantSession()) return@LaunchedEffect
        val request = dashboardNegotiationsRefresh
        fun current() = sameMerchantSession() && workspaceResumed &&
            destinations.last() == VendorSection.Dashboard && dashboardNegotiationsRefresh == request
        dashboardNegotiationsLoading = true
        dashboardNegotiationsFailure = null
        try {
            val result = negotiationRequests.withLock {
                if (!current()) return@LaunchedEffect
                negotiationRepository.listThreads(activeSession.merchantId)
            }
            if (!current()) return@LaunchedEffect
            when (result) {
                is ApiResult.Success -> dashboardNegotiations = result.value
                is ApiResult.Failure -> {
                    dashboardNegotiationsFailure = result.error
                    if (result.error.kind == ApiFailureKind.PermissionDenied || result.error.kind == ApiFailureKind.SessionExpired) {
                        dashboardNegotiations = null
                    }
                }
            }
        } finally {
            if (current()) dashboardNegotiationsLoading = false
        }
    }
    LaunchedEffect(negotiationEvents, workspaceResumed, activeSession.accessToken) {
        val events = negotiationEvents ?: return@LaunchedEffect
        val token = activeSession.accessToken?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        if (!workspaceResumed) return@LaunchedEffect
        events.listen(workspaceKey, token) { signal ->
            if (!sameMerchantSession() || !workspaceResumed) return@listen
            if (isNegotiationsOpen()) refreshNegotiations(includeInbox = true)
            else if (destinations.last() == VendorSection.Dashboard) dashboardNegotiationsRefresh++
            refreshNotifications(showLoading = false, expectedMessageId = (signal as? VendorNegotiationSignal.Updated)?.messageId)
        }
    }
    val nextNegotiationExpiry = remember(negotiationsOpen, selectedNegotiationId, negotiations, negotiationDetail) {
        if (!negotiationsOpen) null
        else {
            val checkedAt = Clock.System.now()
            val threads = if (selectedNegotiationId == null) negotiations else listOfNotNull(negotiationDetail)
            threads.asSequence()
                .filter { it.status == VendorNegotiationStatus.ACCEPTED }
                .mapNotNull { it.lockExpiresAt?.let { deadline -> runCatching { Instant.parse(deadline) }.getOrNull() } }
                .filter { selectedNegotiationId != null || it > checkedAt }
                .minOrNull()
        }
    }
    LaunchedEffect(negotiationsOpen, selectedNegotiationId, workspaceResumed, nextNegotiationExpiry) {
        if (!negotiationsOpen || !workspaceResumed) return@LaunchedEffect
        val expiresAt = nextNegotiationExpiry ?: return@LaunchedEffect
        delay((expiresAt - Clock.System.now()).inWholeMilliseconds.coerceAtLeast(0) + 1)
        refreshNegotiations(includeInbox = true)
    }

    fun navigateBack() {
        if (isNegotiationsOpen() && negotiationActionInProgressId != null) return
        when {
            isNegotiationsOpen() && selectedNegotiationId != null -> selectNegotiation(null)
            currentSection == VendorSection.Orders && detailOrder != null -> closeOrderDetail()
            destinations.size > 1 -> destinations = destinations.dropLast(1)
        }
    }
    // Child editors and Material dialogs handle Back before the workspace history.
    VendorBackHandler(enabled = destinations.size > 1, onBack = ::navigateBack)

    val openOrder = detailOrder.takeIf { currentSection == VendorSection.Orders }
    val catalogUsesOwnHeader = currentSection == VendorSection.Catalog
    val notificationsUnread = notifications.count { it.unread && !it.archived }
    val showBack = if (currentSection.isOrdersWorkspace()) ordersWorkspaceShowsBack
        else currentSection !in VendorPrimarySections
    val viewingStore = currentSection == VendorSection.Store
    val viewingReturns = currentSection == VendorSection.Returns
    val viewingHelp = currentSection == VendorSection.SellerHelp
    val showStoreStatus = viewingStore && ((storeBusy && storeShowLoading) || storeFailure != null || storePendingRetry || storeMayDiscardPending)
    val shopName = activeShop?.name?.takeIf(String::isNotBlank)
        ?: approvedShopSetup?.takeIf { it.approvedMerchantId == activeSession.merchantId }
            ?.businessName?.takeIf(String::isNotBlank)
        ?: displayedReadiness?.storefront?.name?.takeIf(String::isNotBlank)
    val dashboardShopName = shopName ?: activeSession.displayName.takeIf { activeSession.localMode && it.isNotBlank() }
        ?: appText(Res.string.nav_dashboard)
    val firstShopDraftId = catalogSnapshot.products.firstOrNull {
        it.syncState == CatalogProductSyncState.LOCAL_DRAFT &&
            it.draftTargetId == null && it.merchantId == activeSession.merchantId
    }?.id
    val firstShopStep = displayedReadiness?.dashboardNextStep(firstShopDraftId)
    val showDashboardSetup = firstShopClient != null && !shopSuspended && (
        firstShopFailure != null || firstShopStep != null && firstShopStep != FirstShopNextStep.PreviewStorefront
    )
    val storeSubtitle = if (viewingStore) {
        val timezone = store.takeUnless { it.openStatus == "UNAVAILABLE" }?.editableStoreSettings()?.timezone
        listOfNotNull(shopName, timezone).joinToString(" · ").takeIf(String::isNotBlank)
    } else null

    fun refreshStore() {
        scope.launch { updateStore { storeRepository.getAvailability(activeSession.merchantId) } }
    }

    val setupNotice = applicationFollowUp?.takeIf { followUp ->
        !activeSession.localMode && rememberedUser?.let(followUp::pendingSetupShop) == activeSession.merchantId
    }
    if (setupNotice != null && moderation?.snapshot?.suspension == null && currentSection != VendorSection.Moderation) {
        fun proceedToShop(addProduct: Boolean) = launchAuthAction {
            if (!sameMerchantSession() || applicationFollowUp != setupNotice) return@launchAuthAction
            rememberApplicationFollowUp(setupNotice.copy(nextStepsOpened = true))
            if (addProduct) openCatalogEntry(CatalogEntryRequest.Add)
            else openSection(VendorSection.Dashboard)
        }
        VendorApprovalNextSteps(
            businessName = approvedShopSetup?.businessName ?: activeShop?.name?.takeIf(String::isNotBlank),
            shopAccess = true,
            busy = authActionInProgress,
            onOpenCatalog = { proceedToShop(addProduct = true) },
            onOpenDashboard = { proceedToShop(addProduct = false) },
            onReconnect = {},
        )
        return
    }

    fun openOrdersInbox(tab: VendorOrdersTab? = null) {
        if (!sameMerchantSession()) return
        closeOrderDetail()
        orderQueueRequested = tab
        openSection(VendorSection.Orders)
    }

    fun openReturnsInbox() {
        if (!sameMerchantSession()) return
        closeOrderDetail()
        orderQueueRequested = null
        openSection(VendorSection.Returns)
    }

    fun refreshDashboardWork() {
        if (!sameMerchantSession() || !workspaceResumed || destinations.last() != VendorSection.Dashboard) return
        activityRefresh++
        returnsRefresh++
        dashboardNegotiationsRefresh++
        scope.launch { refreshMerchantOrders() }
        if (!storePendingRetry && storeFailure?.kind !in setOf(ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired)) {
            refreshStore()
        }
    }

    fun openFinancialRecords() {
        financialRecordsRequested = true
        openSection(VendorSection.Dashboard)
    }

    fun afterDrawerCloses(action: () -> Unit) {
        scope.launch {
            drawerState.close()
            if (sameMerchantSession()) action()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = negotiationActionInProgressId == null,
        drawerContent = {
            VendorDrawer(
                drawerState = drawerState,
                session = activeSession,
                shop = activeShop,
                availability = displayedStore,
                availabilityCurrent = displayedStoreCurrent,
                section = currentSection,
                onOpenSection = { destination ->
                    afterDrawerCloses {
                        when (destination) {
                            VendorSection.Orders -> openOrdersInbox()
                            VendorSection.Returns -> openReturnsInbox()
                            else -> openSection(destination)
                        }
                    }
                },
                onOpenNegotiations = { afterDrawerCloses { openNegotiations() } },
                onOpenPayouts = { afterDrawerCloses(::openFinancialRecords) },
                onClose = { scope.launch { drawerState.close() } },
                onLogout = { afterDrawerCloses(::signOutWithAlertsStopped) },
            )
        },
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                if (dashboardVisible) {
                    DashboardShopHeader(
                        shopName = dashboardShopName,
                        store = displayedStore,
                        statusCurrent = displayedStoreCurrent && !storeBusy,
                        unreadCount = notificationsUnread,
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onNotificationsClick = { openSection(VendorSection.Notifications) },
                        modifier = Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding(),
                    )
                } else if (openOrder != null) {
                    VendorOrderDetailHeader(
                        order = openOrder,
                        unreadCount = notificationsUnread,
                        onBack = ::navigateBack,
                        onNotificationsClick = { openSection(VendorSection.Notifications) },
                        modifier = Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding(),
                    )
                } else if (!catalogUsesOwnHeader) Column {
                    VendorTopAppBar(
                        section = currentSection,
                        modifier = Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding(),
                        onBack = if (showBack) ::navigateBack else null,
                        backEnabled = negotiationActionInProgressId == null,
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onNotificationsClick = { openSection(VendorSection.Notifications) },
                        unreadCount = notificationsUnread,
                        sectionTitle = when {
                            viewingStore -> appText(Res.string.vendor_settings_store_hours)
                            viewingHelp -> appText(Res.string.vendor_settings_help)
                            negotiationsOpen && selectedNegotiationId != null -> appText(Res.string.account_negotiation_thread)
                            else -> null
                        },
                        sectionSubtitle = when {
                            viewingHelp -> appText(Res.string.vendor_seller_help_subtitle)
                            negotiationsOpen && selectedNegotiationId == null -> negotiationInboxSubtitle(negotiations)
                            negotiationsOpen -> negotiationDetail?.let { thread ->
                                val reference = thread.publicReference?.takeIf(String::isNotBlank)?.let {
                                    appText(Res.string.negotiations_header_reference).replace("{reference}", it)
                                }
                                listOfNotNull(thread.displayProductName(), reference).joinToString(" · ")
                            }
                            else -> storeSubtitle
                        },
                        onRefresh = when {
                            viewingStore -> ::refreshStore
                            viewingReturns && !activeSession.localMode -> ({ returnsRefresh += 1 })
                            negotiationsOpen -> ({
                                scope.launch { refreshNegotiations(includeInbox = true) }
                                Unit
                            })
                            else -> null
                        },
                        refreshEnabled = when {
                            viewingReturns -> !returnsLoading
                            negotiationsOpen -> !negotiationsLoading && negotiationActionInProgressId == null
                            else -> !storeBusy
                        },
                        notificationsEnabled = negotiationActionInProgressId == null,
                        subtitleSelectable = negotiationsOpen && selectedNegotiationId != null,
                    )
                    if (viewingStore) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            },
            bottomBar = {
                val selected = destinations.last { it in VendorPrimarySections || it == VendorSection.Returns }
                VendorBottomBar(
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface).navigationBarsPadding(),
                    selectedSection = if (selected.isOrdersWorkspace()) VendorSection.Orders else selected,
                    onSectionSelected = ::openSection,
                )
            },
        ) { paddingValues ->
            VendorAmbientBackground(Modifier.fillMaxSize())
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .consumeWindowInsets(paddingValues)
                    .padding(top = when {
                        dashboardVisible || catalogUsesOwnHeader || openOrder != null -> 0.dp
                        viewingStore -> 12.dp
                        else -> SequoDesign.SectionGap
                    }),
                verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
            ) {
                val showSuspensionBanner = shopSuspended &&
                    (currentSection == VendorSection.Orders || currentSection == VendorSection.Store)
                if ((currentSection == VendorSection.Dashboard || showSuspensionBanner) && openModeration != null) {
                    moderation.snapshot?.let {
                        VendorModerationBanner(it, moderationTimeZone, openModeration)
                    }
                }
                if (showStoreStatus) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter)) {
                        if (storeBusy && storeShowLoading) VendorLoadingIndicator(appText(Res.string.store_sync_loading))
                        storeFailure?.let { failure ->
                            val label = when (failure.statusCode) {
                                409 -> Res.string.store_sync_conflict
                                400, 422 -> Res.string.store_sync_invalid
                                else -> failure.userMessage
                            }
                            VendorInlineError(appText(label))
                            if (store.openStatus != "UNAVAILABLE") Text(appText(Res.string.store_last_confirmed))
                        }
                        if (storePendingRetry) Text(appText(Res.string.store_pending_confirmation))
                        Column(horizontalAlignment = Alignment.Start) {
                            if (storePendingRetry) TextButton(enabled = !storeBusy, onClick = {
                                scope.launch { updateStore { storeRepository.retryPending(activeSession.merchantId) } }
                            }) { Text(appText(Res.string.store_retry_save)) }
                            if (storeMayDiscardPending) TextButton(enabled = !storeBusy, onClick = {
                                scope.launch {
                                    if (!sameMerchantSession() || storeBusy) return@launch
                                    if (storeRepository.discardPendingAfterRead(activeSession.merchantId) && sameMerchantSession()) {
                                        storePendingRetry = false
                                        storeMayDiscardPending = false
                                    }
                                }
                            }) { Text(appText(Res.string.store_discard_pending)) }
                        }
                    }
                }
                sectionDrafts.SaveableStateProvider(Triple(activeSession.merchantId, activeSession.localMode, currentSection)) {
                    when (currentSection) {
                        VendorSection.Dashboard -> DashboardContent(
                            merchantId = activeSession.merchantId,
                            orders = if (activeSession.localMode) dashboardOrders else lastConfirmedDashboardOrders,
                            ordersCheckedAt = ordersCheckedAt,
                            ordersFailure = ordersReadFailure,
                            ordersLoading = ordersLoading,
                            connectionState = dashboardConnectionState,
                            onOpenOrder = { openIncomingOrder(it, keepFocus = true, verifyBeforeActions = true) },
                            onOrdersClick = { openOrdersInbox(VendorOrdersTab.All) },
                            onRefreshWork = ::refreshDashboardWork,
                            returns = merchantReturns,
                            returnsLoading = returnsLoading,
                            returnsFailure = returnsFailure,
                            negotiations = dashboardNegotiations,
                            negotiationsLoading = dashboardNegotiationsLoading,
                            negotiationsFailure = dashboardNegotiationsFailure,
                            store = displayedStore,
                            storeStatusCurrent = displayedStoreCurrent,
                            storeLoading = storeBusy && store.openStatus == "UNAVAILABLE",
                            storeFailure = storeFailure,
                            storePendingRetry = storePendingRetry,
                            timezone = store.editableStoreSettings().timezone,
                            onStoreClick = { openSection(VendorSection.Store) },
                            onNegotiationsClick = { openNegotiations() },
                            orderHistory = dashboardOrderHistory,
                            historyLoading = dashboardHistoryLoading,
                            historyFailure = dashboardHistoryFailure,
                            payouts = activityPayouts,
                            payoutsLoading = activityPayoutsLoading,
                            payoutsFailure = activityPayoutsFailure,
                            onRefreshActivity = { activityRefresh++ },
                            onOpenReturns = ::openReturnsInbox,
                            openFinancialRecords = financialRecordsRequested,
                            onFinancialRecordsOpened = { financialRecordsRequested = false },
                            modifier = Modifier.fillMaxSize(),
                            firstShop = if (showDashboardSetup) {
                                {
                                    FirstShopChecklist(
                                        step = firstShopStep,
                                        loading = firstShopLoading,
                                        failure = firstShopFailure,
                                        onRefresh = { firstShopRefresh++ },
                                        onProfile = {
                                            if (sameMerchantSession()) {
                                                openSection(VendorSection.Store)
                                                storefrontOpen = true
                                            }
                                        },
                                        onStore = { openSection(VendorSection.Store) },
                                        onAddProduct = { openCatalogEntry(CatalogEntryRequest.Add) },
                                        onEditProduct = { id -> openCatalogEntry(CatalogEntryRequest.Edit(id)) },
                                    )
                                }
                            } else null,
                        )
                        VendorSection.Orders, VendorSection.Returns -> OrdersContent(
                            merchantId = activeSession.merchantId,
                            returnsCount = merchantReturns?.size?.takeIf { returnsFailure == null && !returnsLoading },
                            onOpenWorkspaceTab = { tab ->
                                if (tab == VendorOrdersTab.Returns && !viewingReturns) openReturnsInbox()
                                else if (tab != VendorOrdersTab.Returns && viewingReturns) openOrdersInbox(tab)
                            },
                            returnsContent = if (viewingReturns) {
                                { modifier ->
                                    ReturnsInboxContent(
                                        returns = merchantReturns,
                                        checkedAt = returnsCheckedAt,
                                        loading = returnsLoading,
                                        failure = returnsFailure,
                                        localMode = activeSession.localMode,
                                        timezone = store.editableStoreSettings().timezone,
                                        modifier = modifier,
                                    )
                                }
                            } else null,
                            requestedTab = orderQueueRequested,
                            onRequestedTabConsumed = { orderQueueRequested = null },
                            orders = if (orderQueueOffline) cachedActiveOrders?.orders ?: lastConfirmedDashboardOrders.orEmpty()
                                else dashboardOrders,
                            isLoading = ordersLoading,
                            isOffline = orderQueueOffline,
                            readFailure = ordersReadFailure,
                            lastSyncedAt = cachedActiveOrders?.syncedAt ?: ordersCheckedAt
                                ?: cachedOrderHistory?.syncedAt ?: historyCheckedAt,
                            historySyncedAt = cachedOrderHistory?.syncedAt ?: historyCheckedAt,
                            actionInProgressOrderId = orderActionInProgressId,
                            actionFailed = orderActionFailed,
                            orderRecoveryReady = orderRecoveryReady,
                            orderRecoveryUnavailable = orderRecoveryUnavailable,
                            onRetryOrderRecovery = { orderRecoveryRefresh++ },
                            waitingOrderCount = waitingOrderCount,
                            detailOrder = detailOrder,
                            detailSla = detailSla,
                            detailLoading = detailLoading,
                            detailOffline = detailOffline,
                            onOpenDetail = { order ->
                                if (orderQueueOffline) {
                                    closeOrderDetail()
                                    detailOrder = order
                                    detailOffline = true
                                } else {
                                    scope.launch { loadOrderDetail(order.id, fallback = order) }
                                }
                            },
                            onRefresh = {
                                orderHistoryRefresh++
                                scope.launch { refreshMerchantOrders() }
                            },
                            onRetryDetailConnection = {
                                orderHistoryRefresh++
                                scope.launch { refreshMerchantOrders() }
                            },
                            onOrderAction = ::handleOrderAction,
                            orderSupportReference = detailOrder?.takeIf {
                                !activeSession.localMode && it.merchantId == activeSession.merchantId
                            }?.displayReference,
                            modifier = Modifier.fillMaxSize(),
                            historyOrders = if (orderQueueOffline || orderHistoryFailure?.isTemporaryOrderFailure() == true)
                                cachedOrderHistory?.orders ?: merchantOrderHistory else merchantOrderHistory,
                            historyLoading = orderHistoryLoading,
                            historyFailure = orderHistoryFailure,
                            onRefreshHistory = { orderHistoryRefresh++ },
                            timezone = store.editableStoreSettings().timezone,
                            responseDrafts = orderResponseDrafts,
                            responseNotices = orderResponseNotices,
                            latestResponseOrderId = latestOrderResponseId,
                            onCheckResponse = ::checkOrderResponse,
                            onRetryResponse = ::retryOrderResponse,
                            cancellationPanels = orderCancellations,
                            onSubmitCancellation = ::submitOrderCancellation,
                            onCheckCancellation = ::checkOrderCancellation,
                            onRetryCancellation = ::retryOrderCancellation,
                            packingStates = orderPacking,
                            onPackingCountChange = { order, text ->
                                val state = orderPacking[order.id] ?: OrderPackingState()
                                if (sameMerchantSession() && !state.holdsFulfillment) {
                                    orderPacking[order.id] = state.copy(countText = text.take(32))
                                }
                            },
                            onCheckPacking = ::checkPackingAction,
                            onRetryPacking = ::retryPackingAction,
                            detailHandoff = detailHandoff,
                        )
                        VendorSection.Catalog -> CatalogContent(
                            catalogProducts = catalogSnapshot.products,
                            isLoading = catalogLoading,
                            readFailure = catalogSnapshot.readFailure,
                            draftReadFailure = catalogDraftReadFailure,
                            lastLoadedAt = catalogSnapshot.lastLoadedAt,
                            onRefresh = { if (!catalogLoading) scope.launch { refreshCatalog() } },
                            onSaveProduct = ::saveProduct,
                            onSaveDraft = ::saveProductDraft,
                            onDiscardDraft = ::discardProductDraft,
                            onArchiveProduct = ::archiveCatalogProduct,
                            onRetryCreate = ::retryProductCreate,
                            loadCategories = { catalogRepository.categories() },
                            loadProductSuggestions = { query -> catalogRepository.productSuggestions(query) },
                            loadEssentialProducts = { catalogRepository.essentialProducts() },
                            libraryActions = (catalogRepository as? NetworkVendorCatalogRepository)?.let { repository ->
                                ProductLibraryActions(
                                    find = repository::packagedItems,
                                    lookupBarcode = repository::lookupPackagedItemBarcode,
                                    requests = { repository.packagedItemRequests(activeSession.merchantId) },
                                    submit = { repository.requestPackagedItem(activeSession.merchantId, it) },
                                    loadImage = { source ->
                                        if (sameMerchantSession()) galleryPreviewClient?.load(source) else null
                                    },
                                )
                            },
                            onSaveOptions = if (activeSession.localMode) null else ::saveProductOptions,
                            optionsWriteResult = optionsWriteResult,
                            onSetProductActive = ::setProductActive,
                            onSetProductAvailability = ::setProductAvailability,
                            availabilityWriteResult = availabilityWriteResult,
                            onUpdateCatalogAvailability = ::updateCatalogAvailability,
                            entryRequest = catalogEntryRequest,
                            onEntryRequestConsumed = { request ->
                                if (catalogEntryRequest == request) catalogEntryRequest = null
                            },
                            publicPreviewProductIds = publicPreviewIds,
                            publicationReadiness = displayedReadiness.takeIf { shopSuspended || firstShopFailure == null },
                            onPreviewProduct = ::openPublicPreview,
                            onAttachPhoto = if (activeSession.localMode) null else ::attachProductPhoto,
                            photoUpload = photoUpload,
                            loadConfirmedPhoto = if (activeSession.localMode) null else ::loadConfirmedProductPhoto,
                            galleryActions = if (activeSession.localMode) null else CatalogGalleryActions(
                                load = ::loadProductGallery,
                                save = { product, revision, imageIds, coverId ->
                                    writeProductGallery(product) { repository, merchantId ->
                                        repository.updateGallery(merchantId, product, revision, imageIds, coverId)
                                    }
                                },
                                selectReference = { product, revision, imageId ->
                                    writeProductGallery(product) { repository, merchantId ->
                                        repository.selectGalleryReference(merchantId, product, revision, imageId)
                                    }
                                },
                                loadImage = { product, _, source -> loadGalleryImage(product, source) },
                            ),
                            saveInProgress = catalogSaveInProgress,
                            lastSaveState = lastCatalogSaveState,
                            lastSavedProductId = lastSavedCatalogProductId,
                            saveError = catalogSaveError,
                            onClearSaveResult = {
                                catalogSaveError = null
                                lastCatalogSaveState = null
                                lastSavedCatalogProductId = null
                                availabilityWriteResult = null
                            },
                            modifier = Modifier.fillMaxSize(),
                            header = { title, subtitle, closeEditor, backEnabled ->
                                VendorTopAppBar(
                                    section = VendorSection.Catalog,
                                    sectionTitle = title,
                                    sectionSubtitle = subtitle,
                                    onBack = closeEditor,
                                    backEnabled = backEnabled,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onNotificationsClick = { openSection(VendorSection.Notifications) },
                                    unreadCount = notificationsUnread,
                                )
                            },
                        )
                        VendorSection.Store -> StoreContent(
                            status = store,
                            onSave = saveStoreSettings,
                            changesEnabled = storeChangesEnabled && !shopSuspended,
                            isModerationSuspended = shopSuspended,
                            isStatusCurrent = storeFailure == null && !storePendingRetry,
                            modifier = Modifier.fillMaxSize(),
                            setupShopName = approvedShopSetup?.businessName?.takeUnless { store.configured },
                            setupShopArea = approvedShopSetup?.area,
                            onPublicProfile = storefrontClient?.let { { storefrontOpen = true } },
                            onPublicPreview = if (displayedReadiness?.storefrontVisible == true) {
                                { openPublicPreview() }
                            } else null,
                        )
                        VendorSection.Notifications -> NotificationsContent(
                            workspace = workspaceKey,
                            notifications = notifications,
                            preference = notificationPreference,
                            isLoading = notificationsLoading,
                            isOffline = notificationsOffline,
                            actionFailed = notificationActionFailed,
                            preferenceSaved = notificationPreferenceSaved,
                            preferenceLoading = notificationPreferenceLoading,
                            preferenceSaving = notificationPreferenceSaving,
                            preferenceFailure = notificationPreferenceFailure,
                            timezone = store.editableStoreSettings().timezone,
                            includeArchived = includeArchivedNotifications,
                            onIncludeArchivedChange = { includeArchivedNotifications = it },
                            onRefresh = ::retryNotifications,
                            onMarkRead = { notification -> handleNotificationAction(notification, notificationsRepository::markRead) },
                            onArchive = { notification -> handleNotificationAction(notification, notificationsRepository::archive) },
                            onOpenOrder = ::openNotificationOrder,
                            onOpenNegotiation = ::openNotificationNegotiation,
                            onUnarchive = { notification -> handleNotificationAction(notification, notificationsRepository::unarchive) },
                            onPreferenceChange = ::saveNotificationPreference,
                            pushPermission = pushPermission.takeUnless { activeSession.localMode },
                            pushConnected = confirmedPushState == requestedPushState && pushPermission == VendorPushPermission.GRANTED,
                            pushSyncFailed = pushSyncFailed,
                            pushTapOffline = notificationTapOffline,
                            pushTapUnavailable = notificationTapUnavailable,
                            onRequestPushPermission = onRequestPushPermission,
                            modifier = Modifier.fillMaxSize(),
                        )
                        VendorSection.Negotiations -> {
                            val threadId = selectedNegotiationId
                            val canRespond = workspaceResumed && negotiationDetailCurrent && !negotiationsLoading
                            NegotiationsContent(
                                threads = negotiations,
                                selectedId = threadId,
                                detail = negotiationDetail,
                                detailProduct = negotiationDetail?.let { thread ->
                                    catalogSnapshot.products.firstOrNull {
                                        it.id == thread.productId && it.merchantId == thread.merchantId &&
                                            it.syncState == CatalogProductSyncState.SERVER_SYNCED
                                    }
                                },
                                loadProductPhoto = { product ->
                                    product.imageUrl?.takeIf(String::isNotBlank)?.let { loadGalleryImage(product, it) }
                                },
                                loading = negotiationsLoading,
                                failure = if (threadId == null) negotiationListFailure else negotiationDetailFailure,
                                actionFailure = threadId?.let(negotiationActionFailures::get),
                                submitting = negotiationActionInProgressId != null,
                                actionsCurrent = canRespond,
                                pendingReply = negotiationReplyPending,
                                localMode = activeSession.localMode,
                                timezone = store.editableStoreSettings().timezone,
                                drafts = negotiationDrafts,
                                selectedAction = selectedNegotiationAction,
                                onOpenThread = ::selectNegotiation,
                                onSubmit = { submitNegotiationReply(it) },
                                onRetry = { submitNegotiationReply(null) },
                                onReviewCurrent = { scope.launch { refreshNegotiations(includeInbox = true) } },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        VendorSection.Account -> AccountContent(
                            session = activeSession,
                            availability = displayedStore,
                            isStoreStatusCurrent = displayedStoreCurrent,
                            language = language,
                            onLanguageChange = onLanguageChange,
                            themePreference = themePreference,
                            onThemePreferenceChange = onThemePreferenceChange,
                            onProfileClick = { openSection(VendorSection.AccountProfile) },
                            onStoreClick = { openSection(VendorSection.Store) },
                            onPublicProfileClick = storefrontClient?.let { { storefrontOpen = true } },
                            onStaffClick = if (activeShop?.isOwner == true) ({ openSection(VendorSection.StaffAccess) }) else null,
                            onNotificationsClick = { openSection(VendorSection.NotificationSettings) },
                            onHelpClick = { openSection(VendorSection.SellerHelp) },
                            onModerationClick = openModeration,
                            onOpenNegotiations = { openNegotiations() },
                            onFinancialRecordsClick = ::openFinancialRecords,
                            shop = activeShop,
                            approvedShop = activeShop != null && !activeSession.localMode && !firstShopLoading &&
                                firstShopFailure == null && firstShopReadiness?.approvalStatus == "APPROVED" &&
                                (shopSuspended || store.openStatus != "MERCHANT_INACTIVE"),
                            pushPermission = pushPermission.takeUnless { activeSession.localMode },
                            onLogout = ::signOutWithAlertsStopped,
                            onRequestAccountDeletion = if (activeSession.localMode) null else ({
                                showAccountDeletion(activeSession.userId)
                            }),
                            modifier = Modifier.fillMaxSize(),
                        )
                        VendorSection.AccountProfile -> SettingsProfileDetails(
                            session = activeSession,
                            shop = activeShop,
                            hasOtherShops = shops.size > 1,
                            onSwitchShop = if (activeSession.localMode) null else ({
                                if (sameMerchantSession() && canSwitchShop() && !authActionInProgress) {
                                    pauseIncomingPresentation()
                                    shopPickerOpen = true
                                    launchAuthAction { refreshShopPicker() }
                                }
                            }),
                            switchEnabled = canSwitchShop(),
                            modifier = Modifier.fillMaxSize(),
                        )
                        VendorSection.StaffAccess -> {
                            if (activeShop?.isOwner == true) SettingsStaffDetails(activeShop, Modifier.fillMaxSize())
                        }
                        VendorSection.NotificationSettings -> NotificationSettingsContent(
                            preference = notificationPreference,
                            preferenceSaved = notificationPreferenceSaved,
                            preferenceLoading = notificationPreferenceLoading,
                            preferenceSaving = notificationPreferenceSaving,
                            preferenceFailure = notificationPreferenceFailure,
                            onPreferenceChange = ::saveNotificationPreference,
                            pushPermission = pushPermission.takeUnless { activeSession.localMode },
                            pushConnected = confirmedPushState == requestedPushState && pushPermission == VendorPushPermission.GRANTED,
                            pushSyncFailed = pushSyncFailed,
                            onRequestPushPermission = onRequestPushPermission,
                            onRefresh = ::retryNotifications,
                            modifier = Modifier.fillMaxSize(),
                        )
                        VendorSection.SellerHelp -> SettingsHelpDetails(
                            shopReference = activeShop?.supportReference?.takeUnless { activeSession.localMode },
                            modifier = Modifier.fillMaxSize(),
                            onOpenModeration = openModeration,
                            onRequestAccountDeletion = if (activeSession.localMode) null else ({
                                showAccountDeletion(activeSession.userId)
                            }),
                        )
                        VendorSection.Moderation -> moderation?.let { state ->
                            VendorModerationContent(
                                state = state,
                                timeZone = moderationTimeZone,
                                isOwner = activeShop?.isOwner == true,
                                onRefresh = { scope.launch { state.refresh() } },
                                onReply = { case -> scope.launch { state.reply(case) } },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
    if (incomingReceiptIssue) {
        Box(Modifier.fillMaxSize().safeContentPadding(), contentAlignment = Alignment.TopCenter) {
            Surface(color = MaterialTheme.colorScheme.errorContainer) {
                Text(appText(Res.string.incoming_order_storage_unavailable), Modifier.padding(12.dp))
            }
        }
    }
    if (publicPreviewOpen && firstShopClient != null) {
        PublicStorefrontPreview(
            readiness = displayedReadiness,
            initialProductId = publicPreviewProductId,
            loading = firstShopLoading,
            failure = firstShopFailure,
            loadImage = { source -> galleryPreviewClient?.load(source)?.takeIf { sameMerchantSession() } },
            onRefresh = { firstShopRefresh++ },
            onClose = { publicPreviewOpen = false },
        )
    }
    incomingPresentation?.takeIf { incomingVisualEnabled }?.let { incoming ->
        key(incoming.order.id) {
            IncomingOrderDialog(incoming,
                onOpenOrder = { openIncomingOrder(incoming.order, keepFocus = true) },
                onSilence = { silenceIncoming(incoming.order.id) },
                soundEnabled = incomingSoundEnabled,
                onAccept = {
                    if (openIncomingOrder(incoming.order)) handleOrderAction(incoming.order, VendorOrderAction.Accept, null)
                },
                onRefuse = { reason ->
                    if (openIncomingOrder(incoming.order)) handleOrderAction(incoming.order, VendorOrderAction.Reject, reason)
                },
                responseDrafts = orderResponseDrafts,
                responseNotice = orderResponseNotices[incoming.order.id],
                responseActionInProgress = orderActionInProgressId != null || ordersLoading || !orderRecoveryReady,
                onCheckResponse = ::checkOrderResponse,
                onRetryResponse = ::retryOrderResponse,
            )
        }
    }
    if (storefrontOpen && storefrontClient != null) {
        StorefrontProfileDialog(
            client = storefrontClient,
            state = storefrontEditor,
            ownerAccess = activeShop?.isOwner == true || (activeShop != null && rememberedUser?.merchantMemberships == null),
            pickPhoto = onStorefrontPhotoPick,
            onConfirmed = { profile ->
                if (sameMerchantSession()) {
                    rememberedUser = rememberedUser?.let { user ->
                        user.copy(merchantMemberships = user.merchantMemberships?.map { shop ->
                            if (shop.merchantId == profile.merchantId) shop.copy(name = profile.name) else shop
                        })
                    }
                    if (readinessProfileRevision != profile.revision) {
                        readinessProfileRevision = profile.revision
                        firstShopRefresh++
                    }
                }
            },
            onClose = { storefrontOpen = false },
        )
    }
    if (shopPickerOpen) {
        Dialog(
            onDismissRequest = { if (!checkingAccess) shopPickerOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                VendorAccessContent(
                    user = rememberedUser,
                    shops = shops,
                    currentShopId = activeSession.merchantId,
                    isChecking = checkingAccess,
                    failure = shopPickerFailure,
                    onRefresh = { launchAuthAction { refreshShopPicker() } },
                    onShopSelected = { merchantId -> launchAuthAction { refreshShopPicker(merchantId) } },
                    onAccountChange = ::signOutCurrentWorkspace,
                    onDismiss = { shopPickerOpen = false },
                )
            }
        }
    }
}

private fun VendorSection.isOrdersWorkspace(): Boolean =
    this == VendorSection.Orders || this == VendorSection.Returns

@Composable
private fun rememberVendorSectionDrafts(draftGeneration: Long): SaveableStateHolder {
    lateinit var holder: SaveableStateHolder
    // Keep each account's shop drafts in memory instead of the OS saved-state bundle.
    CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
        holder = key(draftGeneration) { rememberSaveableStateHolder() }
    }
    return holder
}

private fun userFacingAuthError(error: Throwable, fallback: String, language: AppLanguage): String =
    when (error) {
        is AuthApiException -> appText(error.userMessage.stringResource(), language)
        else -> fallback
    }

private enum class ApplicantReconnect { Application, ApprovedShop }

private data class UnconfirmedMerchantResponse(val attempt: VendorOrderResponseAttempt, val failure: ApiFailure)

private fun GoogleSignInFailureReason.stringResource(): org.jetbrains.compose.resources.StringResource =
    when (this) {
        GoogleSignInFailureReason.Failed -> Res.string.auth_error_google_failed
        GoogleSignInFailureReason.Interrupted -> Res.string.auth_error_google_interrupted
        GoogleSignInFailureReason.InProgress -> Res.string.auth_error_google_in_progress
        GoogleSignInFailureReason.NotConfigured -> Res.string.auth_error_google_not_configured
        GoogleSignInFailureReason.Unavailable -> Res.string.auth_error_google_unavailable
    }

private fun vendorApplicationFailure(failure: Exception): StringResource {
    val api = failure.toApiFailure()
    if (api.statusCode == 400) return Res.string.onboarding_invalid_application
    if (api.statusCode == 409 && failure is SequoVendorApiException) {
        val code = runCatching {
            defaultNetworkJson.parseToJsonElement(failure.responseBody.orEmpty()).jsonObject["code"]?.jsonPrimitive?.content
        }.getOrNull()
        when (code) {
            "partner_applicant_contact_required" -> return Res.string.onboarding_contact_required
            "partner_application_changed", "partner_retry_conflict", "partner_applicant_already_provisioned" ->
                return Res.string.vendor_application_changed
        }
    }
    if (api.statusCode == 401) return Res.string.onboarding_session_changed
    return if (api.statusCode == null || api.statusCode == 429 || api.statusCode in 500..599) {
        api.userMessage
    } else Res.string.onboarding_request_failed
}

private fun AuthUserMessage.stringResource(): StringResource =
    when (this) {
        AuthUserMessage.EmailFormatInvalid -> Res.string.auth_error_email_format
        AuthUserMessage.EmailPasswordIncorrect -> Res.string.auth_error_email_password
        AuthUserMessage.AccountUsesAnotherMethod -> Res.string.auth_error_account_other_method
        AuthUserMessage.TooManyAttempts -> Res.string.auth_error_too_many_attempts
        AuthUserMessage.AuthenticationUnavailable -> Res.string.auth_error_unavailable
        AuthUserMessage.SocialSignInFailed -> Res.string.auth_error_social_failed
        AuthUserMessage.SocialSignInUnavailable -> Res.string.auth_error_social_unavailable
        AuthUserMessage.GoogleSignInUnavailable -> Res.string.auth_error_google_unavailable
        AuthUserMessage.GoogleSignInTemporarilyUnavailable -> Res.string.auth_error_google_not_configured
        AuthUserMessage.GoogleSignInExpired -> Res.string.auth_error_google_expired
        AuthUserMessage.GoogleMissingEmail -> Res.string.auth_error_google_missing_email
        AuthUserMessage.GoogleEmailUnverified -> Res.string.auth_error_google_unverified_email
        AuthUserMessage.GoogleSignInCouldNotVerify -> Res.string.auth_error_google_could_not_verify
        AuthUserMessage.ProfileLoadFailed -> Res.string.auth_error_profile_load_failed
        AuthUserMessage.SessionRestoreFailed -> Res.string.auth_error_session_restore_failed
        AuthUserMessage.MerchantRoleRequired -> Res.string.auth_merchant_required
        AuthUserMessage.AccountSuspended -> Res.string.vendor_moderation_global_title
    }
