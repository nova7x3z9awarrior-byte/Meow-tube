package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Account presentation state retained for the existing Settings UI. */
data class GoogleAccountState(
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val isSignedIn: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null
)

/**
 * Compatibility facade for the existing ViewModel API. Authentication itself is
 * YouTube device-code OAuth; there is no Firebase or Google Credential Manager flow.
 */
class GoogleAuthManager(context: Context) {
    private val manager = DeviceCodeAuthManager.get(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(
        GoogleAccountState(isSignedIn = manager.state.value.isSignedIn)
    )
    val state: StateFlow<GoogleAccountState> = mutableState.asStateFlow()

    init {
        scope.launch {
            manager.state.collect { state ->
                mutableState.value = GoogleAccountState(
                    displayName = if (state.isSignedIn) "YouTube account" else null,
                    isSignedIn = state.isSignedIn,
                    isLoading = state.isLoading,
                    error = state.error
                )
            }
        }
    }

    fun signIn(activity: Activity) {
        mutableState.value = mutableState.value.copy(isLoading = true, error = null)
        activity.startActivity(Intent(activity, DeviceCodeSignInActivity::class.java))
    }

    fun signOut(@Suppress("UNUSED_PARAMETER") activity: Activity) {
        manager.signOut()
    }
}
