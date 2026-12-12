package ru.vlsu.myng.mobile

import android.app.Application
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class MyngAccount(val username: String, val email: String, val role: String)

internal data class AuthState(
    val loading: Boolean = true,
    val account: MyngAccount? = null,
    val registeredEmail: String? = null,
    val error: String? = null,
)

internal class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val current = MutableStateFlow(AuthState())
    val state = current.asStateFlow()
    private val api = ApiClient()
    private val vault = TokenVault(application)
    private var expiry: Job? = null
    private var activeSession: StoredSession? = null

    init {
        viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { vault.read() }
                when {
                    session == null -> current.value = AuthState(loading = false)
                    session.expiresAt <= System.currentTimeMillis() -> signOut()
                    else -> activate(session, account(session.token))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (error is ApiError && error.status == 401) signOut()
                else current.value = AuthState(loading = false, error = "Не удалось восстановить вход.")
            }
        }
    }

    fun register(username: String, email: String, password: String, confirmation: String) = submit {
        api.request("api/v1/auth/register", JSONObject()
            .put("username", username.trim()).put("email", email.trim())
            .put("password", password).put("confirmPassword", confirmation))
        current.value = AuthState(loading = false, registeredEmail = email.trim())
    }

    fun login(email: String, password: String) = submit {
        val tokenResponse = api.request("api/v1/auth/login", JSONObject()
            .put("email", email.trim()).put("password", password))
        val session = StoredSession(tokenResponse.getString("accessToken"),
            System.currentTimeMillis() + tokenResponse.getLong("expiresIn") * 1_000)
        val profile = account(session.token)
        withContext(Dispatchers.IO) { vault.write(session) }
        activate(session, profile)
    }

    fun clearMessage() {
        current.update { it.copy(error = null, registeredEmail = null) }
    }

    internal suspend fun <T> withSession(request: suspend (String) -> T): T {
        val session = activeSession ?: throw ApiError(401, "Войдите в аккаунт.")
        if (session.expiresAt <= System.currentTimeMillis()) {
            signOut()
            throw ApiError(401, "Срок входа истёк. Войдите снова.")
        }
        try {
            val result = request(session.token)
            if (activeSession !== session) throw CancellationException("Session changed")
            return result
        } catch (error: ApiError) {
            if (error.status == 401 && activeSession === session) signOut()
            throw error
        }
    }

    fun signOut() {
        activeSession = null
        expiry?.cancel()
        current.value = AuthState()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { vault.clear() }
            current.value = AuthState(loading = false)
        }
    }

    private fun activate(session: StoredSession, profile: MyngAccount) {
        expiry?.cancel()
        activeSession = session
        current.value = AuthState(loading = false, account = profile)
        expiry = viewModelScope.launch {
            delay((session.expiresAt - System.currentTimeMillis()).coerceAtLeast(0))
            activeSession = null
            current.value = AuthState()
            withContext(Dispatchers.IO) { vault.clear() }
            current.value = AuthState(loading = false, error = "Срок входа истёк. Войдите снова.")
        }
    }

    private suspend fun account(token: String): MyngAccount {
        val json = api.request("api/v1/auth/me", bearer = token)
        return MyngAccount(json.getString("username"), json.getString("email"), json.getString("role"))
    }

    private fun submit(action: suspend () -> Unit) {
        if (current.value.loading || current.value.account != null) return
        current.value = AuthState()
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = when (error) {
                    is ApiError -> error.serverMessage ?: "Сервер отклонил запрос (" + error.status + ")."
                    is IllegalStateException -> error.message ?: "Не удалось выполнить запрос."
                    else -> "Не удалось выполнить запрос. Проверьте подключение к MYNG."
                }
                current.value = AuthState(loading = false, error = message)
            }
        }
    }
}

private data class StoredSession(val token: String, val expiresAt: Long)

private class TokenVault(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "myng-session"))
    private val keyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    fun read(): StoredSession? {
        return try {
            val payload = file.readFully()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, payload.copyOfRange(0, IV_BYTES)))
            val json = JSONObject(String(cipher.doFinal(payload.copyOfRange(IV_BYTES, payload.size)), Charsets.UTF_8))
            StoredSession(json.getString("token"), json.getLong("expiresAt"))
        } catch (_: java.io.FileNotFoundException) {
            null
        } catch (_: Exception) {
            clear()
            null
        }
    }

    fun write(session: StoredSession) {
        val json = JSONObject().put("token", session.token).put("expiresAt", session.expiresAt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        check(cipher.iv.size == IV_BYTES)
        val payload = cipher.iv + cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        val stream = file.startWrite()
        try {
            stream.write(payload)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    fun clear() = file.delete()

    private fun key(): SecretKey {
        val alias = "myng-auth-token"
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build())
        return generator.generateKey()
    }

    companion object {
        private const val IV_BYTES = 12
    }
}
