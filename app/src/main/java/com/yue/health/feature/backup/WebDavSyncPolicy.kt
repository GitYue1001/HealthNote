package com.yue.health.feature.backup

/** 一次同步决策的动作（纯函数结果，界面与同步控制器共用）。 */
enum class SyncAction { UPLOAD, DOWNLOAD, UP_TO_DATE, CONFLICT }

/** 决策原因：冲突文案与单测断言用。 */
enum class SyncReason {
    NEVER_SYNCED,
    TARGET_CHANGED,
    LEGACY_REMOTE_CHANGED,
    BOTH_CHANGED,
    REMOTE_REMOVED,
    LOCAL_CHANGED,
    REMOTE_CHANGED,
    UP_TO_DATE
}

data class SyncDecision(val action: SyncAction, val reason: SyncReason)

/** 自动上传闸门结果。 */
enum class AutoAction { UPLOAD, SKIP_NOT_DIRTY, SKIP_NO_BASELINE, SKIP_REMOTE_CHANGED }

/**
 * WebDAV 同步决策（v1.17.2，纯函数可单测）：
 * - 同步基线（上次同步时间 + 远端签名）必须与「同步目标」（地址 / 目录 / 用户名）绑定，
 *   换服务器或换远程目录后旧基线作废，不再按旧基线直接下载覆盖本机；
 * - 没有有效基线且云端已有备份时一律交由用户选择，不自动上传也不自动下载；
 * - 自动上传只在本机有改动、基线有效且云端没有更新变化时进行。
 */
object WebDavSyncPolicy {
    /** 同步目标标识：地址归一化（scheme / host 小写、去尾斜杠）+ 目录（去首尾斜杠）+ 用户名。 */
    fun targetKey(url: String, dir: String, user: String): String =
        "${normalizeUrl(url)}|${dir.trim().trim('/')}|${user.trim()}"

    /** 地址归一化：scheme 与 host 小写、去掉末尾斜杠；路径保持原大小写。 */
    fun normalizeUrl(url: String): String {
        val raw = url.trim().trimEnd('/')
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return raw
        val scheme = raw.substring(0, schemeEnd).lowercase()
        val rest = raw.substring(schemeEnd + 3)
        val slash = rest.indexOf('/')
        val authority = (if (slash < 0) rest else rest.substring(0, slash)).lowercase()
        val path = if (slash < 0) "" else rest.substring(slash).trimEnd('/')
        return "$scheme://$authority$path"
    }

    /** 只取 host（含端口，小写），用于判断更换服务器时是否需要丢弃旧密码。 */
    fun normalizeHost(url: String): String {
        val raw = url.trim()
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd < 0) return raw.lowercase()
        val rest = raw.substring(schemeEnd + 3)
        val slash = rest.indexOf('/')
        return (if (slash < 0) rest else rest.substring(0, slash)).lowercase()
    }

    /**
     * 立即同步决策。
     * @param lastSyncAt 上次成功同步时间（0 表示从未同步）
     * @param baselineTarget 基线所属的同步目标（空串表示旧版本升级留下的"归属不明"基线）
     * @param currentTarget 当前配置的同步目标
     * @param lastRemoteSig 上次同步时记录的远端签名
     * @param remoteExists 远端是否存在备份文件
     * @param remoteSig 本次查到的远端签名（不存在时为 null）
     * @param localDirty 上次同步之后本机是否有改动
     */
    fun decide(
        lastSyncAt: Long,
        baselineTarget: String,
        currentTarget: String,
        lastRemoteSig: String,
        remoteExists: Boolean,
        remoteSig: String?,
        localDirty: Boolean
    ): SyncDecision {
        val targetChanged = baselineTarget.isNotEmpty() && baselineTarget != currentTarget
        if (lastSyncAt <= 0L || targetChanged) {
            val reason = if (targetChanged) SyncReason.TARGET_CHANGED else SyncReason.NEVER_SYNCED
            return if (remoteExists) SyncDecision(SyncAction.CONFLICT, reason)
            else SyncDecision(SyncAction.UPLOAD, reason)
        }
        if (!remoteExists) return SyncDecision(SyncAction.UPLOAD, SyncReason.REMOTE_REMOVED)
        val remoteDirty = remoteSig != lastRemoteSig
        val legacy = baselineTarget.isEmpty()
        return when {
            // 旧版本基数：不知道基线属于哪个服务器，云端变了就不自动下载，避免换服务器后静默覆盖本机
            legacy && remoteDirty && localDirty -> SyncDecision(SyncAction.CONFLICT, SyncReason.BOTH_CHANGED)
            legacy && remoteDirty -> SyncDecision(SyncAction.CONFLICT, SyncReason.LEGACY_REMOTE_CHANGED)
            legacy && localDirty -> SyncDecision(SyncAction.UPLOAD, SyncReason.LOCAL_CHANGED)
            legacy -> SyncDecision(SyncAction.UP_TO_DATE, SyncReason.UP_TO_DATE)
            remoteDirty && localDirty -> SyncDecision(SyncAction.CONFLICT, SyncReason.BOTH_CHANGED)
            localDirty -> SyncDecision(SyncAction.UPLOAD, SyncReason.LOCAL_CHANGED)
            remoteDirty -> SyncDecision(SyncAction.DOWNLOAD, SyncReason.REMOTE_CHANGED)
            else -> SyncDecision(SyncAction.UP_TO_DATE, SyncReason.UP_TO_DATE)
        }
    }

    /** 自动上传闸门：只有基线有效且指向当前目标、本机有改动、云端未出现新变化时才允许上传。 */
    fun decideAutoUpload(
        lastSyncAt: Long,
        baselineTarget: String,
        currentTarget: String,
        localDirty: Boolean,
        remoteExists: Boolean,
        remoteSig: String?,
        lastRemoteSig: String
    ): AutoAction {
        if (lastSyncAt <= 0L || baselineTarget.isEmpty() || baselineTarget != currentTarget) {
            return AutoAction.SKIP_NO_BASELINE
        }
        if (!localDirty) return AutoAction.SKIP_NOT_DIRTY
        if (remoteExists && remoteSig != lastRemoteSig) return AutoAction.SKIP_REMOTE_CHANGED
        return AutoAction.UPLOAD
    }

    /** 同步结果写回基线前校验目标未变（避免把旧目标的同步结果记到新配置上）。 */
    fun shouldRecordBaseline(operationTarget: String, currentTarget: String): Boolean =
        operationTarget.isNotEmpty() && operationTarget == currentTarget

    /** 冲突弹窗正文。 */
    fun conflictMessage(reason: SyncReason): String = when (reason) {
        SyncReason.NEVER_SYNCED -> "本机尚未与云端同步过，且云端已有备份。请选择保留哪一边。"
        SyncReason.TARGET_CHANGED -> "已更换同步位置，新位置云端已有备份。请选择保留哪一边。"
        SyncReason.LEGACY_REMOTE_CHANGED -> "云端备份有变化，但上次同步的位置无法确认。为安全起见请选择保留哪一边。"
        SyncReason.BOTH_CHANGED -> "本机和云端都有新变化，请选择保留哪一边。"
        else -> "本机和云端不一致，请选择保留哪一边。"
    }
}
