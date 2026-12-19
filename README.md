# 健康手记（HealthNote）

纯本地、无账号、无网络权限的个人健康记录 App。需求与设计以 [`docs/健康管理App-需求与实现方案.md`](docs/健康管理App-需求与实现方案.md) 为准；交付与协作约定以 [`docs/CONVENTIONS.md`](docs/CONVENTIONS.md) 为准，版本记录见 [`CHANGELOG.md`](CHANGELOG.md)。

- 包名：`com.yue.health`　应用名：健康手记　当前版本：1.6.0（versionCode 8）
- 技术栈：Kotlin 2.4.21 / Jetpack Compose Material 3 / Navigation Compose / Room 2.8.5（KSP）/ DataStore Preferences
- AGP 9.5.3 + Gradle 9.9.3，minSdk 26 / targetSdk 37 / compileSdk 37.1
- Manifest 不申请 `INTERNET` 权限：所有数据只在本机

## 构建

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
export ANDROID_HOME="C:/Users/Yue/AppData/Local/Android/Sdk"
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest
```

APK 按版本号自动命名（版本号唯一来源 `app/build.gradle.kts` 的 `appVersionName`）：
- 实机测试 / 分发：`app/build/outputs/apk/release/HealthNote-<versionName>-android.apk`（当前 `HealthNote-1.6.0-android.apk`；R8 混淆 + 资源压缩，约 8.0MB（含 PDFBox 文本提取）；用本机 `~/.android/debug.keystore` 签名，可直接覆盖安装 debug 包且保留数据）。
- 开发调试：`app/build/outputs/apk/debug/HealthNote-<versionName>-android-debug.apk`（约 22MB，未混淆、含 Compose 调试工具，仅用于模拟器/开发）。

每次交付 `versionCode` +1，`versionName` 按 SemVer 递增并同步 `CHANGELOG.md`；当前 147 条 JVM 单测基线只增不减。完整流程见 [`docs/CONVENTIONS.md`](docs/CONVENTIONS.md)。

## 交付与协作约定（摘要）

完整内容见 [`docs/CONVENTIONS.md`](docs/CONVENTIONS.md)：

- **四步闭环**：先出方案 + 最终效果 → 确认后改代码 → 改完构建/单测/模拟器验证并交 APK，不主动提交 → 用户说「提交」才 commit、说「推送」才 push。
- **每次改动提供 release APK**（无改动给最新版）；APK 带版本号命名。
- **单测只增不减**（基线 147 条），纯函数改动必须补 JVM 单测。
- **模拟器写数据前备份、验后还原**（`db-backups/`，md5 核对），不清除测试数据；adb 固定 `-s emulator-5554`；截图用 `screencap + pull`。
- **一个需求一个提交**，提交前跑通 `:app:testDebugUnitTest :app:assembleRelease`，提交信息中文。
- **文档同批同步**：README、方案文档（`docs/` 与上级目录两份）、`preview/`、`CHANGELOG.md`、开发日志。

## 目录

```
app/src/main/java/com/yue/health/
  HealthApp.kt                  Application：Room 数据库 + SettingsStore
  MainActivity.kt               入口（edge-to-edge）
  AppRoot.kt                    4 Tab 底栏（身体/经期/眼镜/体检）+ NavHost + 设置路由
  core/design/                  Color / Type / Theme / Components（卡片、墨色胶囊按钮）/ Inputs（时间选择、chip、步进器）/
                                CalendarDatePicker（自绘月历弹窗，左右滑动 / 箭头 / 邻月日期切月，点月份进 MonthPicker）/ MonthPicker（全屏月份选择页，年份不设下限、可一直向上翻）
  core/db/                      Room 实体、DAO、HealthDatabase（v4，含 v1→v2 身体字段化、v2→v3 手环表删除、v3→v4 体检报告表迁移）
  core/data/                    SettingsStore（DataStore：stepGoal、reminderFiredFor）
  feature/cycle/                经期模块（M1 已完成）：
    CyclePredictor.kt           CAL-1 纯函数（常量 LUTEAL_DAYS / FERTILE_BEFORE / FERTILE_AFTER / RECENT_CYCLES …）
    CycleMarkPlanner.kt         选中日期 → 标记开始 / 标记结束 / 置灰原因；CycleRules 记录校验
    ReminderTimeResolver.kt     提醒预约纯函数 + 通知文案
    ReminderScheduler.kt        AlarmManager 重排、通知渠道、ReminderReceiver、ReminderBootReceiver
    CycleRepository.kt / CycleViewModel.kt
    CycleScreen.kt / CalendarUi.kt / FirstRunSheet.kt / CycleRecordListScreen.kt /
    CycleRecordEditSheet.kt / CycleSettingsScreen.kt
  feature/body/                 身体模块（M2 已完成，字段化 + 自定义字段）：
    BodyModels.kt               BodyField / BodyValue、预设 + 自定义字段查询、BMI / 腰臀比、趋势筛选、输入与字段校验
    BodyChart.kt                Canvas 折线图（可点选数据点）+ 虚线描边
    BodyRepository.kt / BodyViewModel.kt   按天 diff 保存（只增删改涉及字段）、单字段删除、自定义字段增删、字段排序（reorderFields 写 sortOrder）
    BodyScreen.kt               主页：BMI / 腰臀比概览、近 30 天迷你折线、2 列字段卡（含自定义字段、未录入虚线卡）、长按拖动排序（悬浮跟手 / 拖动中实时换位 + 位移让位动画 / 落位动画 / 边缘自动滚动）、管理字段入口
    BodyRecordEditSheet.kt      按天记录弹层：日期（自绘月历弹窗）、全部字段输入、备注；清空字段只删该字段当天数据
    BodyTrendScreen.kt          趋势页：字段 / 范围 chips、折线、历史列表（按字段独立删除）
    BodyFieldManageScreen.kt    字段管理：预设只读、自定义字段新增 / 删除（级联历史数据）
  feature/optics/               验光与眼镜模块（M3 已完成）：
    OpticsModels.kt             EyeRx / RefractionExam / Glasses、球镜（绝对值输入 + 远视勾选决定正负）/柱镜（绝对值输入，一律按负柱镜保存，轴位不转置）/轴位/瞳距/重量（2 位小数）/折射率校验、格式化、步进函数
    OpticsRepository.kt / OpticsViewModel.kt   验光与眼镜增删改查；同事务保证仅一副当前佩戴；删验光记录时眼镜保留并置空来源
    OpticsComponents.kt         OpticsTopBar、StepField（± 步进 + 手输）、PlainField、EyeRxCard、RefractiveIndexPicker
    OpticsScreen.kt             眼镜主页：顶部墨色当前佩戴大卡（标题固定配镜日期、卡片内不重复日期）与白色同尺寸最近验光大卡（显示最新验光）、底部新增眼镜/新增验光（直接进验光编辑）/验光记录/眼镜记录入口（主页不再内联「全部眼镜」）
    GlassesEditScreen.kt        眼镜编辑：无名称输入（标题固定为配镜日期）、从验光记录带入（只回填度数/瞳距）、左右眼各带远视勾选（默认近视）、折射率预设+其他、重量（2 位小数）、镜架信息、设为当前开关
    GlassesListScreen.kt        眼镜记录页：全部眼镜列表（标题为配镜日期）、新增、设为当前、删除二次确认
    ExamListScreen.kt           验光记录列表：日期倒序、左右眼明细、瞳距/机构、编辑、删除（二次确认）
    ExamEditScreen.kt           验光编辑：日期（不晚于今天）、左右眼三组数值（球镜填绝对值、左右眼各带远视勾选，默认近视）、双眼/单眼瞳距、机构/验光师/备注；新增保存后询问是否据此新建眼镜
  feature/lab/                  体检报告 PDF 模块（M5 已完成核心链路，OCR 待后续）：
    LabModels.kt                领域模型 + 纯函数：文本型/扫描型判定、行级解析（名称/数值/单位/参考范围/↑↓H L，已按真实报告校准：双横线范围、单位在后布局、名称内嵌数字、定性「-」行、区段跨页过滤）、报告日期自动提取、词典归一、单位换算（按分析物 scope）、异常推断、数值格式化、比较矩阵
    PdfVault.kt                 AndroidKeyStore AES-256-GCM 文件加密存储 + SHA-256 查重；解密仅到 cacheDir 临时文件
    PdfTextExtractor.kt         PDFBox-Android 按页提取文本（App.onCreate 初始化资源加载器）
    LabRepository.kt            导入（SAF→查重→加密→提取→解析→待确认落库）、指标编辑/确认/删除、手动添加、词典 seed（assets JSON）、比较矩阵构建
    LabViewModel.kt             体检 Tab / 详情 / 比较 共用 ViewModel
    PdfViewer.kt                系统 PdfRenderer：按需渲染当前页 ±1、双指缩放、HorizontalPager 翻页、页码跳转、外部跳页请求
    LabScreen.kt                体检主页：报告卡片列表（机构/日期/页数/解析状态）、导入（SAF + 报告信息弹窗）、删除二次确认
    ReportDetailScreen.kt       报告详情：上半 PDF 查看器 + 下半待确认指标对照列表（编辑弹层 / 手动添加 / 看原文跳页 / 全部确认）
    CompareScreen.kt            比较页：勾选 2~3 份报告 → 指标 × 报告日期矩阵（未检测灰显、异常高亮、换算说明、跳原文）、固定免责声明
    assets/indicator_dict.json  指标词典与单位换算种子（85+ 指标，12 条换算规则）
  feature/settings/             设置页（注：Inputs 等共享组件在 core/design）
```

## 经期提醒说明

- 使用 `AlarmManager.setAndAllowWhileIdle`（非精确闹钟，不申请精确闹钟权限，最坏延迟可达数十分钟）。
- 通知渠道 `period_reminder`（「经期提醒」）；Android 13+ 在开启开关时申请 `POST_NOTIFICATIONS`。
- 记录 / 设置变更、闹钟触发后、开机 / 应用更新后统一调用 `ReminderScheduler.reschedule`。
- `reminderFiredFor` 存 DataStore，同一预测经期首日只提醒一次；点击通知打开经期 Tab。

## 里程碑

| 阶段 | 状态 |
|---|---|
| M0 工程骨架、Room、导航、设置页 | ✅ 可运行空壳（4 Tab + 设置页，浅/深色主题） |
| M1 周期模块 + CAL-1 单测 + 经期提醒 | ✅ 经期页（月历左右滑动切月 / 首尾邻月日期补位 / 全屏月份选择页 / 标记开始结束 / 首次引导 / 历史）、记录编辑、周期与提醒设置、经期提醒（AlarmManager + 通知）；52 个 JVM 单测 |
| M2 身体模块 | ✅ 身体主页（BMI / 腰臀比、近 30 天迷你折线、字段卡含自定义字段）、按天记录编辑（自绘月历弹窗可左右滑动切月 + 字段级校验）、趋势页（字段 / 范围切换、可点选折线、按字段独立删除）、字段管理（自定义字段增删）；首页字段卡长按拖动排序；Room v2 含 v1→v2 迁移；14 个 JVM 单测（身体模块）；累计 66 个 |
| M3 验光与眼镜模块 | ✅ 眼镜主页（当前佩戴主卡 / 未设为当前降级标注 / 全部眼镜列表 / 设为当前 / 删除二次确认 / 底部验光与眼镜记录入口）、眼镜编辑（验光记录带入、步进 + 手输、折射率预设/其他、重量、镜架信息、当前开关）、验光记录列表与编辑（日期限制、左右眼三组数值、双眼/单眼瞳距、机构/验光师/备注、保存后一键生成眼镜草稿）、眼镜记录页；1.1.0 起球镜按绝对值输入、左右眼各带「远视」勾选（默认近视）、重量保留 2 位小数；1.2.0 起眼镜卡片标题直接显示配镜日期且不重复、白色同尺寸最近验光大卡、底部新增眼镜记录入口；1.3.0 起眼镜主页移除「全部眼镜」区块，全部眼镜统一在眼镜记录页查看；1.4.0 起柱镜只填绝对值、一律按负柱镜保存且轴位原样保留（不再做正柱镜转置）；25 个 JVM 单测（模块）；累计 91 个 |
| M4 手环集成 | ❌ 已于 1.5.0 整体移除（链路体验成本偏高、小米专有指标拿不到），底栏回 3 Tab，方案存档见文档 §5；后续规划：体检报告 PDF 模块（v1.6.0）、药品与过敏模块（v1.7.0） |
| M5 体检报告 PDF 模块 | ✅ 1.6.0：导入（SAF + Keystore AES-GCM 加密 + SHA-256 查重）、内置 PdfRenderer 查看（缩放/翻页/跳页）、PDFBox 文本提取 + 行级规则解析（待确认）、词典归一 + 按分析物单位换算、指标编辑/手动添加、2~3 份比较矩阵 + 免责声明；56 个 JVM 单测（模块，含真实报告格式回归）；累计 147 个。扫描件 OCR（ML Kit 中文）为后续独立版本 |
| M6 药品与过敏模块 | 待开始（药物/批次分离 + WorkManager 有效期提醒 + 过敏记录 + 可选用药日志） |
| M7 打磨 + 导出备份 + 应用锁（v1.8.0） | 待开始 |
