package com.yue.health.feature.lab

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 体检报告 PDF 的本地加密存储（v2 格式）。
 *
 * 真机硬件 KeyStore 对单次大输入（数 MB）的 AES-GCM doFinal 可能抛
 * IllegalBlockSizeException（部分 ColorOS/硬件 KeyMaster 实现的限制；
 * 模拟器软件 KeyStore 无此限制）。因此 v2 采用信封加密：
 * - KeyStore 密钥只包封一个随机生成的 32 字节文件密钥（小操作，硬件必过）；
 * - PDF 本体用软件 AES-256-GCM（任意大小均可）加密。
 *
 * 文件布局（v2）：`HNKV2` + wrapIv(12) + wrappedKeyLen(4, BE) + wrappedKey
 *              + dataIv(12) + 密文。
 * v1.6.0 旧格式（IV(12) + KeyStore 密钥直接加密的密文）仍可解密，仅存量兼容。
 *
 * 查看时解密到 cacheDir 临时文件，用完即删；全程不触外存、不走网络。
 * 注意：导出备份功能在 v1.8.0 之前，KeyStore 密钥随应用卸载销毁，加密 PDF 不可迁移。
 */
object PdfVault {
    private const val KEY_ALIAS = "healthnote_lab_pdf"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val DIR_NAME = "lab_reports"

    fun dir(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** SHA-256 十六进制摘要（防重复导入用）。 */
    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** 信封加密并写入私有目录，返回加密文件。 */
    fun encryptToDir(context: Context, plain: ByteArray, baseName: String): File {
        val master = obtainKey()
        // 随机文件密钥：软件生成，不进 KeyStore
        val fileKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

        // 1) KeyStore 包封文件密钥（32 字节，小操作）
        val wrapCipher = Cipher.getInstance("AES/GCM/NoPadding")
        wrapCipher.init(Cipher.ENCRYPT_MODE, master)
        val wrapIv = wrapCipher.iv
        val wrappedKey = wrapCipher.doFinal(fileKey.encoded)

        // 2) 软件密钥加密大块数据（不受硬件 KeyStore 单次输入限制）
        val dataCipher = Cipher.getInstance("AES/GCM/NoPadding")
        dataCipher.init(Cipher.ENCRYPT_MODE, fileKey)
        val dataIv = dataCipher.iv
        val cipherText = dataCipher.doFinal(plain)

        val file = File(dir(context), "$baseName.enc")
        file.writeBytes(PdfVaultFormat.assemble(wrapIv, wrappedKey, dataIv, cipherText))
        return file
    }

    /** 解密为明文 PDF 字节（备份打包用；成功则不改动原加密文件）。 */
    fun decryptBytes(encrypted: File): ByteArray {
        val data = encrypted.readBytes()
        return if (data.size >= PdfVaultFormat.TAG.size &&
            data.copyOfRange(0, PdfVaultFormat.TAG.size).contentEquals(PdfVaultFormat.TAG)
        ) {
            // v2 信封格式
            val parts = PdfVaultFormat.split(data) ?: throw IllegalArgumentException("加密文件损坏")
            val unwrapCipher = Cipher.getInstance("AES/GCM/NoPadding")
            unwrapCipher.init(Cipher.DECRYPT_MODE, obtainKey(), GCMParameterSpec(GCM_TAG_BITS, parts.wrapIv))
            val fileKey = SecretKeySpec(unwrapCipher.doFinal(parts.wrappedKey), "AES")
            val dataCipher = Cipher.getInstance("AES/GCM/NoPadding")
            dataCipher.init(Cipher.DECRYPT_MODE, fileKey, GCMParameterSpec(GCM_TAG_BITS, parts.dataIv))
            dataCipher.doFinal(parts.cipherText)
        } else {
            // v1.6.0 旧格式：KeyStore 密钥直接加密（存量数据兼容）
            require(data.size > GCM_IV_LEN) { "加密文件损坏" }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                obtainKey(),
                GCMParameterSpec(GCM_TAG_BITS, data, 0, GCM_IV_LEN)
            )
            cipher.doFinal(data, GCM_IV_LEN, data.size - GCM_IV_LEN)
        }
    }

    /** 解密到 cacheDir 临时文件（调用方负责用完删除）；tag 区分同时打开同一份报告的不同栏位。 */
    fun decryptToCache(context: Context, encrypted: File, reportId: Long, tag: String = ""): File {
        val plain = decryptBytes(encrypted)
        val name = if (tag.isBlank()) "lab_view_$reportId.pdf" else "lab_view_${reportId}_$tag.pdf"
        val tmp = File(context.cacheDir, name)
        tmp.writeBytes(plain)
        return tmp
    }

    /** 删除缓存临时解密文件。 */
    fun deleteCachedPlain(context: Context, reportId: Long, tag: String = "") {
        val name = if (tag.isBlank()) "lab_view_$reportId.pdf" else "lab_view_${reportId}_$tag.pdf"
        File(context.cacheDir, name).delete()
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

/**
 * v2 加密文件字节布局（纯函数，便于单测）：
 * `HNKV2` + wrapIv(12) + wrappedKeyLen(4, BE) + wrappedKey + dataIv(12) + 密文。
 */
object PdfVaultFormat {
    val TAG = "HNKV2".toByteArray(Charsets.US_ASCII)
    private const val GCM_IV_LEN = 12

    data class Parts(
        val wrapIv: ByteArray,
        val wrappedKey: ByteArray,
        val dataIv: ByteArray,
        val cipherText: ByteArray
    )

    fun assemble(wrapIv: ByteArray, wrappedKey: ByteArray, dataIv: ByteArray, cipherText: ByteArray): ByteArray {
        val keyLen = wrappedKey.size
        require(keyLen <= 0xFFFF) { "wrappedKey 过长" }
        val out = ByteArray(TAG.size + GCM_IV_LEN + 4 + keyLen + GCM_IV_LEN + cipherText.size)
        var pos = 0
        fun put(src: ByteArray) {
            src.copyInto(out, pos); pos += src.size
        }
        put(TAG)
        put(wrapIv)
        out[pos] = ((keyLen shr 24) and 0xFF).toByte()
        out[pos + 1] = ((keyLen shr 16) and 0xFF).toByte()
        out[pos + 2] = ((keyLen shr 8) and 0xFF).toByte()
        out[pos + 3] = (keyLen and 0xFF).toByte()
        pos += 4
        put(wrappedKey)
        put(dataIv)
        put(cipherText)
        check(pos == out.size)
        return out
    }

    /** 拆分 v2 布局；不是 v2 格式（旧格式或损坏）返回 null。 */
    fun split(data: ByteArray): Parts? {
        if (data.size <= TAG.size + GCM_IV_LEN + 4 + GCM_IV_LEN) return null
        if (!data.copyOfRange(0, TAG.size).contentEquals(TAG)) return null
        var pos = TAG.size
        val wrapIv = data.copyOfRange(pos, pos + GCM_IV_LEN); pos += GCM_IV_LEN
        val keyLen = ((data[pos].toInt() and 0xFF) shl 24) or
            ((data[pos + 1].toInt() and 0xFF) shl 16) or
            ((data[pos + 2].toInt() and 0xFF) shl 8) or
            (data[pos + 3].toInt() and 0xFF)
        pos += 4
        if (keyLen <= 0 || pos + keyLen + GCM_IV_LEN > data.size) return null
        val wrappedKey = data.copyOfRange(pos, pos + keyLen); pos += keyLen
        val dataIv = data.copyOfRange(pos, pos + GCM_IV_LEN); pos += GCM_IV_LEN
        val cipherText = data.copyOfRange(pos, data.size)
        return Parts(wrapIv, wrappedKey, dataIv, cipherText)
    }
}
