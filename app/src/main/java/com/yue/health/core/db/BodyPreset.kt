package com.yue.health.core.db

/**
 * 模块二 7 项预设身体指标（方案 §3.1）。
 * 预设字段在数据库初始化 / 升级时写入 `body_field`（id = ordinal + 1），
 * 用户自建字段以 presetKey = null 追加在同一张表里。
 */
enum class BodyPreset(
    val presetKey: String,
    val label: String,
    val unit: String,
    val min: Double,
    val max: Double,
    val decimals: Int = 1,
    val sortOrder: Int
) {
    HEIGHT("HEIGHT", "身高", "cm", 80.0, 250.0, 1, 0),
    WEIGHT("WEIGHT", "体重", "kg", 20.0, 300.0, 1, 1),
    BUST("BUST", "胸围", "cm", 20.0, 200.0, 1, 2),
    WAIST("WAIST", "腰围", "cm", 20.0, 200.0, 1, 3),
    HIP("HIP", "臀围", "cm", 20.0, 200.0, 1, 4),
    THIGH("THIGH", "大腿围", "cm", 20.0, 200.0, 1, 5),
    CALF("CALF", "小腿围", "cm", 10.0, 100.0, 1, 6);

    /** 旧版 `body_measurement` 表中对应的列名（仅迁移用）。 */
    val legacyColumn: String
        get() = when (this) {
            HEIGHT -> "heightCm"
            WEIGHT -> "weightKg"
            BUST -> "bustCm"
            WAIST -> "waistCm"
            HIP -> "hipCm"
            THIGH -> "thighCm"
            CALF -> "calfCm"
        }
}
