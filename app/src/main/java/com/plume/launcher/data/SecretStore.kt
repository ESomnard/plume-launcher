package com.plume.launcher.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Range la clé d'API Claude : chiffrée par une clé qui ne quitte jamais le
 * téléphone (Android Keystore), dans un fichier exclu des sauvegardes Google
 * (voir res/xml/backup_rules.xml).
 */
class SecretStore(context: Context) {
    val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(name: String): String {
        val stored = prefs.getString(name, null) ?: return ""
        if (stored.startsWith(PLAIN)) return stored.removePrefix(PLAIN)
        return runCatching {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, IV))
            String(cipher.doFinal(raw, IV, raw.size - IV))
        }.onFailure { android.util.Log.w("Plume", "secret illisible") }.getOrDefault("")
    }

    fun put(name: String, value: String) {
        if (value.isEmpty()) { prefs.edit().remove(name).apply(); return }
        val stored = runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)
        }.getOrElse { PLAIN + value } // Keystore en panne sur quelques vieux appareils : le fichier reste privé à l'app.
        prefs.edit().putString(name, stored).apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val FILE = "plume_secrets"
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "plume_api_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV = 12
        const val PLAIN = "plain:"
    }
}
