import UIKit
import SwiftUI
import Shared
import GoogleSignIn
import AuthenticationServices
import ImageIO
import PhotosUI
import UniformTypeIdentifiers

private let googleIosClientId = "92804430098-i4cgn00aec11rsfqgds56scv257s5gkt.apps.googleusercontent.com"

struct ComposeView: UIViewControllerRepresentable {
    @Binding var appearance: ColorScheme?
    let onRequestPushPermission: () -> Void

    func makeUIViewController(context: Self.Context) -> UIViewController {
        MainViewControllerKt.MainViewController(
            onGoogleSignIn: { complete in
                GoogleSignInPresenter.signIn { result in
                    _ = complete(result)
                }
            },
            onAppleSignIn: { nonce, complete in
                AppleSignInPresenter.signIn(nonce: nonce) { result in
                    _ = complete(result)
                }
            },
            onGoogleSignOut: {
                GoogleSignInPresenter.signOut()
            },
            onThemePreferenceChanged: { preference in
                switch preference {
                case .light: appearance = .light
                case .dark: appearance = .dark
                default: appearance = nil
                }
            },
            onStorefrontPhotoPick: { complete in
                StorefrontPhotoPresenter.pick { data, error in
                    _ = complete(data, error)
                }
            },
            onRequestPushPermission: onRequestPushPermission
        )
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

@MainActor
private final class StorefrontPhotoPresenter: NSObject, PHPickerViewControllerDelegate {
    private static var pending: StorefrontPhotoPresenter?
    private let completion: (Data?, NSError?) -> Void

    private init(completion: @escaping (Data?, NSError?) -> Void) {
        self.completion = completion
    }

    static func pick(completion: @escaping (Data?, NSError?) -> Void) {
        let window = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
            .filter { $0.activationState == .foregroundActive }
            .flatMap { $0.windows }.first { $0.isKeyWindow }
        guard pending == nil, var presenter = window?.rootViewController else {
            completion(nil, photoError)
            return
        }
        while let next = presenter.presentedViewController { presenter = next }
        var configuration = PHPickerConfiguration()
        configuration.filter = .images
        configuration.selectionLimit = 1
        let delegate = StorefrontPhotoPresenter(completion: completion)
        let picker = PHPickerViewController(configuration: configuration)
        pending = delegate
        picker.delegate = delegate
        presenter.present(picker, animated: true)
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let provider = results.first?.itemProvider else {
            finish(nil, error: nil)
            return
        }
        provider.loadFileRepresentation(forTypeIdentifier: UTType.image.identifier) { url, _ in
            let jpeg = url.flatMap(Self.normalizedJPEG)
            Task { @MainActor in
                self.finish(jpeg, error: jpeg == nil ? Self.photoError : nil)
            }
        }
    }

    private func finish(_ jpeg: Data?, error: NSError?) {
        Self.pending = nil
        completion(jpeg, error)
    }

    private nonisolated static func normalizedJPEG(url: URL) -> Data? {
        let options = [kCGImageSourceShouldCache: false] as CFDictionary
        guard let bytes = try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize,
              bytes > 0, bytes <= 64 * 1024 * 1024,
              let source = CGImageSourceCreateWithURL(url as CFURL, options),
              let dimensions = CGImageSourceCopyPropertiesAtIndex(source, 0, options) as? [CFString: Any],
              let width = dimensions[kCGImagePropertyPixelWidth] as? Int,
              let height = dimensions[kCGImagePropertyPixelHeight] as? Int,
              (1...12_000).contains(width), (1...12_000).contains(height), width * height <= 64_000_000,
              let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: 2048,
              ] as CFDictionary) else { return nil }
        return VendorPhotoCompressionIosKt.compressVendorPhotoImage(image: UIImage(cgImage: thumbnail))
    }

    private static let photoError = NSError(domain: "SequoVendor.StorefrontPhoto", code: 1)
}

@MainActor
private final class AppleSignInPresenter: NSObject, ASAuthorizationControllerDelegate, ASAuthorizationControllerPresentationContextProviding {
    private static var pending: AppleSignInPresenter?
    private let anchor: UIWindow
    private let expectedState = UUID().uuidString
    private var completion: ((any AppleSignInResult) -> Void)?
    private var controller: ASAuthorizationController?

    private init(anchor: UIWindow, complete: @escaping (any AppleSignInResult) -> Void) {
        self.anchor = anchor
        completion = complete
        super.init()
    }

    static func signIn(nonce: String, complete: @escaping (any AppleSignInResult) -> Void) {
        guard pending == nil, !nonce.isEmpty,
              let window = UIApplication.shared.connectedScenes
                .compactMap({ $0 as? UIWindowScene })
                .filter({ $0.activationState == .foregroundActive })
                .flatMap({ $0.windows }).first(where: { $0.isKeyWindow }) else {
            complete(AppleSignInResultUnavailable.shared)
            return
        }
        let presenter = AppleSignInPresenter(anchor: window, complete: complete)
        pending = presenter
        presenter.performRequest(nonce: nonce)
    }

    private func performRequest(nonce: String) {
        let request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = [.email]
        request.nonce = nonce
        request.state = expectedState
        let controller = ASAuthorizationController(authorizationRequests: [request])
        controller.delegate = self
        controller.presentationContextProvider = self
        self.controller = controller
        controller.performRequests()
    }

    func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        anchor
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithAuthorization authorization: ASAuthorization) {
        guard let credential = authorization.credential as? ASAuthorizationAppleIDCredential,
              credential.state == expectedState,
              let data = credential.identityToken,
              let token = String(data: data, encoding: .utf8), !token.isEmpty else {
            finish(AppleSignInResultFailed.shared)
            return
        }
        let authorizationCode = credential.authorizationCode
            .flatMap { String(data: $0, encoding: .utf8) }
            .flatMap { $0.isEmpty ? nil : $0 }
        finish(AppleSignInResultSuccess(idToken: token, authorizationCode: authorizationCode))
    }

    func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        let cancelled = (error as? ASAuthorizationError)?.code == .canceled
        finish(cancelled ? AppleSignInResultCancelled.shared : AppleSignInResultFailed.shared)
    }

    private func finish(_ result: any AppleSignInResult) {
        guard let callback = completion else { return }
        completion = nil
        controller = nil
        Self.pending = nil
        callback(result)
    }
}

private enum GoogleSignInPresenter {
    static func signOut() {
        GIDSignIn.sharedInstance.signOut()
    }

    static func signIn(complete: @escaping (any GoogleSignInResult) -> Void) {
        guard let presenter = topViewController() else {
            complete(GoogleSignInResultFailure(reason: GoogleSignInFailureReason.unavailable))
            return
        }

        GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: googleIosClientId)
        GIDSignIn.sharedInstance.signIn(withPresenting: presenter) { result, error in
            if let error = error as NSError? {
                if error.domain == kGIDSignInErrorDomain && error.code == GIDSignInError.canceled.rawValue {
                    complete(GoogleSignInResultCancelled.shared)
                } else {
                    complete(GoogleSignInResultFailure(reason: GoogleSignInFailureReason.failed))
                }
                return
            }

            guard let user = result?.user, let idToken = user.idToken?.tokenString, !idToken.isEmpty else {
                complete(GoogleSignInResultFailure(reason: GoogleSignInFailureReason.unavailable))
                return
            }

            complete(
                GoogleSignInResultSuccess(
                    idToken: idToken,
                    displayName: user.profile?.name,
                    email: user.profile?.email,
                    profilePictureUri: user.profile?.imageURL(withDimension: 160)?.absoluteString
                )
            )
        }
    }

    private static func topViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let root = scenes
            .flatMap { $0.windows }
            .first { $0.isKeyWindow }?
            .rootViewController
        return topViewController(from: root)
    }

    private static func topViewController(from root: UIViewController?) -> UIViewController? {
        if let navigation = root as? UINavigationController {
            return topViewController(from: navigation.visibleViewController)
        }
        if let tab = root as? UITabBarController {
            return topViewController(from: tab.selectedViewController)
        }
        if let presented = root?.presentedViewController {
            return topViewController(from: presented)
        }
        return root
    }
}

struct ContentView: View {
    @State private var appearance: ColorScheme? = nil
    var onRequestPushPermission: () -> Void = {}

    var body: some View {
        ComposeView(appearance: $appearance, onRequestPushPermission: onRequestPushPermission)
            .ignoresSafeArea()
            .preferredColorScheme(appearance)
    }
}
