package io.github.kezlab.studytimer

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface AccountStore {
    fun access(): Access?
    fun setAccess(auth: Access?)
    fun notebook(owner: String?): Store
    fun wallet(owner: String?): Wallet
    fun saveWallet(owner: String?, wallet: Wallet)
}

class ServiceScope(private val origin: String) {
    val identityKey = if (origin == LOOPBACK) "identity" else "identity.$origin"
    fun ownerKey(owner: String?) = if (owner == null || origin == LOOPBACK) owner else "$origin#$owner"
}

class DeviceStore(private val prefs: SharedPreferences, origin: String) : AccountStore {
    private val scope = ServiceScope(origin)
    override fun notebook(owner: String?) = StudyStore(prefs, scope.ownerKey(owner))
    private fun walletKey(owner: String?) = "wallet.${scope.ownerKey(owner) ?: "local"}"

    override fun wallet(owner: String?): Wallet = prefs.getString(walletKey(owner), null)?.let {
        Json.decodeFromString<Wallet>(it)
    } ?: Wallet()

    override fun saveWallet(owner: String?, wallet: Wallet) {
        prefs.edit { putString(walletKey(owner), Json.encodeToString(wallet)) }
    }

    private fun key(): SecretKey {
        val alias = "studytimer.identity"
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keys.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }

    override fun setAccess(auth: Access?) {
        if (auth == null) {
            prefs.edit { remove(scope.identityKey) }
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(Json.encodeToString(auth).toByteArray())
        prefs.edit { putString(scope.identityKey, Base64.encodeToString(sealed, Base64.NO_WRAP)) }
    }

    override fun access(): Access? {
        val value = prefs.getString(scope.identityKey, null) ?: return null
        return runCatching {
            val sealed = Base64.decode(value, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, 12))
            Json.decodeFromString<Access>(cipher.doFinal(sealed, 12, sealed.size - 12).decodeToString())
        }.getOrElse {
            // A replaced keystore invalidates only the sign-in, never the notebooks.
            setAccess(null)
            null
        }
    }
}
