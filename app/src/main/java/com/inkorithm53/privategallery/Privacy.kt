// SPDX-License-Identifier: GPL-3.0-only
package com.inkorithm53.privategallery

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Privacy(context: Context) {
    val prefs = context.getSharedPreferences("gallery_settings", Context.MODE_PRIVATE)
    val hasPin get() = prefs.contains("pin_hash")
    val biometric get() = prefs.getBoolean("biometric",false)
    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec=PBEKeySpec(pin.toCharArray(),salt,160000,256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
    fun setPin(pin: String) {
        require(pin.length in 6..12 && pin.all { it in '0'..'9' })
        val salt=ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP))
            .putString("pin_hash",Base64.encodeToString(hash(pin,salt),Base64.NO_WRAP)).apply()
    }
    fun verify(pin: String): Boolean = runCatching {
        val salt=Base64.decode(prefs.getString("salt",""),Base64.NO_WRAP)
        val expected=Base64.decode(prefs.getString("pin_hash",""),Base64.NO_WRAP)
        MessageDigest.isEqual(expected,hash(pin,salt))
    }.getOrDefault(false)
    fun disable() { prefs.edit().remove("salt").remove("pin_hash").remove("biometric").apply() }
    fun enableBiometric(enabled: Boolean) { prefs.edit().putBoolean("biometric",enabled).apply() }
}
