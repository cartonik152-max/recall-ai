package com.recallai.app.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import com.recallai.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

data class AuthUser(val uid: String, val email: String?, val name: String?, val viaGoogle: Boolean)

/** Why a sign-in step failed, mapped to a friendly message in the UI. */
class AuthException(val kind: Kind, cause: Throwable? = null) : Exception(kind.name, cause) {
    enum class Kind { INVALID_EMAIL, WRONG_CREDENTIALS, EMAIL_TAKEN, WEAK_PASSWORD, TOO_MANY, OFFLINE, CANCELLED, NO_GOOGLE_ACCOUNT, GOOGLE_NOT_SET_UP, RECENT_LOGIN, GENERIC }
}

/**
 * Accounts through Firebase Authentication (email + password, and Sign in with Google via Credential Manager).
 * Only active when the app was built with a google-services.json ([enabled]); otherwise there are no accounts.
 * Passwords never touch our code beyond being handed to Firebase; we keep no copy.
 */
class AuthManager(private val context: Context) {
    val enabled: Boolean = BuildConfig.AUTH_ENABLED

    private val auth: FirebaseAuth? = if (enabled) runCatching { FirebaseAuth.getInstance() }.onFailure { Log.w("Recall", "Firebase not available", it) }.getOrNull() else null

    private val _user = MutableStateFlow(auth?.currentUser?.toUser())
    val user: StateFlow<AuthUser?> = _user.asStateFlow()

    init {
        auth?.addAuthStateListener { _user.value = it.currentUser?.toUser() }
    }

    private fun com.google.firebase.auth.FirebaseUser.toUser() =
        AuthUser(uid, email, displayName, providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID })

    private fun requireAuth(): FirebaseAuth = auth ?: throw AuthException(AuthException.Kind.GENERIC)

    /** Fresh Firebase ID token for our server (null when signed out or accounts are off). */
    suspend fun idToken(): String? = runCatching { auth?.currentUser?.getIdToken(false)?.await()?.token }.getOrNull()

    suspend fun signIn(email: String, password: String) = guard { requireAuth().signInWithEmailAndPassword(email.trim(), password).await() }

    suspend fun register(email: String, password: String) = guard {
        val result = requireAuth().createUserWithEmailAndPassword(email.trim(), password).await()
        runCatching { result.user?.sendEmailVerification()?.await() }
    }

    suspend fun sendReset(email: String) = guard { requireAuth().sendPasswordResetEmail(email.trim()).await() }

    /** Sign in with Google: the system account picker, then Firebase. Needs the Google provider enabled in Firebase. */
    suspend fun signInWithGoogle(activity: Activity) = guard {
        val clientId = webClientId() ?: throw AuthException(AuthException.Kind.GOOGLE_NOT_SET_UP)
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
            .build()
        val response = try {
            CredentialManager.create(activity).getCredential(activity, request)
        } catch (e: GetCredentialCancellationException) {
            throw AuthException(AuthException.Kind.CANCELLED, e)
        } catch (e: NoCredentialException) {
            throw AuthException(AuthException.Kind.NO_GOOGLE_ACCOUNT, e)
        }
        val cred = response.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw AuthException(AuthException.Kind.GENERIC)
        val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
        requireAuth().signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    suspend fun signOut() {
        auth?.signOut()
        // Forget the chosen Google account too, so the picker shows again next time.
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }

    /** Deletes the Firebase account. Firebase may ask for a recent sign-in first ([AuthException.Kind.RECENT_LOGIN]). */
    suspend fun deleteAccount() = guard { requireAuth().currentUser?.delete()?.await() }

    /** The OAuth web client id generated from google-services.json (present once Google sign-in is enabled in Firebase). */
    private fun webClientId(): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id).takeIf { it.isNotBlank() }
    }

    private suspend fun <T> guard(block: suspend () -> T): T = try {
        block()
    } catch (e: AuthException) {
        throw e
    } catch (e: FirebaseAuthWeakPasswordException) {
        throw AuthException(AuthException.Kind.WEAK_PASSWORD, e)
    } catch (e: FirebaseAuthUserCollisionException) {
        throw AuthException(AuthException.Kind.EMAIL_TAKEN, e)
    } catch (e: FirebaseAuthRecentLoginRequiredException) {
        throw AuthException(AuthException.Kind.RECENT_LOGIN, e)
    } catch (e: FirebaseAuthInvalidUserException) {
        throw AuthException(AuthException.Kind.WRONG_CREDENTIALS, e)
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        throw AuthException(if (e.errorCode == "ERROR_INVALID_EMAIL") AuthException.Kind.INVALID_EMAIL else AuthException.Kind.WRONG_CREDENTIALS, e)
    } catch (e: FirebaseTooManyRequestsException) {
        throw AuthException(AuthException.Kind.TOO_MANY, e)
    } catch (e: FirebaseNetworkException) {
        throw AuthException(AuthException.Kind.OFFLINE, e)
    } catch (e: Exception) {
        Log.w("Recall", "Auth failed", e)
        throw AuthException(AuthException.Kind.GENERIC, e)
    }
}
