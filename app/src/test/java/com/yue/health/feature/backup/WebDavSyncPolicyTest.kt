package com.yue.health.feature.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavSyncPolicyTest {

    private val targetA = WebDavSyncPolicy.targetKey("https://a.example.com/dav", "HealthNote", "yue")
    private val targetB = WebDavSyncPolicy.targetKey("https://b.example.com/dav", "HealthNote", "yue")

    // ---------------- targetKey / 归一化 ----------------

    @Test
    fun targetKey_ignores_url_case_trailing_slashes_and_dir_slashes() {
        val k1 = WebDavSyncPolicy.targetKey("HTTPS://A.Example.com/dav/", "/HealthNote/", " yue ")
        val k2 = WebDavSyncPolicy.targetKey("https://a.example.com/dav", "HealthNote", "yue")
        assertEquals(k2, k1)
    }

    @Test
    fun targetKey_changes_with_host_path_dir_or_user() {
        val base = WebDavSyncPolicy.targetKey("https://a.example.com/dav", "HealthNote", "yue")
        assertNotEquals(base, WebDavSyncPolicy.targetKey("https://a.example.com/other", "HealthNote", "yue"))
        assertNotEquals(base, WebDavSyncPolicy.targetKey("https://a.example.com/dav", "Backup", "yue"))
        assertNotEquals(base, WebDavSyncPolicy.targetKey("https://a.example.com/dav", "HealthNote", "other"))
        assertNotEquals(base, WebDavSyncPolicy.targetKey("http://a.example.com/dav", "HealthNote", "yue"))
    }

    @Test
    fun targetKey_keeps_path_case_sensitive() {
        // 归一化只处理 scheme / host，路径大小写不同视为不同目标（WebDAV 路径区分大小写）
        assertNotEquals(
            WebDavSyncPolicy.targetKey("https://a.example.com/Dav", "HealthNote", "u"),
            WebDavSyncPolicy.targetKey("https://a.example.com/dav", "HealthNote", "u")
        )
    }

    @Test
    fun normalizeHost_ignores_scheme_and_path() {
        assertEquals("nas.example.com:5006", WebDavSyncPolicy.normalizeHost("HTTPS://NAS.example.com:5006/dav/"))
        assertNotEquals(WebDavSyncPolicy.normalizeHost("https://a.example.com/dav"), WebDavSyncPolicy.normalizeHost("https://b.example.com/dav"))
        // 同一主机只把 http 换成 https 不算换主机（旧密码仍可继续发给同一主机）
        assertEquals(WebDavSyncPolicy.normalizeHost("https://a.example.com/dav"), WebDavSyncPolicy.normalizeHost("http://a.example.com/dav"))
    }

    // ---------------- decide：正常基线 ----------------

    @Test
    fun decide_both_unchanged_is_up_to_date() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s1", localDirty = false
        )
        assertEquals(SyncDecision(SyncAction.UP_TO_DATE, SyncReason.UP_TO_DATE), d)
    }

    @Test
    fun decide_only_local_changed_uploads() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s1", localDirty = true
        )
        assertEquals(SyncDecision(SyncAction.UPLOAD, SyncReason.LOCAL_CHANGED), d)
    }

    @Test
    fun decide_only_remote_changed_downloads() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s2", localDirty = false
        )
        assertEquals(SyncDecision(SyncAction.DOWNLOAD, SyncReason.REMOTE_CHANGED), d)
    }

    @Test
    fun decide_both_changed_conflicts() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s2", localDirty = true
        )
        assertEquals(SyncDecision(SyncAction.CONFLICT, SyncReason.BOTH_CHANGED), d)
    }

    @Test
    fun decide_remote_removed_reuploads() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = false, remoteSig = null, localDirty = false
        )
        assertEquals(SyncDecision(SyncAction.UPLOAD, SyncReason.REMOTE_REMOVED), d)
    }

    @Test
    fun decide_same_content_different_server_after_target_change_does_not_silently_download() {
        // 关键回归：换到另一台服务器（即使远端签名碰巧和旧基线一样），也绝不能按旧基线直接下载
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetB,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s1", localDirty = false
        )
        assertEquals(SyncDecision(SyncAction.CONFLICT, SyncReason.TARGET_CHANGED), d)
    }

    // ---------------- decide：无基线 / 换目标 ----------------

    @Test
    fun decide_never_synced_with_empty_remote_uploads() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 0L, baselineTarget = "", currentTarget = targetA,
            lastRemoteSig = "", remoteExists = false, remoteSig = null, localDirty = false
        )
        assertEquals(SyncDecision(SyncAction.UPLOAD, SyncReason.NEVER_SYNCED), d)
    }

    @Test
    fun decide_never_synced_with_existing_remote_conflicts() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 0L, baselineTarget = "", currentTarget = targetA,
            lastRemoteSig = "", remoteExists = true, remoteSig = "s1", localDirty = false
        )
        assertEquals(SyncDecision(SyncAction.CONFLICT, SyncReason.NEVER_SYNCED), d)
    }

    @Test
    fun decide_target_changed_with_empty_new_remote_uploads() {
        // 换到一台还没有备份的新服务器：直接上传本机数据是安全的
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 0L, baselineTarget = targetA, currentTarget = targetB,
            lastRemoteSig = "", remoteExists = false, remoteSig = null, localDirty = true
        )
        assertEquals(SyncDecision(SyncAction.UPLOAD, SyncReason.TARGET_CHANGED), d)
    }

    // ---------------- decide：旧版本遗留基线（归属不明） ----------------

    @Test
    fun decide_legacy_baseline_remote_unchanged_up_to_date() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = "", currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s1", localDirty = false
        )
        assertEquals(SyncDecision(SyncAction.UP_TO_DATE, SyncReason.UP_TO_DATE), d)
    }

    @Test
    fun decide_legacy_baseline_remote_changed_conflicts_instead_of_download() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = "", currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s2", localDirty = false
        )
        assertEquals(SyncDecision(SyncAction.CONFLICT, SyncReason.LEGACY_REMOTE_CHANGED), d)
    }

    @Test
    fun decide_legacy_baseline_only_local_changed_uploads() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = "", currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s1", localDirty = true
        )
        assertEquals(SyncDecision(SyncAction.UPLOAD, SyncReason.LOCAL_CHANGED), d)
    }

    @Test
    fun decide_legacy_baseline_both_changed_conflicts() {
        val d = WebDavSyncPolicy.decide(
            lastSyncAt = 100L, baselineTarget = "", currentTarget = targetA,
            lastRemoteSig = "s1", remoteExists = true, remoteSig = "s2", localDirty = true
        )
        assertEquals(SyncDecision(SyncAction.CONFLICT, SyncReason.BOTH_CHANGED), d)
    }

    // ---------------- decideAutoUpload ----------------

    @Test
    fun auto_upload_runs_when_baseline_valid_local_dirty_and_remote_unchanged() {
        assertEquals(
            AutoAction.UPLOAD,
            WebDavSyncPolicy.decideAutoUpload(
                lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
                localDirty = true, remoteExists = true, remoteSig = "s1", lastRemoteSig = "s1"
            )
        )
        // 云端还没有文件但基线有效（远端曾被删除）：允许自动补传
        assertEquals(
            AutoAction.UPLOAD,
            WebDavSyncPolicy.decideAutoUpload(
                lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
                localDirty = true, remoteExists = false, remoteSig = null, lastRemoteSig = "s1"
            )
        )
    }

    @Test
    fun auto_upload_skips_when_nothing_dirty() {
        assertEquals(
            AutoAction.SKIP_NOT_DIRTY,
            WebDavSyncPolicy.decideAutoUpload(
                lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
                localDirty = false, remoteExists = true, remoteSig = "s1", lastRemoteSig = "s1"
            )
        )
    }

    @Test
    fun auto_upload_skips_without_valid_baseline() {
        // 从未同步
        assertEquals(
            AutoAction.SKIP_NO_BASELINE,
            WebDavSyncPolicy.decideAutoUpload(
                lastSyncAt = 0L, baselineTarget = "", currentTarget = targetA,
                localDirty = true, remoteExists = false, remoteSig = null, lastRemoteSig = ""
            )
        )
        // 旧版本遗留基线（目标不明）
        assertEquals(
            AutoAction.SKIP_NO_BASELINE,
            WebDavSyncPolicy.decideAutoUpload(
                lastSyncAt = 100L, baselineTarget = "", currentTarget = targetA,
                localDirty = true, remoteExists = true, remoteSig = "s1", lastRemoteSig = "s1"
            )
        )
        // 换了同步目标
        assertEquals(
            AutoAction.SKIP_NO_BASELINE,
            WebDavSyncPolicy.decideAutoUpload(
                lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetB,
                localDirty = true, remoteExists = false, remoteSig = null, lastRemoteSig = ""
            )
        )
    }

    @Test
    fun auto_upload_skips_when_remote_changed_elsewhere() {
        assertEquals(
            AutoAction.SKIP_REMOTE_CHANGED,
            WebDavSyncPolicy.decideAutoUpload(
                lastSyncAt = 100L, baselineTarget = targetA, currentTarget = targetA,
                localDirty = true, remoteExists = true, remoteSig = "s2", lastRemoteSig = "s1"
            )
        )
    }

    // ---------------- 基线归属校验 / 文案 ----------------

    @Test
    fun shouldRecordBaseline_only_for_same_nonempty_target() {
        assertTrue(WebDavSyncPolicy.shouldRecordBaseline(targetA, targetA))
        assertFalse(WebDavSyncPolicy.shouldRecordBaseline(targetA, targetB))
        assertFalse(WebDavSyncPolicy.shouldRecordBaseline("", ""))
    }

    @Test
    fun conflict_messages_are_specific_per_reason() {
        val targetChanged = WebDavSyncPolicy.conflictMessage(SyncReason.TARGET_CHANGED)
        val never = WebDavSyncPolicy.conflictMessage(SyncReason.NEVER_SYNCED)
        val legacy = WebDavSyncPolicy.conflictMessage(SyncReason.LEGACY_REMOTE_CHANGED)
        assertEquals(3, setOf(targetChanged, never, legacy).size)
        assertTrue(targetChanged.contains("更换同步位置"))
        assertTrue(legacy.contains("无法确认"))
    }
}
