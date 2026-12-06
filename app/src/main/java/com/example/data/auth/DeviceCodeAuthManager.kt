package com.example.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.liskovsoft.youtubeapi.videoinfo.V2.AccessToken
import com.liskovsoft.youtubeapi.videoinfo.V2.AccountToken
import com.liskovsoft.youtubeapi.videoinfo.V2.HttpClient
import com.liskovsoft.youtubeapi.videoinfo.V2.HttpReply
import com.liskovsoft.youtubeapi.videoinfo.V2.HttpRequest
import com.liskovsoft.youtubeapi.videoinfo.V2.SignInClient
import com.liskovsoft.youtubeapi.videoinfo.V2.SignInCode
import com.liskovsoft.youtubeapi.videoinfo.V2.loadSignInCode
import com.liskovsoft.youtubeapi.videoinfo.V2.loadSignInCredentials
import com.liskovsoft.youtubeapi.videoinfo.V2.pollSignIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class DeviceAccountState(
    val isSignedIn: Boolean = false,
    val isLoading: Boolean = false,
    val userCode: String? = null,
    val verificationUrl: String? = null,
    val error: String? = null
)

/**
 * YouTube device-code sign-in based on the MediaServiceCore flow used by newtube-Suii.
 * OAuth credentials and tokens are encrypted with an Android Keystore AES-GCM key.
 */
class DeviceCodeAuthManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("youtube_device_auth", Context.MODE_PRIVATE)
    private val httpClient = OkHttpClient.Builder().followRedirects(false).build()
    private val transport = object : HttpClient {
        override fun execute(request: HttpRequest): HttpReply {
            val builder = Request.Builder().url(request.url)
            request.headers.forEach { (name, value) -> builder.header(name, value) }
            val body = if (request.method == "POST") request.body.toRequestBody(
                (request.headers.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
                    ?: "application/json").toMediaType()
            ) else null
            httpClient.newCall(builder.method(request.method, body).build()).execute().use { response ->
                return HttpReply(
                    response.code,
                    response.body?.string().orEmpty(),
                    response.headers.toMultimap().mapValues { it.value.joinToString(", ") }
                )
            }
        }
    }

    private val mutableState = MutableStateFlow(DeviceAccountState(isSignedIn = hasRefreshToken()))
    val state: StateFlow<DeviceAccountState> = mutableState.asStateFlow()
    @Volatile private var signInClient: SignInClient? = restoreClient()
    @Volatile private var accessToken: AccessToken? = restoreToken()

    suspend fun requestCode(): SignInCode = withContext(Dispatchers.IO) {
        mutableState.value = DeviceAccountState(isSignedIn = hasRefreshToken(), isLoading = true)
        try {
            val credentials = loadSignInCredentials(transport).value
                ?: error("YouTube sign-in credentials could not be loaded.")
            val deviceId = read(KEY_DEVICE_ID) ?: UUID.randomUUID().toString().also { write(KEY_DEVICE_ID, it) }
            val client = SignInClient(credentials.clientId, credentials.clientSecret, deviceId)
            val code = loadSignInCode(client, transport).value
                ?: error("YouTube did not return an activation code.")
            signInClient = client
            write(KEY_CLIENT_ID, client.clientId)
            write(KEY_CLIENT_SECRET, client.clientSecret)
            mutableState.value = DeviceAccountState(
                isSignedIn = hasRefreshToken(),
                userCode = code.userCode,
                verificationUrl = code.verificationUrl
            )
            code
        } catch (error: Exception) {
            mutableState.value = DeviceAccountState(isSignedIn = hasRefreshToken(), error = safeMessage(error))
            throw error
        }
    }

    suspend fun waitForApproval(code: SignInCode) = withContext(Dispatchers.IO) {
        val client = signInClient ?: error("Please request a new activation code.")
        try {
            val result = runInterruptible {
                pollSignIn(code, client, transport)
            }
            val token = result.value ?: error(
                when (result.error?.code) {
                    "expired_token" -> "The activation code expired. Please try again."
                    "access_denied" -> "Sign-in was declined."
                    else -> "YouTube sign-in was not completed."
                }
            )
            accessToken = token
            write(KEY_ACCESS_TOKEN, token.accessToken)
            write(KEY_REFRESH_TOKEN, token.refreshToken)
            write(KEY_EXPIRES_AT, token.expiresAtMs.toString())
            mutableState.value = DeviceAccountState(isSignedIn = true)
        } catch (error: Exception) {
            mutableState.value = DeviceAccountState(isSignedIn = hasRefreshToken(), error = safeMessage(error))
            throw error
        }
    }

    suspend fun getAccessToken(): String? = withContext(Dispatchers.IO) {
        val client = signInClient ?: restoreClient() ?: return@withContext null
        val current = accessToken ?: restoreToken() ?: return@withContext null
        val fresh = AccountToken(current, client, transport).token().value ?: return@withContext null
        accessToken = fresh
        write(KEY_ACCESS_TOKEN, fresh.accessToken)
        write(KEY_EXPIRES_AT, fresh.expiresAtMs.toString())
        fresh.accessToken
    }

    fun signOut() {
        listOf(KEY_ACCESS_TOKEN, KEY_REFRESH_TOKEN, KEY_EXPIRES_AT).forEach { write(it, null) }
        accessToken = null
        mutableState.value = DeviceAccountState()
    }

    private fun restoreClient(): SignInClient? {
        val id = read(KEY_CLIENT_ID) ?: return null
        val secret = read(KEY_CLIENT_SECRET) ?: return null
        val device = read(KEY_DEVICE_ID) ?: return null
        return SignInClient(id, secret, device)
    }

    private fun restoreToken(): AccessToken? {
        val refresh = read(KEY_REFRESH_TOKEN) ?: return null
        return AccessToken(read(KEY_ACCESS_TOKEN).orEmpty(), refresh, read(KEY_EXPIRES_AT)?.toLongOrNull() ?: 0L)
    }

    private fun hasRefreshToken() = !read(KEY_REFRESH_TOKEN).isNullOrBlank()

    private fun safeMessage(error: Exception): String =
        error.message?.takeIf { it.length < 180 } ?: "Sign-in failed. Check your connection and try again."

    private fun read(key: String): String? =
        prefs.getString(key, null)?.let { decrypt(it) }

    private fun write(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key) else editor.putString(key, encrypt(value))
        check(editor.commit()) { "Unable to save YouTube account session." }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(
                KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return "v1:" + Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String? = runCatching {
        require(value.startsWith("v1:"))
        val bytes = Base64.decode(value.removePrefix("v1:"), Base64.NO_WRAP)
        val iv = bytes.copyOfRange(0, 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)))
    }.getOrNull()

    companion object {
        @Volatile private var shared: DeviceCodeAuthManager? = null
        fun get(context: Context): DeviceCodeAuthManager = shared ?: synchronized(this) {
            shared ?: DeviceCodeAuthManager(context.applicationContext).also { shared = it }
        }
        suspend fun currentAccessToken(): String? = shared?.getAccessToken()
        private const val KEY_ALIAS = "meowtube-youtube-auth-v1"
        private const val KEY_CLIENT_ID = "client_id"
        private const val KEY_CLIENT_SECRET = "client_secret"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_EXPIRES_AT = "expires_at"
    }
}
/*
*/
