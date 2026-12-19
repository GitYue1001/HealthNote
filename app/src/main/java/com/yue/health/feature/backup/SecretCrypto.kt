package com.yue.health.feature.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 本机敏感短字符串加密（v1.10.0，目前用于 WebDAV 密码）：
 * Android Keystore 中不可导出的 AES-256-GCM 密钥加密，密文（IV + 密文）Base64 存 DataStore。
 * 与体检 PDF 一样绑定本机 Keystore：卸载 / 清除数据后原密文不可解密。
 */
object SecretCrypto {
    private const val KEY_ALIAS = "healthnote_webdav_secret"
    private const val GCM_TAG_BITS = 128
    private const val IV_LEN = 12

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, obtainKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val out = ByteArray(iv.size + ct.size)
        iv.copyInto(out, 0)
        ct.copyInto(out, iv.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    /** 解密失败（密钥丢失 / 密文损坏）返回 null。 */
    fun decrypt(cipherText: String): String? {
        if (cipherText.isEmpty()) return ""
        return try {
            val data = Base64.decode(cipherText, Base64.NO_WRAP)
            if (data.size <= IV_LEN) return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                obtainKey(),
                GCMParameterSpec(GCM_TAG_BITS, data, 0, IV_LEN)
            )
            val plain = cipher.doFinal(data, IV_LEN, data.size - IV_LEN)
            String(plain, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun obtainKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }
}
