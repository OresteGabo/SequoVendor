package dev.orestegabo.sequovendor.core.auth

import kotlinx.serialization.Serializable

sealed interface AppleSignInResult {
    data class Success(val idToken: String, val authorizationCode: String? = null) : AppleSignInResult {
        override fun toString(): String = "AppleSignInResult.Success"
    }
    data object Cancelled : AppleSignInResult
    data object Failed : AppleSignInResult
    data object Unavailable : AppleSignInResult
}

@Serializable
data class AppleSignInChallenge(val challengeId: String, val nonce: String)
