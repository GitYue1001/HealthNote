# 健康手记（HealthNote）

无账号、默认纯本地的个人健康记录 App（仅在你主动使用 WebDAV 同步或导出功能时联网 / 写出文件）。需求与设计以 [`docs/健康管理App-需求与实现方案.md`](docs/健康管理App-需求与实现方案.md) 为准；交付与协作约定以 [`docs/CONVENTIONS.md`](docs/CONVENTIONS.md) 为准，版本记录见 [`CHANGELOG.md`](CHANGELOG.md)。

> **在全新电脑上克隆仓库接手维护？** 先读 [`docs/MAINTAINER_GUIDE.md`](docs/MAINTAINER_GUIDE.md)：环境安装、签名密钥配置、构建 / 运行 / 测试、配置与密钥、目录与模块职责、数据与外部依赖、发版流程、排查表、已知限制与「待补充」事项。

- 包名：`com.yue.health`　应用名：健康手记　当前版本：1.18.0（versionCode 36）
- 许可证：MIT（见 [`LICENSE`](LICENSE)）
- 技术栈：Kotlin 2.4.21 / Jetpack Compose Material 3 / Navigation Compose / Room 2.8.5（KSP）/ DataStore Preferences
- AGP 9.5.3 + Gradle 9.9.3，minSdk 26 / targetSdk 37 / compileSdk 37.1
- Manifest 自 1.10.0 起申请 `INTERNET` 与 `ACCESS_NETWORK_STATE`（仅用于用户主动配置的 WebDAV 同步与备份导出/导入）；数据默认只在本机，备份压缩包 / 远端文件均为明文

## 构建

前置条件（详见 [`docs/MAINTAINER_GUIDE.md`](docs/MAINTAINER_GUIDE.md) §2–3）：JDK 21（CI 使用 Temurin 21，字节码目标 17）、Android SDK（`platforms;android-37.1`、`build-tools;37.0.0`、`platform-tools`）；并在仓库根目录的 `local.properties`（gitignore）配置专用 release 签名 `healthnote.release.storeFile` / `.storePassword` / `.keyAlias` / `.keyPassword`，缺配置时任何构建与单测都会直接失败（密钥不在仓库内，需向原维护者获取）。

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"   # 按本机修改
export ANDROID_HOME="C:/Users/Yue/AppData/Local/Android/Sdk"      # 按本机修改（原维护者路径示例）
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:assembleStaging
./gradlew :app:testDebugUnitTest
```

APK 按版本号自动命名（版本号唯一来源 `app/build.gradle.kts` 的 `appVersionName`）：
- 实机测试 / 分发：`app/build/outputs/apk/release/HealthNote-<versionName>-android.apk`（当前 `HealthNote-1.18.0-android.apk`；R8 混淆 + 资源压缩 + 仅保留中文语言与非运行期元数据裁剪，约 2.61MB；PDFBox 为 `compileOnly` 不打包，恢复解析功能时改回 `implementation`；**1.15.1 起用专用 release keystore 签名**（`CN=HealthNote`，证书 SHA-256 `86:9A:02:D0:BA:2E:87:AD:8E:F3:E1:42:E5:95:D5:E4:68:D3:87:A1:09:A1:12:C5:04:B1:A8:FE:BD:9E:84:41`），密钥在仓库外 `HealthNote-keys/`、路径与口令只写在本机 `local.properties`（gitignore），缺配置时构建直接失败；debug 与 release 同签名，可互相覆盖安装且保留数据。旧调试签名版本升级见 `CHANGELOG.md` 1.15.1 首次迁移说明）。
- **验收共存测试版（staging，每次验收必交）**：`app/build/outputs/apk/staging/HealthNote-<versionName>-android-test.apk`（当前 `HealthNote-1.18.0-android-test.apk`）；包名 `com.yue.health.test`、应用名「健康手记（测试）」、版本名带 `-test`，与正式版同专用 release 签名、同 R8 混淆 / 资源压缩，可与正式版同时安装且数据互不影响。
- 开发调试：`app/build/outputs/apk/debug/HealthNote-<versionName>-android-debug.apk`（约 22MB，未混淆、含 Compose 调试工具，仅用于模拟器/开发）。

每次交付 `versionCode` +1，`versionName` 按 SemVer 递增并同步 `CHANGELOG.md`；当前 278 条 JVM 单测基线只增不减。完整流程见 [`docs/CONVENTIONS.md`](docs/CONVENTIONS.md)。

**自动发版**：推 `v<versionName>` tag 后，GitHub Actions（`.github/workflows/release.yml`）自动跑单测、用专用 release 密钥构建并校验 APK、从 `CHANGELOG.md` 对应段生成正文创建 GitHub Release 并附 APK；需仓库 Secrets `RELEASE_KEYSTORE_BASE64` / `RELEASE_KEYSTORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD`。

## 交付与协作约定（摘要）

完整内容见 [`docs/CONVENTIONS.md`](docs/CONVENTIONS.md)：

- **四步闭环**：先出方案 + 最终效果 → 确认后改代码 → 改完构建/单测/模拟器验证并交 APK，不主动提交 → 用户说「提交」才 commit、说「推送」才 push。
- **每次改动提供 release APK + 可共存 staging 测试版 APK**（无改动给最新版）；APK 带版本号命名。
- **单测只增不减**（基线 278 条），纯函数改动必须补 JVM 单测。
- **模拟器写数据前备份、验后还原**（`db-backups/`，md5 核对），不清除测试数据；adb 固定 `-s emulator-5554`；截图用 `screencap + pull`。
- **一个需求一个提交**，提交前跑通 `:app:testDebugUnitTest :app:assembleRelease`，提交信息中文。
- **文档同批同步**：README、方案文档（`docs/` 与上级目录两份）、`preview/`、`CHANGELOG.md`、开发日志。

## 目录

```
app/src/main/java/com/yue/health/
  HealthApp.kt                  Application：Room 数据库 + SettingsStore + WebDavSync 初始化与数据表变更监听
  MainActivity.kt               入口（edge-to-edge）
  AppRoot.kt                    5 Tab 底栏（默认：身体/经期/眼镜/体检/药品；顺序与显隐由用户在「设置 → 导航栏」配置）+ NavHost + 设置路由
  core/design/                  Color / Type / Theme / Components（卡片、墨色胶囊按钮）/ Inputs（时间选择、chip、步进器）/ HealthTopBar（统一顶栏：48dp 点击区 24dp 设置齿轮，右 8dp 顶 8dp，centered 模式供经期）/ FormFocus（多输入框表单回车「下一项」顺序控制器：按视觉顺序注册、跳过禁用项、最后一项收起键盘；焦点项被键盘遮挡时自动滚动到键盘上方）/
                                CalendarDatePicker（自绘月历弹窗，左右滑动 / 箭头 / 邻月日期切月，点月份进 MonthPicker）/ MonthPicker（全屏月份选择页，年份不设下限、可一直向上翻）
  core/db/                      Room 实体、DAO、HealthDatabase（v7，v6→v7 新增眼镜镜框尺寸列 frameParams；v5→v6 新增药物/批次/过敏/用药日志 4 表；历史见文件内迁移注释）
  core/data/                    SettingsStore（DataStore：stepGoal、reminderFiredFor、WebDAV 地址/用户名/密文/目录/UA/自动上传/上次同步与错误、底栏配置 nav_bar_order / nav_bar_hidden 等）；NavBarConfig（底栏标签顺序与隐藏纯函数：parse / move / setVisible，至少保留 1 个可见）
  feature/cycle/                经期模块（M1 已完成）：
    CyclePredictor.kt           CAL-1 纯函数（常量 LUTEAL_DAYS / FERTILE_BEFORE / FERTILE_AFTER / RECENT_CYCLES …）
    CycleMarkPlanner.kt         选中日期 → 标记开始 / 标记结束 / 置灰原因；CycleRules 记录校验
    ReminderTimeResolver.kt     提醒预约纯函数 + 通知文案
    ReminderScheduler.kt        AlarmManager 重排、通知渠道、ReminderReceiver、ReminderBootReceiver
    CycleRepository.kt / CycleViewModel.kt
    CycleScreen.kt / CalendarUi.kt / FirstRunSheet.kt / CycleRecordListScreen.kt /
    CycleRecordEditSheet.kt / CycleSettingsScreen.kt
  feature/body/                 身体模块（M2 已完成，字段化 + 自定义字段）：
    BodyModels.kt               BodyField / BodyValue、预设 + 自定义字段查询、BMI / 腰臀比、BMI 状态判定（中国成人标准）与正常范围、趋势筛选、输入与字段校验
    BodyChart.kt                Canvas 折线图（可点选数据点）+ 虚线描边
    BodyRepository.kt / BodyViewModel.kt   按天 diff 保存（只增删改涉及字段）、单字段删除、自定义字段增删、字段排序（reorderFields 写 sortOrder）
    BodyScreen.kt               主页：BMI（含正常 / 偏低 / 偏高标签与正常范围）/ 腰臀比概览、近 30 天迷你折线、2 列字段卡（含自定义字段、未录入虚线卡；点卡片只记该指标，右上「＋ 记录」记全部）、长按拖动排序（悬浮跟手 / 拖动中实时换位 + 位移让位动画 / 落位动画 / 边缘自动滚动）、管理字段入口
    BodyRecordEditSheet.kt      记录弹层：日期（自绘月历弹窗）、字段输入、备注；默认全部字段，传 onlyFieldId 时只显示并只提交该指标（标题「记录 · 指标名」）；清空字段只删该字段当天数据
    BodyTrendScreen.kt          趋势页：字段 / 范围 chips、折线、历史列表（按字段独立删除）
    BodyFieldManageScreen.kt    字段管理：预设只读、自定义字段新增 / 删除（级联历史数据）
  feature/optics/               验光与眼镜模块（M3 已完成）：
    OpticsModels.kt             EyeRx / RefractionExam / Glasses、球镜（绝对值输入 + 远视勾选决定正负）/柱镜（绝对值输入，一律按负柱镜保存，轴位不转置）/轴位/瞳距/重量（2 位小数）/镜框尺寸（宽□鼻梁宽-镜腿长）/折射率校验、格式化、步进函数
    OpticsRepository.kt / OpticsViewModel.kt   验光与眼镜增删改查；同事务保证仅一副当前佩戴；删验光记录时眼镜保留并置空来源
    OpticsComponents.kt         OpticsTopBar、StepField（± 步进 + 手输）、PlainField、EyeRxCard、RefractiveIndexPicker
    OpticsScreen.kt             眼镜主页：顶部墨色当前佩戴大卡（标题固定配镜日期）与白色同尺寸最近验光大卡；两卡整卡点击——有记录进对应记录页、无记录直接进新增，卡片上无「编辑/查看」按钮；底部仅保留新增眼镜/新增验光（主页不再内联「全部眼镜」）
    GlassesEditScreen.kt        眼镜编辑：无名称输入（标题固定为配镜日期）、从验光记录带入（只回填度数/瞳距）、左右眼各带远视勾选（默认近视）、折射率预设+其他、重量（2 位小数）、镜框尺寸（宽□鼻梁宽-镜腿长，选填）、镜架信息、设为当前开关
    GlassesListScreen.kt        眼镜记录页：全部眼镜列表（标题为配镜日期）、新增按钮置顶、设为当前、删除二次确认
    ExamListScreen.kt           验光记录列表：日期倒序、左右眼明细、瞳距/机构、新增按钮置顶、编辑、删除（二次确认）
    ExamEditScreen.kt           验光编辑：日期（不晚于今天）、左右眼三组数值（球镜填绝对值、左右眼各带远视勾选，默认近视）、双眼/单眼瞳距、机构/验光师/备注；新增保存后询问是否据此新建眼镜
  feature/lab/                  体检报告 PDF 模块（1.7.0 起为归档模式）：
    LabModels.kt                领域模型 + 纯函数：归档排序（体检日期由早到晚）、文本型/扫描型判定、行级解析、词典归一、单位换算、异常推断、比较矩阵（后三者为存量代码，界面入口已关闭）
    PdfVault.kt                 AndroidKeyStore AES-256-GCM 文件加密存储 + SHA-256 查重；解密仅到 cacheDir 临时文件
    PdfTextExtractor.kt         PDFBox-Android 按页提取文本（存量代码，归档模式不再调用；PDFBox 为 compileOnly 依赖，不打包进 APK）
    LabRepository.kt            导入（SAF→查重→加密→落库，页数用系统 PdfRenderer 读取）；指标/词典/比较矩阵存量方法保留但界面不再调用
    LabViewModel.kt             体检 Tab / 浏览 / PDF 对比共用 ViewModel
    PdfViewer.kt                系统 PdfRenderer：按需渲染当前页 ±1、双指缩放、HorizontalPager 翻页、页码跳转
    LabScreen.kt                体检主页：按体检日期由早到晚的报告卡片列表、卡片编辑（日期/机构/备注）、导入（SAF + 手动填写体检日期弹窗）、删除二次确认；导入统一走底部按钮
    ReportDetailScreen.kt       报告浏览：整页 PDF 查看器 + 顶部「对比」入口；无指标列表
    CompareScreen.kt            PDF 对比：两栏原件（竖屏上下 / 横屏左右）；进入时右栏自选对比文件，每栏「更换」随时替换
    assets/indicator_dict.json  指标词典与单位换算种子（存量，归档模式不再 seed）
  feature/lock/                 应用锁（1.9.0，默认关闭）：
    AppLock.kt                  根级锁定控制器（冷启动/切后台上锁、验证、开关）
    AppLockStore.kt             独立 DataStore（app_lock）+ 失败计数持久化
    PinCrypto.kt                Keystore AES-256-GCM 加密 PIN 密文
    LockModels.kt               4 位 PIN 格式、5 次错误 30 秒冷却、常量时间比较（纯函数）
    LockScreen.kt               全屏锁屏（PIN 键盘 + 生物识别入口）、设置 PIN/验证 PIN 弹窗
  feature/med/                  药品与过敏模块（1.8.0）：
    MedModels.kt                领域模型 + 纯函数：有效期状态（已过期/临期/有效）、药物整体状态、药箱分组排序、过敏原字符串匹配、提醒文案、列表 / 详情副标题拼接（用途 · 用量，1.18.0）
    MedRepository.kt            药箱 / 批次 / 过敏 / 用药日志 CRUD 与合并流
    MedViewModel.kt             药品 Tab 共用 ViewModel（搜索过滤 + 分组排序 + 过敏匹配）
    MedScreen.kt                药品主页：药箱 / 过敏分段；药箱按已过期→临期→有效分组、搜索；过敏按药物 / 其他分组、重度置顶高亮
    MedEditScreen.kt            药物编辑页（名称 / 通用名 / 用途 / 用量 / 剂型 / 备注，1.18.0 删除商品名并新增用量），录入时过敏原命中提示条（不阻止保存）；新增保存后直接进药物详情页，编辑保存后仍返回
    MedDetailScreen.kt          药物详情：「药物信息」卡（通用名 / 用途 / 用量 / 剂型 / 备注，1.18.0，位于操作按钮上方）、批次增改删（新增批次数量默认 1，有效期日期选择器）、「记一次」用药、日志倒序列表
    MedReminder.kt              WorkManager 每日检查（对齐 09:00）→ 临期 / 过期合并通知；开机 / 更新重排；设置页总开关与默认提前天数
  feature/backup/               数据与同步（1.10.0，入口在设置页；1.11.0 移除 Excel）：
    BackupModels.kt             备份快照模型（BackupSnapshot）
    BackupJson.kt               backup.json 编解码（format=healthnote-backup, formatVersion=1）
    BackupRepository.kt         压缩包导出/覆盖恢复（PDF 重新加密落盘 + 清理旧文件）
    SecretCrypto.kt             Keystore AES-256-GCM 加密 WebDAV 密码密文
    WebDavClient.kt             OkHttp + Basic Auth（PROPFIND/HEAD/MKCOL/PUT/MOVE/DELETE/GET；Android 自带 HttpURLConnection 拒绝 PROPFIND/MKCOL/MOVE，v1.17.2 起改用 OkHttp）；原子上传（PUT 临时文件 + MOVE 覆盖，不支持 MOVE 时降级直传）；自定义 User-Agent（留空默认 HealthNote/1.10，WebDavUserAgents 提供 Zotero/8.0 预设）
    WebDavSyncPolicy.kt         同步决策纯函数（targetKey 目标归一化、立即同步决策 decide、自动上传闸门 decideAutoUpload、基线归属校验、冲突文案）
    WebDavSync.kt               同步控制器：配置保存（换位置重置基线 / 换主机清旧密码）/ 立即同步 / 冲突判定 / 自动上传（与手动共用互斥锁，上传前查云端变化）/ 本机恢复期间暂停监听与基线作废
    DataSyncScreen.kt           「设置 → 数据与同步」界面；「WebDAV 设置」弹窗（服务器地址/用户名/密码/远程目录/UA + Zotero 8 按钮 + 保存并测试连接）
  feature/settings/             设置页（注：Inputs 等共享组件在 core/design；1.10.0 新增「数据与同步」卡片；1.17.0 新增「导航栏」卡片）；NavBarSettingsScreen.kt 底栏导航设置页（手柄拖动排序 + 显示开关 + 恢复默认）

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
| M4 手环集成 | ❌ 已于 1.5.0 整体移除（链路体验成本偏高、小米专有指标拿不到），底栏回 3 Tab，方案存档见文档 §5 |
| M5 体检报告 PDF 模块 | ✅ 1.6.0 起提供导入加密 / 内置查看；1.7.0 起改为归档模式：按体检日期排序、纯 PDF 浏览、双栏 PDF 对比（对比文件自选、每栏可更换）、报告卡片可编辑。识别解析入口已关闭，存量代码与数据保留；累计 159 个 JVM 单测 |
| M6 药品与过敏模块 | ✅ 1.8.0：药物 / 批次分离、药箱按有效期分组、WorkManager 每日临期 / 过期提醒（总开关 + 提前天数可配）、过敏记录（重度置顶、录入药物时过敏原提示）、可选用药日志；底栏 5 Tab；累计 210 个 JVM 单测 |
| M7 打磨 + 导出备份 + 应用锁 | 应用锁 ✅ 1.9.0（4 位 PIN、Keystore 加密存储、离开即锁、可选生物识别、5 次错误 30 秒冷却；默认关闭由用户开启；未做防截屏）；1.9.1 修复 SAF 导入闪退（fragment 1.9.2 / biometric 1.4.0）、生物识别失败 3 次回退 PIN、锁屏遮挡弹窗；1.9.2 体检卡片主标题改为体检日期、小字显示机构/页数/备注，修复快速切出返回偶发不弹生物识别 |
| M8 导出导入 + WebDAV 同步 | ✅ 1.10.0：备份压缩包（backup.json + 解密后的 PDF，明文）导出与覆盖恢复；WebDAV 同步（保存并测试连接 / 上传 / 从云端恢复 / 立即同步冲突二选一 / 修改后 3 秒自动上传默认开启；密码 Keystore AES-GCM 加密存储；备份内容暂不加密）。1.11.0：移除 Excel 导入导出；身体记录拆单项/全部弹层，经期记录卡（最近 2 条）与设置齿轮、五页顶栏齿轮统一；1.12.0：多输入框表单回车「下一项」跳转（最后一项收起键盘，备注多行框同样生效），BMI 状态标签与正常范围；1.12.1：修复表单输入框被键盘遮挡（滚动容器 imePadding 移到 verticalScroll 之前）；1.12.2：身体趋势页「＋ 记录一次」按钮上移到趋势图下方，补录经期后可按实际时长延长结束日（距开始日不足 15 天时改为延长而非另起一次）；1.13.0：新增药品保存后直接进详情、新增批次数量默认 1、眼镜新增镜框尺寸（宽□鼻梁宽-镜腿长，DB v7）；1.14.0：眼镜主页两卡整卡点击进对应记录页（无记录直接新增）、去掉卡片「编辑/查看」与主页「验光记录/眼镜记录」入口、三个记录页新增按钮置顶、经期主页精简为整卡记录入口；1.15.0：压缩 APK 体积（PDFBox 改为 compileOnly 不打包、仅保留中文资源与非必要元数据裁剪，8.21MB → 2.35MB）；1.15.1：切换专用 release 签名密钥（debug 与 release 同签名，旧 1.15.0 及更早版本需备份后卸载重装一次）；1.16.0：WebDAV 服务器设置收进「WebDAV 设置」弹窗，新增自定义 UA 与「Zotero 8」一键填入（`Zotero/8.0`）；1.17.0：底栏标签顺序可自定义与隐藏（设置 → 导航栏，拖动排序、开关隐藏、至少保留 1 个、恢复默认）；1.17.1：进行中经期选中开始日改为「取消标记」（直接删除该条进行中记录）；1.17.2：WebDAV 同步安全修复（同步基线与同步位置绑定、换位置重置基线后冲突二选一、自动上传与手动同步共用互斥锁并先查云端变化、原子上传 PUT 临时文件 + MOVE、恢复本机备份后作废基线并重排经期提醒、换服务器主机且密码留空时清旧密码、临时文件保留 .zip 后缀并兼容仅允许上传 .zip 的网盘）；1.18.0：药品列表小字改为「用途 · 用量」不再显示剂型、新增用量字段并删除商品名（DB v8 重建 t_medication 保留批次与日志）、详情页按钮上方新增药物信息卡、新增 MIT LICENSE，累计 278 个 JVM 单测 |
