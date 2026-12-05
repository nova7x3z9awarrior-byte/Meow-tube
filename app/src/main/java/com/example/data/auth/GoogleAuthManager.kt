package com.example.data.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class GoogleAccountState(
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val isSignedIn: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null
)

class GoogleAuthManager(private val context: Context) {
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(GoogleAccountState())
    val state: kotlinx.coroutines.flow.StateFlow<GoogleAccountState> = _state

    private val firebaseAuth: FirebaseAuth? = runCatching {
        FirebaseApp.initializeApp(context)?.let { FirebaseAuth.getInstance(it) }
    }.getOrNull()

    init {
        firebaseAuth?.addAuthStateListener { auth ->
            val user = auth.currentUser
            _state.value = GoogleAccountState(
                displayName = user?.displayName,
                email = user?.email,
                photoUrl = user?.photoUrl?.toString(),
                isSignedIn = user != null
            )
        }
        if (firebaseAuth == null) {
            _state.value = GoogleAccountState(
                error = "Google sign-in is not configured yet. Add the Firebase google-services.json file and enable Google sign-in in Firebase Console."
            )
        }
    }

    suspend fun signIn(activity: Activity) {
        val auth = firebaseAuth ?: run {
            _state.value = _state.value.copy(
                error = "Google sign-in setup is missing. Add google-services.json and enable Google as a Firebase sign-in provider."
            )
            return
        }
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            val clientIdResource = context.resources.getIdentifier(
                "default_web_client_id", "string", context.packageName
            )
            if (clientIdResource == 0) {
                throw IllegalStateException("Missing OAuth web client ID. Add the Firebase google-services.json file.")
            }
            val webClientId = context.getString(clientIdResource)
            val googleOption = GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build()
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                throw IllegalStateException("Google did not return a valid sign-in credential.")
            }
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleToken.idToken, null)
            auth.signInWithCredential(firebaseCredential).awaitResult()
            val user = auth.currentUser
            _state.value = GoogleAccountState(
                displayName = user?.displayName,
                email = user?.email,
                photoUrl = user?.photoUrl?.toString(),
                isSignedIn = user != null
            )
        } catch (error: Exception) {
            _state.value = _state.value.copy(
                isLoading = false,
                error = error.localizedMessage ?: "Google sign-in failed. Please try again."
            )
        }
    }

    suspend fun signOut(activity: Activity) {
        firebaseAuth?.signOut()
        runCatching {
            CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
        }
        _state.value = GoogleAccountState()
    }

    private suspend fun <T> Task<T>.awaitResult(): T =
        suspendCancellableCoroutine { continuation ->
            addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    continuation.resume(task.result)
                } else {
                    continuation.resumeWithException(
                        task.exception ?: IllegalStateException("Authentication failed.")
                    )
                }
            }
        }
}
