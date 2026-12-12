import FirebaseCore
import FirebaseMessaging
import Shared
import UIKit
import UserNotifications

@MainActor
final class VendorPushAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate, MessagingDelegate {
    private let notifications = UNUserNotificationCenter.current()
    private var configured = false
    private var permissionGranted = false
    private var permissionRead = 0
    private var apnsRegistrationPending = false
    private var apnsRegistered = false
    private var sessionObservation: VendorIosPushSessionObservation?
    private var sessionEligible: Bool?
    private var fcmTokenRequested = false
    private var fcmTokenReady = false
    private var fcmTokenReadPending = false
    private var fcmTokenDeleting = false
    private var fcmTokenRevision = 0

    deinit {
        sessionObservation?.cancel()
    }

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        // Set the delegate at launch so a tap can reach the shared bridge before the workspace restores.
        notifications.delegate = self
        configured = configureTransport()
        if configured {
            Messaging.messaging().isAutoInitEnabled = false
            Messaging.messaging().delegate = self
        }
        sessionObservation = VendorIosPushKt.observeVendorIosPushSession { [weak self] state in
            Task { @MainActor in self?.updateSessionEligibility(state == "eligible") }
        }
        refreshPermission()
        return true
    }

    func requestPermission() {
        guard configured && sessionEligible == true else { return }
        notifications.getNotificationSettings { [weak self] settings in
            let status = settings.authorizationStatus
            Task { @MainActor in
                guard let self, self.sessionEligible == true else { return }
                switch status {
                case .notDetermined:
                    _ = try? await self.notifications.requestAuthorization(options: [.alert, .sound, .badge])
                    self.refreshPermission()
                case .denied:
                    if let url = URL(string: UIApplication.openSettingsURLString) {
                        _ = await UIApplication.shared.open(url)
                    }
                default:
                    self.refreshPermission()
                }
            }
        }
    }

    func refreshPermission() {
        guard configured else {
            VendorIosPushKt.updateVendorIosPushPermission(status: "unconfigured")
            return
        }
        permissionRead &+= 1
        let revision = permissionRead
        notifications.getNotificationSettings { [weak self] settings in
            let status = settings.authorizationStatus
            Task { @MainActor in
                guard let self, self.permissionRead == revision else { return }
                self.applyPermission(status)
            }
        }
    }

    private func configureTransport() -> Bool {
        guard Bundle.main.object(forInfoDictionaryKey: "SequoVendorPushEnabled") as? String == "YES",
              let configuration = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist"),
              let options = FirebaseOptions(contentsOfFile: configuration),
              let bundleID = Bundle.main.bundleIdentifier,
              options.bundleID == bundleID,
              options.projectID?.isEmpty == false else { return false }
        if let app = FirebaseApp.app() {
            return app.options.googleAppID == options.googleAppID
        }
        FirebaseApp.configure(options: options)
        return true
    }

    private func applyPermission(_ status: UNAuthorizationStatus) {
        switch status {
        case .authorized, .provisional, .ephemeral:
            permissionGranted = true
            VendorIosPushKt.updateVendorIosPushPermission(status: "granted")
            guard sessionEligible == true && !fcmTokenDeleting else { return }
            if apnsRegistered {
                refreshFcmToken()
            } else if !apnsRegistrationPending {
                apnsRegistrationPending = true
                UIApplication.shared.registerForRemoteNotifications()
            }
        case .notDetermined:
            permissionGranted = false
            VendorIosPushKt.updateVendorIosPushPermission(status: "notDetermined")
        case .denied:
            permissionGranted = false
            VendorIosPushKt.updateVendorIosPushPermission(status: "denied")
        @unknown default:
            permissionGranted = false
            VendorIosPushKt.updateVendorIosPushPermission(status: "unconfigured")
        }
    }

    private func updateSessionEligibility(_ eligible: Bool) {
        guard sessionEligible != eligible else { return }
        let wasEligible = sessionEligible == true
        sessionEligible = eligible
        fcmTokenRevision &+= 1
        fcmTokenReadPending = false
        fcmTokenReady = false
        if eligible {
            refreshPermission()
            return
        }
        VendorIosPushKt.updateVendorIosPushToken(token: nil)
        notifications.removeAllDeliveredNotifications()
        guard wasEligible && configured && fcmTokenRequested && !fcmTokenDeleting else { return }
        fcmTokenRequested = false
        fcmTokenDeleting = true
        Messaging.messaging().deleteToken { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                self.fcmTokenDeleting = false
                if self.sessionEligible == true { self.refreshPermission() }
            }
        }
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        guard configured else { return }
        apnsRegistrationPending = false
        apnsRegistered = !deviceToken.isEmpty
        guard apnsRegistered else { return }
        // APNs is only the Apple transport. The server registers the Firebase token.
        Messaging.messaging().apnsToken = deviceToken
        if permissionGranted { refreshFcmToken() }
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        apnsRegistrationPending = false
        apnsRegistered = false
        VendorIosPushKt.updateVendorIosPushToken(token: nil)
    }

    private func refreshFcmToken() {
        guard canReadFcmToken && !fcmTokenReadPending else { return }
        fcmTokenRequested = true
        fcmTokenReadPending = true
        let revision = fcmTokenRevision
        // The merchant device API and FCM HTTP v1 use registration tokens.
        Messaging.messaging().token { [weak self] token, _ in
            Task { @MainActor in
                guard let self, self.fcmTokenRevision == revision else { return }
                self.fcmTokenReadPending = false
                guard let token, self.canReadFcmToken else { return }
                self.fcmTokenReady = true
                VendorIosPushKt.updateVendorIosPushToken(token: token)
            }
        }
    }

    nonisolated func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        Task { @MainActor [weak self] in
            guard let self, self.canReadFcmToken && self.fcmTokenReady else { return }
            VendorIosPushKt.updateVendorIosPushToken(token: fcmToken)
        }
    }

    private var canReadFcmToken: Bool {
        configured && permissionGranted && apnsRegistered && sessionEligible == true && !fcmTokenDeleting
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        forward(notification.request.content.userInfo, tapped: false)
        // The shared incoming-order and inbox paths present authenticated foreground state.
        completionHandler([])
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        if response.actionIdentifier == UNNotificationDefaultActionIdentifier {
            forward(response.notification.request.content.userInfo, tapped: true)
        }
        completionHandler()
    }

    private nonisolated func forward(_ data: [AnyHashable: Any], tapped: Bool) {
        let family = data["appFamily"] as? String
        let id = data["notificationId"] as? String
        Task { @MainActor in
            VendorIosPushKt.receiveVendorIosPush(appFamily: family, notificationId: id, tapped: tapped)
        }
    }
}
