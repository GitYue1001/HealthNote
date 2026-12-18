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
        GlassesEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class HealthDatabase : RoomDatabase() {
    abstract fun periodDao(): PeriodDao
    abstract fun bodyDao(): BodyDao
    abstract fun opticsDao(): OpticsDao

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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .addCallback(seedCallback)
                    .build()
                    .also { instance = it }
            }
    }
}
