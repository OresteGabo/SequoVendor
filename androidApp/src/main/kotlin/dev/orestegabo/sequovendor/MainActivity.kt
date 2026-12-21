package dev.orestegabo.sequovendor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.view.WindowCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import dev.orestegabo.sequovendor.core.auth.GoogleSignInFailureReason
import dev.orestegabo.sequovendor.core.auth.GoogleSignInResult
import dev.orestegabo.sequovendor.core.notifications.VendorPushBridge
import dev.orestegabo.sequovendor.core.store.StorefrontPhotoSelection
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import kotlin.coroutines.resume

private const val GoogleSignInTag = "SequoVendorGoogleSignIn"

class MainActivity : ComponentActivity() {
    private lateinit var push: AndroidVendorPush
    private val credentialManager by lazy { CredentialManager.create(this) }
    private val secureRandom = SecureRandom()
    private var legacyGoogleSignInContinuation: CancellableContinuation<GoogleSignInResult>? = null
    private val legacyGoogleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        completeLegacyGoogleSignIn(result)
    }
    private var storefrontPhotoContinuation: CancellableContinuation<Uri?>? = null
    private val storefrontPhotoLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val continuation = storefrontPhotoContinuation
        storefrontPhotoContinuation = null
        if (continuation?.isActive == true) continuation.resume(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        push = AndroidVendorPush(this)
        push.captureTap(intent)
        lifecycleScope.launch {
            VendorPushBridge.sessionEligible.collect { eligible ->
                if (eligible != null) push.updateSession(eligible)
            }
        }

        setContent {
            App(
                onGoogleSignIn = ::signInWithGoogle,
                onGoogleSignOut = {
                    runCatching {
                        credentialManager.clearCredentialState(ClearCredentialStateRequest())
                    }.onFailure { error ->
                        Log.w(GoogleSignInTag, "Could not clear Google credential state.", error)
                    }
                },
                onThemeChanged = { _, darkTheme ->
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !darkTheme
                        isAppearanceLightNavigationBars = !darkTheme
                    }
                },
                onStorefrontPhotoPick = ::pickStorefrontPhoto,
                onRequestPushPermission = push::requestPermission,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        push.captureTap(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        push.onResume()
    }

    override fun onPause() {
        push.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        push.onDestroy()
        super.onDestroy()
    }

    private suspend fun pickStorefrontPhoto(): StorefrontPhotoSelection {
        if (storefrontPhotoContinuation != null) return StorefrontPhotoSelection.Failed
        return try {
            val uri = suspendCancellableCoroutine<Uri?> { continuation ->
                storefrontPhotoContinuation = continuation
                try {
                    storefrontPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (failure: Exception) {
                    storefrontPhotoContinuation = null
                    continuation.resumeWith(Result.failure(failure))
                }
            } ?: return StorefrontPhotoSelection.Cancelled
            val jpeg = withContext(Dispatchers.IO) { readStorefrontPhoto(applicationContext, uri) }
            jpeg?.let { StorefrontPhotoSelection.Selected(it) } ?: StorefrontPhotoSelection.Failed
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            StorefrontPhotoSelection.Failed
        }
    }

    private suspend fun signInWithGoogle(): GoogleSignInResult {
        val googleIdOption = GetSignInWithGoogleOption.Builder(
            getString(R.string.google_server_client_id),
        )
            .setNonce(generateGoogleSignInNonce())
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(
                context = this,
                request = request,
            )
            val credential = result.credential
            Log.d(GoogleSignInTag, "Credential Manager returned ${credential::class.simpleName} type=${credential.type}")

            if (
                credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                if (googleCredential.idToken.isBlank()) {
                    Log.w(GoogleSignInTag, "Google credential did not include an ID token.")
                    return GoogleSignInResult.Failure(GoogleSignInFailureReason.Unavailable)
                }
                Log.d(GoogleSignInTag, "Google credential accepted for sign-in.")
                GoogleSignInResult.Success(
                    idToken = googleCredential.idToken,
                    displayName = googleCredential.displayName,
                    email = googleCredential.id,
                    profilePictureUri = googleCredential.profilePictureUri?.toString(),
                )
            } else {
                Log.w(GoogleSignInTag, "Google returned unsupported credential type=${credential.type}.")
                GoogleSignInResult.Failure(GoogleSignInFailureReason.Failed)
            }
        } catch (error: GetCredentialCancellationException) {
            if (error.message?.contains("Account reauth failed", ignoreCase = true) == true) {
                Log.w(GoogleSignInTag, "Retrying Google sign-in with Play Services fallback.")
                signInWithLegacyGoogleClient()
            } else {
                GoogleSignInResult.Cancelled
            }
        } catch (error: GoogleIdTokenParsingException) {
            Log.e(GoogleSignInTag, "Google returned an invalid ID token credential.", error)
            GoogleSignInResult.Failure(GoogleSignInFailureReason.Failed)
        } catch (error: GetCredentialException) {
            Log.e(GoogleSignInTag, "Credential Manager failed.", error)
            GoogleSignInResult.Failure(GoogleSignInFailureReason.Failed)
        } catch (error: IllegalArgumentException) {
            Log.e(GoogleSignInTag, "Google sign-in response was invalid.", error)
            GoogleSignInResult.Failure(GoogleSignInFailureReason.Failed)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(GoogleSignInTag, "Unexpected Google sign-in failure.", error)
            GoogleSignInResult.Failure(GoogleSignInFailureReason.Failed)
        }
    }

    private suspend fun signInWithLegacyGoogleClient(): GoogleSignInResult =
        suspendCancellableCoroutine { continuation ->
            if (legacyGoogleSignInContinuation != null) {
                continuation.resume(GoogleSignInResult.Failure(GoogleSignInFailureReason.InProgress))
                return@suspendCancellableCoroutine
            }

            val googleSignInOptions = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.google_server_client_id))
                .requestEmail()
                .requestProfile()
                .build()
            val googleSignInClient = GoogleSignIn.getClient(this, googleSignInOptions)

            continuation.invokeOnCancellation {
                if (legacyGoogleSignInContinuation === continuation) {
                    legacyGoogleSignInContinuation = null
                }
            }

            googleSignInClient.signOut().addOnCompleteListener {
                if (!continuation.isActive) return@addOnCompleteListener
                legacyGoogleSignInContinuation = continuation
                runCatching {
                    legacyGoogleSignInLauncher.launch(googleSignInClient.signInIntent)
                }.onFailure { error ->
                    if (legacyGoogleSignInContinuation === continuation) {
                        legacyGoogleSignInContinuation = null
                    }
                    Log.e(GoogleSignInTag, "Could not launch Play Services Google sign-in fallback.", error)
                    continuation.resume(GoogleSignInResult.Failure(GoogleSignInFailureReason.Failed))
                }
            }
        }

    private fun completeLegacyGoogleSignIn(result: ActivityResult) {
        val continuation = legacyGoogleSignInContinuation ?: return
        legacyGoogleSignInContinuation = null
        if (!continuation.isActive) return

        val account = try {
            GoogleSignIn.getSignedInAccountFromIntent(result.data).getResult(ApiException::class.java)
        } catch (error: ApiException) {
            if (result.data == null || error.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED) {
                continuation.resume(GoogleSignInResult.Cancelled)
                return
            }
            Log.e(GoogleSignInTag, "Play Services Google sign-in failed with status ${error.statusCode}.", error)
            continuation.resume(GoogleSignInResult.Failure(GoogleSignInFailureReason.Failed))
            return
        } catch (error: Throwable) {
            Log.e(GoogleSignInTag, "Play Services Google sign-in failed.", error)
            continuation.resume(GoogleSignInResult.Failure(GoogleSignInFailureReason.Failed))
            return
        }

        val idToken = account.idToken
        if (idToken.isNullOrBlank()) {
            Log.w(GoogleSignInTag, "Play Services Google sign-in did not return an ID token.")
            continuation.resume(GoogleSignInResult.Failure(GoogleSignInFailureReason.Unavailable))
            return
        }

        Log.d(GoogleSignInTag, "Play Services Google credential accepted for sign-in.")
        continuation.resume(
            GoogleSignInResult.Success(
                idToken = idToken,
                displayName = account.displayName,
                email = account.email,
                profilePictureUri = account.photoUrl?.toString(),
            ),
        )
    }

    private fun generateGoogleSignInNonce(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
