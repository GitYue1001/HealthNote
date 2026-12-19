package com.yue.health.feature.lab

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PdfVault v2 加密文件字节布局的装配/拆分往返测试。 */
class PdfVaultFormatTest {

    @Test
    fun `装配后拆分能无损往返`() {
        val wrapIv = ByteArray(12) { it.toByte() }
        val wrappedKey = ByteArray(32) { (it * 7).toByte() }
        val dataIv = ByteArray(12) { (it + 100).toByte() }
        val cipherText = "health-report-pdf-cipher-bytes".toByteArray()

        val bytes = PdfVaultFormat.assemble(wrapIv, wrappedKey, dataIv, cipherText)
        val parts = PdfVaultFormat.split(bytes)!!

        assertArrayEquals(wrapIv, parts.wrapIv)
        assertArrayEquals(wrappedKey, parts.wrappedKey)
        assertArrayEquals(dataIv, parts.dataIv)
        assertArrayEquals(cipherText, parts.cipherText)
    }

    @Test
    fun `空密文也能往返`() {
        val bytes = PdfVaultFormat.assemble(
            ByteArray(12) { 1 }, ByteArray(32) { 2 }, ByteArray(12) { 3 }, ByteArray(0)
        )
        val parts = PdfVaultFormat.split(bytes)!!
        assertTrue(parts.cipherText.isEmpty())
        assertEquals(32, parts.wrappedKey.size)
    }

    @Test
    fun `文件以 HNKV2 标头开始`() {
        val bytes = PdfVaultFormat.assemble(
            ByteArray(12), ByteArray(32), ByteArray(12), ByteArray(1)
        )
        assertArrayEquals("HNKV2".toByteArray(Charsets.US_ASCII), bytes.copyOfRange(0, 5))
    }

    @Test
    fun `旧格式数据（无标头）拆分返回 null`() {
        // v1.6.0 旧格式：IV(12) + 密文，没有 HNKV2 标头
        val legacy = ByteArray(12 + 64) { it.toByte() }
        assertNull(PdfVaultFormat.split(legacy))
    }

    @Test
    fun `过短或损坏数据返回 null`() {
        assertNull(PdfVaultFormat.split(ByteArray(4)))
        val headerOnly = PdfVaultFormat.TAG + ByteArray(10)
        assertNull(PdfVaultFormat.split(headerOnly))
        // 标头正确但声明长度超过实际数据
        val bad = PdfVaultFormat.TAG + ByteArray(12) + byteArrayOf(0, 0, 0x7F, 0x7F) +
            ByteArray(32) + ByteArray(12)
        assertNull(PdfVaultFormat.split(bad))
    }

    @Test
    fun `标头大小写敏感`() {
        val fake = "hnkv2".toByteArray(Charsets.US_ASCII) + ByteArray(12 + 4 + 32 + 12 + 8)
        assertNull(PdfVaultFormat.split(fake))
        assertFalse(PdfVaultFormat.split(fake) != null)
    }
}
