package com.yue.health.feature.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavPathsTest {

    @Test
    fun joinUrl_normalizes_slashes_and_base() {
        assertEquals(
            "https://nas.example.com/dav/HealthNote/healthnote-backup.zip",
            WebDavPaths.joinUrl("https://nas.example.com/dav/", "HealthNote", "healthnote-backup.zip")
        )
        assertEquals(
            "https://nas.example.com/dav/a/b/c",
            WebDavPaths.joinUrl("https://nas.example.com/dav", "/a/", "/b/c/")
        )
    }

    @Test
    fun joinUrl_encodes_chinese_and_spaces() {
        assertEquals(
            "https://x.test/dav/%E5%A4%87%E4%BB%BD/a%20b.zip",
            WebDavPaths.joinUrl("https://x.test/dav", "备份", "a b.zip")
        )
    }

    @Test
    fun remoteFileUrl_uses_dir_and_fixed_file_name() {
        val cfg = WebDavConfig("https://nas.example.com/dav/", "u", "p", "我的备份")
        assertEquals(
            "https://nas.example.com/dav/%E6%88%91%E7%9A%84%E5%A4%87%E4%BB%BD/healthnote-backup.zip",
            WebDavPaths.remoteFileUrl(cfg)
        )
    }

    @Test
    fun tempFileUrl_is_same_dir_with_uploading_name() {
        val cfg = WebDavConfig("https://nas.example.com/dav", "u", "p", "HealthNote")
        assertEquals(
            "https://nas.example.com/dav/HealthNote/healthnote-backup.uploading.zip",
            WebDavPaths.tempFileUrl(cfg)
        )
    }

    @Test
    fun tempFile_keeps_zip_extension_for_upload_whitelist() {
        assertTrue(WebDavPaths.TEMP_FILE_NAME.endsWith(".zip"))
        assertTrue(WebDavPaths.TEMP_FILE_NAME != WebDavPaths.FILE_NAME)
        assertTrue(WebDavPaths.FILE_NAME.endsWith(".zip"))
    }

    @Test
    fun dirUrls_lists_each_nested_segment() {
        val cfg = WebDavConfig("https://nas.example.com/dav", "u", "p", "apps/healthnote")
        assertEquals(
            listOf(
                "https://nas.example.com/dav/apps",
                "https://nas.example.com/dav/apps/healthnote"
            ),
            WebDavPaths.dirUrls(cfg)
        )
        assertTrue(WebDavPaths.dirUrls(cfg.copy(dir = " / ")).isEmpty())
    }

    @Test
    fun signature_is_stable_and_changes_with_remote_state() {
        val a = WebDavPaths.signature("\"abc\"", "Sat, 19 Dec 2026 10:00:00 GMT", 1234)
        val b = WebDavPaths.signature("\"abc\"", "Sat, 19 Dec 2026 10:00:00 GMT", 1234)
        val c = WebDavPaths.signature("\"def\"", "Sat, 19 Dec 2026 10:00:00 GMT", 1234)
        val d = WebDavPaths.signature("\"abc\"", "Sat, 19 Dec 2026 10:00:00 GMT", 1235)
        assertEquals(a, b)
        assertTrue(a != c)
        assertTrue(a != d)
        assertEquals("||", WebDavPaths.signature(null, null, null))
    }
}
