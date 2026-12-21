package com.yue.health.feature.optics

import android.content.Context
import androidx.room.withTransaction
import com.yue.health.HealthApp
import com.yue.health.core.db.GlassesEntity
import com.yue.health.core.db.RefractionExamEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** 验光记录与眼镜信息仓库；同一时刻最多只有一副眼镜 isCurrent = true。 */
class OpticsRepository(context: Context) {
    private val app = context.applicationContext as HealthApp
    private val db = app.database
    private val dao = db.opticsDao()

    fun observeExams(): Flow<List<RefractionExam>> =
        dao.observeExams().map { list -> list.map { it.toDomain() } }

    fun observeGlasses(): Flow<List<Glasses>> =
        dao.observeGlasses().map { list -> list.map { it.toDomain() } }

    /** 新增（id 为 null）或更新验光记录，返回记录 id。 */
    suspend fun saveExam(id: Long?, draft: ExamDraft): Long {
        val now = System.currentTimeMillis()
        if (id == null) {
            return dao.insertExam(
                RefractionExamEntity(
                    examDate = draft.examDate.toString(),
                    leftSph = draft.left.sph,
                    rightSph = draft.right.sph,
                    leftCyl = draft.left.cyl,
                    rightCyl = draft.right.cyl,
                    leftAxis = draft.left.axis,
                    rightAxis = draft.right.axis,
                    pd = draft.pd,
                    leftPd = draft.leftPd,
                    rightPd = draft.rightPd,
                    optometrist = draft.optometrist,
                    org = draft.org,
                    note = draft.note,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        val old = dao.getExamById(id) ?: return 0L
        dao.updateExam(
            old.copy(
                examDate = draft.examDate.toString(),
                leftSph = draft.left.sph,
                rightSph = draft.right.sph,
                leftCyl = draft.left.cyl,
                rightCyl = draft.right.cyl,
                leftAxis = draft.left.axis,
                rightAxis = draft.right.axis,
                pd = draft.pd,
                leftPd = draft.leftPd,
                rightPd = draft.rightPd,
                optometrist = draft.optometrist,
                org = draft.org,
                note = draft.note,
                updatedAt = now
            )
        )
        return id
    }

    /** 删除验光记录；来源为该记录的眼镜保留，sourceExamId 置空。 */
    suspend fun deleteExam(id: Long) {
        db.withTransaction {
            dao.clearExamSource(id)
            dao.deleteExamById(id)
        }
    }

    /** 新增（id 为 null）或更新眼镜；isCurrent = true 时同事务清除其他眼镜的当前标记。返回 id。 */
    suspend fun saveGlasses(id: Long?, draft: GlassesDraft): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        if (draft.isCurrent) dao.clearCurrent()
        if (id == null) {
            return@withTransaction dao.insertGlasses(
                GlassesEntity(
                    name = draft.name,
                    purchaseDate = draft.purchaseDate?.toString(),
                    isCurrent = draft.isCurrent,
                    leftSph = draft.left.sph,
                    rightSph = draft.right.sph,
                    leftCyl = draft.left.cyl,
                    rightCyl = draft.right.cyl,
                    leftAxis = draft.left.axis,
                    rightAxis = draft.right.axis,
                    pd = draft.pd,
                    leftPd = draft.leftPd,
                    rightPd = draft.rightPd,
                    refractiveIndex = draft.refractiveIndex,
                    weightG = draft.weightG,
                    frameMaterial = draft.frameMaterial,
                    frameNote = draft.frameNote,
                    frameParams = draft.frameParams,
                    sourceExamId = draft.sourceExamId,
                    note = draft.note,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        val old = dao.getGlassesById(id)
            ?: return@withTransaction 0L
        dao.updateGlasses(
            old.copy(
                name = draft.name,
                purchaseDate = draft.purchaseDate?.toString(),
                isCurrent = draft.isCurrent,
                leftSph = draft.left.sph,
                rightSph = draft.right.sph,
                leftCyl = draft.left.cyl,
                rightCyl = draft.right.cyl,
                leftAxis = draft.left.axis,
                rightAxis = draft.right.axis,
                pd = draft.pd,
                leftPd = draft.leftPd,
                rightPd = draft.rightPd,
                refractiveIndex = draft.refractiveIndex,
                weightG = draft.weightG,
                frameMaterial = draft.frameMaterial,
                frameNote = draft.frameNote,
                frameParams = draft.frameParams,
                sourceExamId = draft.sourceExamId,
                note = draft.note,
                updatedAt = now
            )
        )
        id
    }

    /** 设为当前佩戴：同事务清除旧的当前标记。 */
    suspend fun setCurrent(id: Long) {
        db.withTransaction {
            dao.clearCurrent()
            dao.setCurrent(id, System.currentTimeMillis())
        }
    }

    suspend fun deleteGlasses(id: Long) {
        dao.deleteGlassesById(id)
    }
}

private fun RefractionExamEntity.toDomain(): RefractionExam = RefractionExam(
    id = id,
    examDate = LocalDate.parse(examDate),
    left = EyeRx(leftSph, leftCyl, leftAxis),
    right = EyeRx(rightSph, rightCyl, rightAxis),
    pd = pd,
    leftPd = leftPd,
    rightPd = rightPd,
    optometrist = optometrist,
    org = org,
    note = note
)

private fun GlassesEntity.toDomain(): Glasses = Glasses(
    id = id,
    name = name,
    purchaseDate = purchaseDate?.let { LocalDate.parse(it) },
    isCurrent = isCurrent,
    left = EyeRx(leftSph, leftCyl, leftAxis),
    right = EyeRx(rightSph, rightCyl, rightAxis),
    pd = pd,
    leftPd = leftPd,
    rightPd = rightPd,
    refractiveIndex = refractiveIndex,
    weightG = weightG,
    frameMaterial = frameMaterial,
    frameNote = frameNote,
    frameParams = frameParams,
    sourceExamId = sourceExamId,
    note = note
)
