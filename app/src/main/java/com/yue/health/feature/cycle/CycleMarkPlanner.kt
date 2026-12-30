package com.yue.health.feature.cycle

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 选中日期后「标记开始 / 标记结束」按钮的决策（方案 §2.3 状态表）。
 * 纯函数，不读写数据库，便于单测与 UI 直接展示提示文案。
 */
sealed interface MarkDecision {
    val actionLabel: String

    /** 按钮上方的说明；Blocked 时 hint 为 null，原因看 reason。 */
    val hint: String?

    /** 新建一次经期；endDate 为 null 表示进行中。 */
    data class Start(
        val endDate: LocalDate?,
        val backfill: Boolean,
        override val hint: String?
    ) : MarkDecision {
        override val actionLabel: String = "标记开始"
    }

    /** 把某条记录的结束日设为所选日期。 */
    data class End(
        val recordId: Long,
        val startDate: LocalDate,
        val newEnd: LocalDate,
        override val hint: String?
    ) : MarkDecision {
        override val actionLabel: String = "标记结束"
    }

    /** 取消标记：删除该条记录（仅进行中的经期在选中开始日时提供）。 */
    data class Cancel(
        val recordId: Long,
        val startDate: LocalDate,
        override val hint: String?
    ) : MarkDecision {
        override val actionLabel: String = "取消标记"
    }

    /** 不可操作：按钮置灰并给出原因。 */
    data class Blocked(
        override val actionLabel: String,
        val reason: String
    ) : MarkDecision {
        override val hint: String? = null
    }
}

object CycleMarkPlanner {

    fun decide(
        records: List<PeriodRecord>,
        selected: LocalDate,
        today: LocalDate,
        periodLength: Int
    ): MarkDecision {
        val sorted = records.sortedBy { it.startDate }

        if (sorted.isEmpty()) {
            return if (selected > today) {
                MarkDecision.Blocked("标记开始", "不能标记未来的日期")
            } else {
                MarkDecision.Start(endDate = null, backfill = false, hint = null)
            }
        }

        // 有进行中记录（最新一条 endDate 为空）
        val ongoing = sorted.last().takeIf { it.endDate == null }
        if (ongoing != null) {
            if (selected < ongoing.startDate) {
                return MarkDecision.Blocked(
                    "标记结束",
                    "进行中的经期从 ${ongoing.startDate.fmtMd()} 开始，请选择之后的日期"
                )
            }
            if (selected > today) {
                return MarkDecision.Blocked("标记结束", "不能标记未来的日期")
            }
            if (selected == ongoing.startDate) {
                return MarkDecision.Cancel(
                    recordId = ongoing.id,
                    startDate = ongoing.startDate,
                    hint = "将取消 ${ongoing.startDate.fmtMd()} 开始的经期标记"
                )
            }
            return MarkDecision.End(
                ongoing.id,
                ongoing.startDate,
                selected,
                "将把进行中的经期结束日设为 ${selected.fmtMd()}"
            )
        }

        // 无进行中记录：所选日期落在某条已结束记录的「可调整结束日」区间内 → 修改该记录的结束日。
        // 区间 = [开始日, min(开始日+14天, 下一条开始日−1天)]：补录后想按实际时长把结束日往后延，
        // 只要仍与上一条开始日间隔不足 15 天（不能另起一次经期），就当作调整这一条的结束日。
        val containing = sorted.firstOrNull { rec ->
            val nextStart = sorted.firstOrNull { it.startDate > rec.startDate }?.startDate
            val adjustableEnd = minOf(
                rec.startDate.plusDays((CyclePredictor.MIN_RECORD_GAP - 1).toLong()),
                nextStart?.minusDays(1) ?: LocalDate.MAX
            )
            !selected.isBefore(rec.startDate) && !selected.isAfter(adjustableEnd)
        }
        if (containing != null) {
            val currentEnd = containing.endDate ?: containing.startDate
            if (selected == currentEnd) {
                return MarkDecision.Blocked("标记结束", "该次经期的结束日已是 ${currentEnd.fmtMd()}")
            }
            return MarkDecision.End(
                recordId = containing.id,
                startDate = containing.startDate,
                newEnd = selected,
                hint = "将把 ${containing.startDate.fmtMd()} 的经期结束日改为 ${selected.fmtMd()}"
            )
        }

        if (selected > today) {
            return MarkDecision.Blocked("标记开始", "不能标记未来的日期")
        }

        // 新建：与相邻记录的开始日间隔不得小于 15 天（R2）
        val prev = sorted.lastOrNull { it.startDate < selected }
        val next = sorted.firstOrNull { it.startDate > selected }
        if (prev != null) {
            val gap = ChronoUnit.DAYS.between(prev.startDate, selected)
            if (gap < CyclePredictor.MIN_RECORD_GAP) {
                return MarkDecision.Blocked(
                    "标记开始",
                    "与上一次经期开始日（${prev.startDate.fmtMd()}）间隔不足 15 天"
                )
            }
        }
        if (next != null) {
            val gap = ChronoUnit.DAYS.between(selected, next.startDate)
            if (gap < CyclePredictor.MIN_RECORD_GAP) {
                return MarkDecision.Blocked(
                    "标记开始",
                    "与下一次经期开始日（${next.startDate.fmtMd()}）间隔不足 15 天"
                )
            }
            // 历史补录：结束日自动取 min(D + P − 1, 下一条开始 − 1)
            val end = minOf(selected.plusDays((periodLength - 1).toLong()), next.startDate.minusDays(1))
            return MarkDecision.Start(
                endDate = end,
                backfill = true,
                hint = "将补录 ${selected.fmtMd()} ~ ${end.fmtMd()}"
            )
        }

        // 晚于最近一条记录（已结束）→ 新建进行中记录
        return MarkDecision.Start(endDate = null, backfill = false, hint = null)
    }
}

/** 记录编辑页（手动改开始 / 结束日期）的校验，纯函数。返回 null 表示通过。 */
object CycleRules {

    fun validateRecord(
        records: List<PeriodRecord>,
        editingId: Long?,
        start: LocalDate,
        end: LocalDate?,
        today: LocalDate
    ): String? {
        if (start > today) return "开始日期不能晚于今天"
        if (end != null) {
            if (end < start) return "结束日期不能早于开始日期"
            if (end > today) return "结束日期不能晚于今天"
        }
        val others = records.filter { it.id != editingId }.sortedBy { it.startDate }
        for (other in others) {
            if (other.startDate == start) {
                return "与已有记录（${other.startDate.fmtMd()} 开始）重复"
            }
            if (other.startDate < start) {
                val otherEnd = other.endDate
                if (otherEnd == null) {
                    return "已有从 ${other.startDate.fmtMd()} 开始的进行中经期，请先结束它"
                }
                if (!otherEnd.isBefore(start)) {
                    return "与已有记录（${other.startDate.fmtMd()} ~ ${otherEnd.fmtMd()}）重叠"
                }
                val gap = ChronoUnit.DAYS.between(other.startDate, start)
                if (gap < CyclePredictor.MIN_RECORD_GAP) {
                    return "与上一次经期开始日（${other.startDate.fmtMd()}）间隔不足 15 天"
                }
            } else {
                val gap = ChronoUnit.DAYS.between(start, other.startDate)
                if (gap < CyclePredictor.MIN_RECORD_GAP) {
                    return "与下一次经期开始日（${other.startDate.fmtMd()}）间隔不足 15 天"
                }
                if (end == null) {
                    return "进行中的经期必须是最新一条，请先填写结束日期"
                }
                if (!end.isBefore(other.startDate)) {
                    return "结束日期不能晚于下一次经期开始日（${other.startDate.fmtMd()}）"
                }
            }
        }
        return null
    }
}
