package com.yue.health.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PeriodRecordEntity::class,
        CycleSettingsEntity::class,
        BodyFieldEntity::class,
        BodyValueEntity::class,
        RefractionExamEntity::class,
        GlassesEntity::class,
        LabReportEntity::class,
        LabIndicatorEntity::class,
        IndicatorDictEntity::class,
        UnitConvEntity::class,
        MedicationEntity::class,
        MedicationBatchEntity::class,
        AllergyRecordEntity::class,
        MedicationLogEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class HealthDatabase : RoomDatabase() {
    abstract fun periodDao(): PeriodDao
    abstract fun bodyDao(): BodyDao
    abstract fun opticsDao(): OpticsDao
    abstract fun labDao(): LabDao
    abstract fun medDao(): MedDao
    abstract fun backupDao(): BackupDao

    companion object {
        /** 预设字段 id 固定为 ordinal + 1，与迁移 SQL 中的 fieldId 对应。 */
        private fun presetSeedSql(preset: BodyPreset): String = buildString {
            val id = preset.ordinal + 1
            append("INSERT OR IGNORE INTO body_field ")
            append("(id, presetKey, name, unit, minValue, maxValue, decimals, isPreset, sortOrder, createdAt) VALUES (")
            append("$id, '${preset.presetKey}', '${preset.label}', '${preset.unit}', ")
            append("${preset.min}, ${preset.max}, ${preset.decimals}, 1, ${preset.sortOrder}, 0)")
        }

        private val CREATE_BODY_FIELD_SQL = """
            CREATE TABLE IF NOT EXISTS `body_field` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `presetKey` TEXT,
                `name` TEXT NOT NULL,
                `unit` TEXT NOT NULL,
                `minValue` REAL,
                `maxValue` REAL,
                `decimals` INTEGER NOT NULL,
                `isPreset` INTEGER NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
        """.trimIndent()

        private val CREATE_BODY_VALUE_SQL = """
            CREATE TABLE IF NOT EXISTS `body_value` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `fieldId` INTEGER NOT NULL,
                `date` TEXT NOT NULL,
                `value` REAL NOT NULL,
                `note` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                FOREIGN KEY(`fieldId`) REFERENCES `body_field`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()

        private val CREATE_LAB_REPORT_SQL = """
            CREATE TABLE IF NOT EXISTS `t_lab_report` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `fileName` TEXT NOT NULL,
                `fileHash` TEXT NOT NULL,
                `pdfPath` TEXT NOT NULL,
                `importAt` INTEGER NOT NULL,
                `reportDate` TEXT NOT NULL,
                `orgName` TEXT NOT NULL,
                `note` TEXT NOT NULL,
                `pageCount` INTEGER NOT NULL,
                `parseStatus` TEXT NOT NULL
            )
        """.trimIndent()

        private val CREATE_LAB_INDICATOR_SQL = """
            CREATE TABLE IF NOT EXISTS `t_lab_indicator` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `reportId` INTEGER NOT NULL,
                `standardKey` TEXT,
                `rawName` TEXT NOT NULL,
                `value` REAL NOT NULL,
                `unit` TEXT NOT NULL,
                `refLow` REAL,
                `refHigh` REAL,
                `refText` TEXT,
                `abnormalFlag` INTEGER,
                `abnormalInferred` INTEGER NOT NULL,
                `category` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `sourcePage` INTEGER,
                `rawSnippet` TEXT,
                `confidence` REAL,
                `textValue` TEXT,
                `updatedAt` INTEGER NOT NULL,
                FOREIGN KEY(`reportId`) REFERENCES `t_lab_report`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()

        private val CREATE_INDICATOR_DICT_SQL = """
            CREATE TABLE IF NOT EXISTS `t_indicator_dict` (
                `code` TEXT NOT NULL PRIMARY KEY,
                `standardName` TEXT NOT NULL,
                `aliases` TEXT NOT NULL,
                `defaultUnit` TEXT NOT NULL,
                `category` TEXT NOT NULL
            )
        """.trimIndent()

        private val CREATE_UNIT_CONV_SQL = """
            CREATE TABLE IF NOT EXISTS `t_unit_conv` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `fromUnit` TEXT NOT NULL,
                `toUnit` TEXT NOT NULL,
                `factor` REAL NOT NULL,
                `scopeCode` TEXT NOT NULL
            )
        """.trimIndent()

        private val CREATE_MEDICATION_SQL = """
            CREATE TABLE IF NOT EXISTS `t_medication` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `genericName` TEXT NOT NULL,
                `usageDesc` TEXT NOT NULL,
                `dosage` TEXT NOT NULL,
                `dosageForm` TEXT NOT NULL,
                `note` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
        """.trimIndent()

        private val CREATE_MEDICATION_BATCH_SQL = """
            CREATE TABLE IF NOT EXISTS `t_medication_batch` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `medicationId` INTEGER NOT NULL,
                `quantity` REAL NOT NULL,
                `unit` TEXT NOT NULL,
                `expiryDate` TEXT NOT NULL,
                `purchaseDate` TEXT NOT NULL,
                `storageLocation` TEXT NOT NULL,
                `remindDaysBefore` INTEGER NOT NULL,
                `note` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                FOREIGN KEY(`medicationId`) REFERENCES `t_medication`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()

        private val CREATE_ALLERGY_SQL = """
            CREATE TABLE IF NOT EXISTS `t_allergy_record` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `type` TEXT NOT NULL,
                `allergen` TEXT NOT NULL,
                `reaction` TEXT NOT NULL,
                `severity` TEXT NOT NULL,
                `confirmedDate` TEXT NOT NULL,
                `note` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
        """.trimIndent()

        private val CREATE_MEDICATION_LOG_SQL = """
            CREATE TABLE IF NOT EXISTS `t_medication_log` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `medicationId` INTEGER NOT NULL,
                `batchId` INTEGER NOT NULL,
                `takenAt` INTEGER NOT NULL,
                `dose` TEXT NOT NULL,
                `note` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                FOREIGN KEY(`medicationId`) REFERENCES `t_medication`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent()

        /**
         * v7 → v8：药品字段调整（1.18.0）——删除商品名 brandName，新增用量 dosage（老数据为空串）。
         * 因 t_medication 被子表（批次 / 用药日志）外键级联引用，SQLite 删列需要重建父表；
         * 先暂存两张子表数据 → 重建药物表 → 删除旧子表与旧药物表 → 重建子表并回填 → 补回索引，
         * 避免 DROP 父表时把批次与用药日志一起级联删掉。已在本机 SQLite（外键开启）验证。
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `t_medication_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `genericName` TEXT NOT NULL,
                        `usageDesc` TEXT NOT NULL,
                        `dosage` TEXT NOT NULL,
                        `dosageForm` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO `t_medication_new`
                    (`id`, `name`, `genericName`, `usageDesc`, `dosage`, `dosageForm`, `note`, `createdAt`, `updatedAt`)
                    SELECT `id`, `name`, `genericName`, `usageDesc`, '', `dosageForm`, `note`, `createdAt`, `updatedAt`
                    FROM `t_medication`
                """.trimIndent())
                db.execSQL("CREATE TABLE `t_medication_batch_tmp` AS SELECT * FROM `t_medication_batch`")
                db.execSQL("CREATE TABLE `t_medication_log_tmp` AS SELECT * FROM `t_medication_log`")
                db.execSQL("DROP TABLE `t_medication_batch`")
                db.execSQL("DROP TABLE `t_medication_log`")
                db.execSQL("DROP TABLE `t_medication`")
                db.execSQL("ALTER TABLE `t_medication_new` RENAME TO `t_medication`")
                db.execSQL(CREATE_MEDICATION_BATCH_SQL)
                db.execSQL("INSERT INTO `t_medication_batch` SELECT * FROM `t_medication_batch_tmp`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_t_medication_batch_medicationId` ON `t_medication_batch` (`medicationId`)")
                db.execSQL(CREATE_MEDICATION_LOG_SQL)
                db.execSQL("INSERT INTO `t_medication_log` SELECT * FROM `t_medication_log_tmp`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_t_medication_log_medicationId_takenAt` ON `t_medication_log` (`medicationId`, `takenAt`)")
                db.execSQL("DROP TABLE `t_medication_batch_tmp`")
                db.execSQL("DROP TABLE `t_medication_log_tmp`")
            }
        }

        /**
         * v6 → v7：眼镜新增镜框尺寸列 frameParams（1.13.0），如 52□18-145；老数据为 NULL。
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `glasses` ADD COLUMN `frameParams` TEXT")
            }
        }

        /**
         * v5 → v6：药品与过敏模块（1.8.0），新增药物 / 批次 / 过敏 / 用药日志 4 张表（纯新增）。
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_MEDICATION_SQL)
                db.execSQL(CREATE_MEDICATION_BATCH_SQL)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_t_medication_batch_medicationId` ON `t_medication_batch` (`medicationId`)")
                db.execSQL(CREATE_ALLERGY_SQL)
                db.execSQL(CREATE_MEDICATION_LOG_SQL)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_t_medication_log_medicationId_takenAt` ON `t_medication_log` (`medicationId`, `takenAt`)")
            }
        }

        /**
         * v4 → v5：指标新增 textValue 列，承载「阴性/阳性」等定性结果（1.6.5）。
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `t_lab_indicator` ADD COLUMN `textValue` TEXT")
            }
        }

        /**
         * v3 → v4：体检报告模块（1.6.0），新增报告 / 指标 / 指标词典 / 单位换算 4 张表；
         * 词典与换算表由 LabDictionary 在首启时从 assets JSON seed。
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_LAB_REPORT_SQL)
                db.execSQL(CREATE_LAB_INDICATOR_SQL)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_t_lab_indicator_reportId` ON `t_lab_indicator` (`reportId`)")
                db.execSQL(CREATE_INDICATOR_DICT_SQL)
                db.execSQL(CREATE_UNIT_CONV_SQL)
            }
        }

        /**
         * v2 → v3：手环模块整体移除（1.5.0），删除 5 张手环缓存表；其余数据不受影响。
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `t_band_daily`")
                db.execSQL("DROP TABLE IF EXISTS `t_band_hr`")
                db.execSQL("DROP TABLE IF EXISTS `t_band_sleep`")
                db.execSQL("DROP TABLE IF EXISTS `t_band_workout`")
                db.execSQL("DROP TABLE IF EXISTS `t_sync_state`")
            }
        }

        /**
         * v1 → v2：身体模块从「每天一行固定 7 列」改为「字段表 + 每字段每天一个独立数值」。
         * 旧数据按字段拆到 body_value；同一天同一字段有多条时保留 id 最大（最新）的一条。
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_BODY_FIELD_SQL)
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_body_field_presetKey` ON `body_field` (`presetKey`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_body_field_name` ON `body_field` (`name`)")
                db.execSQL(CREATE_BODY_VALUE_SQL)
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_body_value_fieldId_date` ON `body_value` (`fieldId`, `date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_value_date` ON `body_value` (`date`)")

                BodyPreset.entries.forEach { db.execSQL(presetSeedSql(it)) }

                BodyPreset.entries.forEach { preset ->
                    val fieldId = preset.ordinal + 1
                    val column = preset.legacyColumn
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO body_value (fieldId, date, value, note, createdAt, updatedAt)
                        SELECT $fieldId, b.measuredAt, b.$column, b.note, b.createdAt, b.updatedAt
                        FROM body_measurement b
                        WHERE b.$column IS NOT NULL
                          AND b.id = (
                              SELECT MAX(b2.id) FROM body_measurement b2
                              WHERE b2.measuredAt = b.measuredAt AND b2.$column IS NOT NULL
                          )
                        """.trimIndent()
                    )
                }
                db.execSQL("DROP TABLE IF EXISTS `body_measurement`")
            }
        }

        private val seedCallback = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                BodyPreset.entries.forEach { db.execSQL(presetSeedSql(it)) }
            }
        }

        @Volatile
        private var instance: HealthDatabase? = null

        fun get(context: Context): HealthDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    HealthDatabase::class.java,
                    "health.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                    .addCallback(seedCallback)
                    .build()
                    .also { instance = it }
            }
    }
}
