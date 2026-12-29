package com.kmerhosting.app.platform

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.kmerhosting.app.BuildConfig
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.store.Cache
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Name of this phone in the list of devices of the account. */
fun userAgent(): String = "KmerHosting/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE}; ${Build.MODEL.filter { it.code in 32..126 && it !in "();" }})"

/** AES key made and kept by the phone's secure hardware; only the encrypted text is on the disk. */
class KeystoreSecrets(context: Context) : SecretStore {
    private val file = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
            )
            generateKey()
        }
    }

    // A text that cannot be read any more (key lost after a restore) means signed out, never a crash.
    override fun read(name: String): String? = runCatching {
        val saved = Base64.decode(file.getString(name, null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(MODE)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, saved, 0, 12))
        String(cipher.doFinal(saved, 12, saved.size - 12))
    }.getOrNull()

    override fun write(name: String, value: String?) {
        if (value == null) {
            file.edit().remove(name).commit()
            return
        }
        val cipher = Cipher.getInstance(MODE)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        file.edit().putString(name, Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)).commit()
    }

    private companion object {
        const val ALIAS = "kmerhosting"
        const val MODE = "AES/GCM/NoPadding"
    }
}

class AndroidPrefs(context: Context) : Prefs {
    private val file = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    override fun get(name: String): String? = file.getString(name, null)
    override fun set(name: String, value: String?) = file.edit().putString(name, value).apply()
}

/** Private files, never in a backup, erased at sign-out. */
class AndroidCache(private val context: Context) : Cache {
    private val folder = File(context.noBackupFilesDir, "account")
    private fun file(name: String) = File(folder, name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
    override fun read(name: String): String? = file(name).takeIf { it.exists() }?.readText()
    override fun write(name: String, value: String?) {
        folder.mkdirs()
        if (value == null) file(name).delete() else file(name).writeText(value)
    }
    override fun clear() {
        folder.deleteRecursively()
        RemoteImages.clear(context)
        documents(context).deleteRecursively()
    }
}
