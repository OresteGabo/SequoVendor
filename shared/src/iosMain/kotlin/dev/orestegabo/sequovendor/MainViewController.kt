package dev.orestegabo.sequovendor

import androidx.compose.ui.window.ComposeUIViewController
import dev.orestegabo.sequovendor.core.auth.AppleSignInResult
import dev.orestegabo.sequovendor.core.auth.GoogleSignInFailureReason
import dev.orestegabo.sequovendor.core.auth.GoogleSignInResult
import dev.orestegabo.sequovendor.core.store.MaxStorefrontPhotoBytes
import dev.orestegabo.sequovendor.core.store.StorefrontPhotoSelection
import dev.orestegabo.sequovendor.feature.settings.AppThemePreference
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import platform.Foundation.NSData
import platform.Foundation.NSError
import kotlin.coroutines.resume

@OptIn(ExperimentalForeignApi::class)
fun MainViewController(
    onGoogleSignIn: (((GoogleSignInResult) -> Unit) -> Unit) = { complete ->
        complete(GoogleSignInResult.Failure(GoogleSignInFailureReason.NotConfigured))
    },
    onAppleSignIn: (String, (AppleSignInResult) -> Unit) -> Unit = { _, complete ->
        complete(AppleSignInResult.Unavailable)
    },
    onGoogleSignOut: () -> Unit = {},
    onThemePreferenceChanged: (AppThemePreference) -> Unit = {},
    onStorefrontPhotoPick: ((NSData?, NSError?) -> Unit) -> Unit = { complete -> complete(null, null) },
    onRequestPushPermission: (() -> Unit)? = null,
) = ComposeUIViewController {
    App(
        onGoogleSignIn = {
            suspendCancellableCoroutine { continuation ->
                onGoogleSignIn { result ->
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }
            }
        },
        onAppleSignIn = { nonce ->
            suspendCancellableCoroutine { continuation ->
                onAppleSignIn(nonce) { result ->
                    if (continuation.isActive) continuation.resume(result)
                }
            }
        },
        onGoogleSignOut = { onGoogleSignOut() },
        onThemeChanged = { preference, _ -> onThemePreferenceChanged(preference) },
        onRequestPushPermission = onRequestPushPermission,
        onStorefrontPhotoPick = {
            suspendCancellableCoroutine { continuation ->
                onStorefrontPhotoPick { data, error ->
                    if (continuation.isActive) {
                        val jpeg = data?.takeIf { it.length in 1uL..MaxStorefrontPhotoBytes.toULong() }
                            ?.let { it.bytes?.readBytes(it.length.toInt()) }
                        continuation.resume(when {
                            jpeg != null -> StorefrontPhotoSelection.Selected(jpeg)
                            data == null && error == null -> StorefrontPhotoSelection.Cancelled
                            else -> StorefrontPhotoSelection.Failed
                        })
                    }
                }
            }
        },
    )
}
