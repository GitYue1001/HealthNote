# 新维护者上手指南（HealthNote）

> 面向对象：**只拿到仓库地址**、在全新电脑上克隆项目后需要继续维护的人。
> 本文所有内容以仓库当前代码、配置、脚本与依赖为准（对应 `1.17.1` / versionCode `34`）；无法从仓库核实的信息均标注「待补充」并给出核对位置。
> 本文不替代已有文档：需求与实现细节见 [`健康管理App-需求与实现方案.md`](健康管理App-需求与实现方案.md)，日常协作与交付约定见 [`CONVENTIONS.md`](CONVENTIONS.md)，逐版本更新见 [`../CHANGELOG.md`](../CHANGELOG.md)，功能与里程碑概览见 [`../README.md`](../README.md)。

---

## 1. 项目定位与业务范围

**健康手记（HealthNote）** 是一个 Android 原生、无账号、默认纯本地的个人健康记录 App。没有自有后端、没有网络账号体系、没有统计埋点；只有在用户主动配置 WebDAV 同步或导出备份时才联网 / 写出文件。

- 应用名：`健康手记`；包名：`com.yue.health`；共存测试版包名 `com.yue.health.test`（应用名「健康手记（测试）」，版本名带 `-test`）
- 当前版本：`1.17.1`（versionCode `34`），版本唯一来源是 `app/build.gradle.kts` 的 `appVersionName`
- 支持系统：Android 8.0 及以上（minSdk 26 / targetSdk 37 / compileSdk 37，minor 1）
- 界面语言：仅简体中文（`localeFilters += "zh-rCN"`，界面文案直接写中文）

### 业务模块（底栏 5 个 Tab，顺序与显隐可由用户在「设置 → 导航栏」自定义）

| Tab / 模块 | 代码目录 | 主要能力 |
|---|---|---|
| 身体 | `feature/body/` | 字段化身体指标（7 项预设 + 自定义字段）、BMI / 腰臀比概览、按天记录、趋势折线、字段管理、首页卡片长按拖动排序 |
| 经期 | `feature/cycle/` | 月历标记开始 / 结束、进行中记录选中开始日「取消标记」、周期预测（CAL-1 纯函数）、记录列表与编辑、周期与提醒设置、经期提醒通知 |
| 眼镜 | `feature/optics/` | 验光记录与眼镜（当前佩戴唯一）、球镜 / 柱镜按绝对值输入且柱镜一律按负柱镜保存、折射率、镜框尺寸、从验光记录带入 |
| 体检 | `feature/lab/` | 体检报告 PDF 归档：导入（SAF + 手动体检日期）、Keystore 加密落盘、按体检日期排序、内置 PDF 浏览、双栏原件对比、卡片编辑 / 删除 |
| 药品 | `feature/med/` | 药箱（药物 / 批次分离、按有效期分组与搜索）、过敏记录、可选「记一次」用药日志、每日临期 / 过期提醒 |

其他入口：

- **设置**（`feature/settings/`）：经期设置、数据与同步、导航栏（`NavBarSettingsScreen`）、安全（应用锁）、药品提醒等。
- **数据与同步**（`feature/backup/`）：本地备份压缩包导出 / 覆盖恢复；WebDAV 配置（服务器地址 / 用户名 / 密码 / 远程目录 / 自定义 User-Agent）、上传、从云端恢复、立即同步、修改后自动上传（默认开启）。
- **应用锁**（`feature/lock/`）：4 位 PIN，默认关闭由用户开启；PIN 密文存 Android Keystore 加密后的密文；离开前台即锁；可选生物识别；连续错误 5 次冷却 30 秒。

### 历史上已移除 / 已关闭的能力（不要按旧文档误以为仍存在）

- **手环 / Health Connect 集成（M4）**：已于 1.5.0 整体移除，仅保留方案文档 §5 存档，代码中无 `feature/band`。
- **体检 PDF 文本解析 / 指标识别**：1.7.0 起改为归档模式，界面入口关闭；解析相关代码、词典与指标表保留但不调用，`indicator_dict.json` 与 `indicator_dict` / `unit_conv` 表为存量。OCR 未实现。
- **Excel 导入导出**：1.11.0 已移除。
- **底部导航**：现为 5 个可配置标签（由早期 3 / 4 Tab 演进而来）。

---

## 2. 技术栈与环境要求

### 2.1 技术栈（版本均写死在 Gradle 文件中）

| 层 | 选型 | 版本 / 位置 |
|---|---|---|
| 语言 | Kotlin（`kotlin.code.style=official`） | 2.4.21（`org.jetbrains.kotlin.plugin.compose`，根 `build.gradle.kts`） |
| 构建 | Android Gradle Plugin 9.5.3 / Gradle 9.9.3 | 根 `build.gradle.kts`、`gradle/wrapper/gradle-wrapper.properties` |
| 注解处理 | KSP | 2.3.6（根 `build.gradle.kts`） |
| UI | Jetpack Compose + Material 3 | BOM `2026.11.01`；图标库 `material-icons-extended:1.7.8` 固定版本 |
| 导航 | Navigation Compose | `2.10.2` |
| 数据库 | Room（runtime / ktx / compiler） | `2.8.5`（KSP 生成） |
| 本地偏好 | DataStore Preferences | `1.3.0` |
| 后台任务 | WorkManager（药品有效期每日检查） | `2.10.0` |
| 生物识别 | biometric `1.4.0` + 显式抬升 `fragment 1.9.2` | 不可降级：`biometric 1.1.0` 传递的旧 fragment 与 activity 1.13 的 ActivityResult 请求码冲突会导致 SAF 导入崩溃 |
| 其他 AndroidX | core-ktx `1.19.1`、activity-compose `1.13.0`、lifecycle `2.11.1` | `app/build.gradle.kts` |
| PDF 文本提取 | `com.tom-roush:pdfbox-android:2.0.27.0` | 仅 `compileOnly` + `testImplementation`，不打包进 APK（恢复解析时改回 `implementation`） |
| 单测 | JUnit `4.13.2` | 仅 JVM 单测，无 `androidTest` |

> 依赖版本**没有** `gradle/libs.versions.toml`，升级时直接改根 `build.gradle.kts` 或 `app/build.gradle.kts`。

### 2.2 环境要求

- **JDK 21**：CI 使用 Temurin 21；源码 / 字节码目标为 Java 17（`compileOptions` / `jvmTarget`）。Android Studio 可自带 jbr。
- **Android SDK**：
  - Platform：`platforms;android-37.1`（`compileSdk = 37` + `compileSdkMinor = 1`）
  - Build-Tools：`37.0.0`（CI 校验签名 / badging 使用该路径）
  - Platform-Tools（adb）
  - 仓库内**没有** `local.properties` 的 SDK 路径配置，本地通过环境变量 `ANDROID_HOME`（或 `ANDROID_SDK_ROOT`）指向 SDK。
- **专用 release 签名密钥（必需，不在仓库内）**：签名配置在 Gradle **配置阶段**读取，缺失时**任何构建 / 单测任务都会直接失败**（包括 debug 与 `testDebugUnitTest`）。
  - 仓库外路径（约定）：`HealthNote-keys/healthnote-release.jks`，别名 `healthnote`，口令见同目录 `密钥信息.txt`（记录于 `docs/CONVENTIONS.md` §8）
  - 证书：`CN=HealthNote`，RSA 2048，有效期至 2126-12-01，SHA-256 `86:9A:02:D0:BA:2E:87:AD:8E:F3:E1:42:E5:95:D5:E4:68:D3:87:A1:09:A1:12:C5:04:B1:A8:FE:BD:9E:84:41`
  - **待补充**：该密钥及口令的实际获取渠道 / 保管人（仓库内无密钥与口令；核对位置：原维护者 / GitHub 仓库 Secrets，见 §6）
- **网络**：本地构建默认优先走阿里云 Maven 镜像（`CI != true` 时生效）；Gradle wrapper 下载地址在仓库中指向腾讯云镜像。首次构建需要能访问镜像或官方源。
- **模拟器（验收用）**：本机约定 AVD 为 `Medium_Phone_API_37.0`、设备序列号 `emulator-5554`（见 §5、§8）。

---

## 3. 全新电脑：获取、安装、构建、运行、测试

### 3.1 获取代码

```bash
git clone git@github.com:GitYue1001/HealthNote.git   # 或 https://github.com/GitYue1001/HealthNote.git
cd HealthNote
git tag --list | tail -5      # 当前最新发布 tag 应为 v1.17.1
```

- 默认分支：`main`。仓库 2026-12-25 由 `Heath-info` 改名为 `HealthNote`，旧地址由 GitHub 自动重定向。
- 克隆后**不会**得到：`local.properties`、`HealthNote-keys/`、`db-backups/`、构建产物、工作区 `.workbuddy/` 记忆（均被 `.gitignore` 忽略或位于仓库外）。

### 3.2 安装依赖与配置（一次性）

1. 安装 Android Studio（或单独安装 JDK 21 + Android SDK），在 SDK Manager 中安装：
   - `platforms;android-37.1`、`build-tools;37.0.0`、`platform-tools`
   - 用法示例（命令行）：
     ```bash
     sdkmanager --install "platforms;android-37.1" "build-tools;37.0.0" "platform-tools"
     ```
2. 设置环境变量（Windows Git Bash / PowerShell 示例；路径按本机实际改）：
   ```bash
   export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
   export ANDROID_HOME="$HOME/AppData/Local/Android/Sdk"
   export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
   ```
   `CI=true` 会关闭阿里云镜像优先（GitHub Actions 默认带该变量，避免海外访问镜像 5xx）。
3. 在**仓库根目录**创建 `local.properties`（已被 gitignore，**不要提交**）：
   ```properties
   healthnote.release.storeFile=/absolute/path/to/healthnote-release.jks
   healthnote.release.storePassword=<keystore 口令>
   healthnote.release.keyAlias=healthnote
   healthnote.release.keyPassword=<key 口令，未填时默认同 storePassword>
   ```
   - 如果暂时拿不到原 release 密钥：可自行生成一个 keystore 并填入上述四项用于本地构建（`keytool -genkeypair -keystore ... -alias healthnote -keyalg RSA -keysize 2048 -validity ...`），但这样产出的 APK **与原正式版签名不同，不能覆盖安装用户已装版本**；同时需要同步调整 `.github/workflows/release.yml` 里写死的证书指纹校验，否则 CI 发版会失败。若只是本地验证，可不碰 CI。
   - **待补充**：正式签名密钥 / 口令的移交方式（仓库内查不到；核对位置：GitHub 仓库 Settings → Secrets and variables → Actions 中的 `RELEASE_KEYSTORE_BASE64` 等，以及原维护者保存的仓库外 `HealthNote-keys/`）。

### 3.3 构建

```bash
# 标准一次跑完单测 + release + staging（CONVENTIONS 规定）
./gradlew :app:testDebugUnitTest :app:assembleRelease :app:assembleStaging --console=plain
```

常用单任务：

| 命令 | 产物（`app/build/outputs/apk/...`） | 说明 |
|---|---|---|
| `:app:assembleRelease` | `release/HealthNote-<versionName>-android.apk` | R8 混淆 + 资源压缩 + 仅 zh-rCN + 专用 release 签名，约 2.35MB；**交付实机用** |
| `:app:assembleStaging` | `staging/HealthNote-<versionName>-android-test.apk` | 包名 `com.yue.health.test`、应用名「健康手记（测试）」（`app/src/staging/res/values/strings.xml`）、版本名 `-test`；与 release 同签名 / 同混淆，**每次验收必交**，可与正式版共存且数据独立 |
| `:app:assembleDebug` | `debug/HealthNote-<versionName>-android-debug.apk` | 未混淆、约 22MB；与 release 同签名，可覆盖安装且保留数据，**支持 `run-as`**，用于模拟器写数据验证 |
| `:app:testDebugUnitTest` | 报告在 `app/build/test-results/testDebugUnitTest/` | 当前基线 **248 条 JVM 单测**（13 个测试文件） |

APK 文件名由 `app/build.gradle.kts` 的 `androidComponents` 统一生成，不要手改。

> Windows Git Bash 在本机环境变量过大时可能出现 `xargs` 相关构建失败，可用精简环境运行：
> `env -i PATH="$PATH" HOME="$HOME" USERPROFILE="$USERPROFILE" SYSTEMROOT="$SYSTEMROOT" TEMP="$TEMP" TMP="$TMP" APPDATA="$APPDATA" LOCALAPPDATA="$LOCALAPPDATA" JAVA_HOME=... ANDROID_HOME=... ./gradlew ...`

### 3.4 安装与启动（模拟器 / 真机）

```bash
export MSYS_NO_PATHCONV=1                     # Windows Git Bash 下避免 /sdcard 被路径转换
ADB="$ANDROID_HOME/platform-tools/adb.exe"    # 非 Windows 用 adb

# 启动模拟器（AVD 仅能同时跑一个实例；建议后台任务方式启动）
"$ANDROID_HOME/emulator/emulator.exe" -avd Medium_Phone_API_37.0 -no-snapshot-save -no-boot-anim
"$ADB" wait-for-device
"$ADB" -s emulator-5554 shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done; echo booted'

# 安装并启动（以共存测试版为例）
"$ADB" -s emulator-5554 install -r app/build/outputs/apk/staging/HealthNote-1.17.1-android-test.apk
"$ADB" -s emulator-5554 shell am force-stop com.yue.health.test
"$ADB" -s emulator-5554 shell monkey -p com.yue.health.test -c android.intent.category.LAUNCHER 1

# 经期提醒通知深链（等价于点击通知进入经期 Tab）
"$ADB" -s emulator-5554 shell am start -n com.yue.health.test/com.yue.health.MainActivity --ez open_cycle_tab true
```

- 截图：`adb -s emulator-5554 shell screencap -p /sdcard/x.png` 再 `adb pull /sdcard/x.png <本机路径>`（不要用 `exec-out > x.png`）。
- 输入数字前先 `input keyevent 4` 收起软键盘，避免键盘顶起弹层导致点击错位。
- 本机日常有两个 adb 设备，**所有 adb 命令固定带 `-s emulator-5554`**。

### 3.5 单测

```bash
./gradlew :app:testDebugUnitTest --console=plain
```

- 全部为 JVM 单测（无 Android 设备依赖），13 个文件：
  `NavBarConfigTest`、`FormFocusTest`、`WebDavPathsTest`、`WebDavUserAgentsTest`、`BodyModelsTest`、`CycleMarkPlannerTest`、`CyclePredictorTest`、`ReminderTimeResolverTest`、`LabModelsTest`、`PdfVaultFormatTest`、`LockModelsTest`、`MedModelsTest`、`OpticsModelsTest`。
- `testOptions.unitTests.isReturnDefaultValues = true`：让 PDFBox-Android 静态块里的 `android.util.Log` 在 JVM 上返回默认值，不要移除。
- **单测基线 248 条，只增不减**；纯函数 / 规则改动必须补测；数量下降或失败不交包。

### 3.6 发版前本地自检（可选）

```bash
# 产物版本 / 包名
"$ANDROID_HOME/build-tools/37.0.0/aapt2" dump badging app/build/outputs/apk/release/HealthNote-1.17.1-android.apk | head -2
# 签名指纹（应为 869a02d0...e8441）
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/HealthNote-1.17.1-android.apk | grep -i SHA-256
```

---

## 4. 配置、环境变量与密钥

仓库内**没有** `.env`、`BuildConfig` 注入的接口地址或后端密钥；全部配置只分三类：

| 配置项 | 位置 | 说明 |
|---|---|---|
| `JAVA_HOME` | 本机环境变量 | 指向 JDK 21 / Android Studio jbr |
| `ANDROID_HOME`（或 `ANDROID_SDK_ROOT`） | 本机环境变量 | 指向 Android SDK |
| `CI` | 环境变量（Gradle 配置读取） | `CI != "true"` 时 `settings.gradle.kts` 启用阿里云 Maven 镜像；GitHub Actions 自带 `CI=true` 走官方仓库 |
| `healthnote.release.storeFile` / `.storePassword` / `.keyAlias` / `.keyPassword` | 本机 `local.properties`（gitignored） | 专用 release 签名，四项被 `app/build.gradle.kts` 读取；后两项有默认值 `healthnote` / 同 storePassword，前两项缺失或文件不存在直接报错 |
| `RELEASE_KEYSTORE_BASE64`、`RELEASE_KEYSTORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD` | GitHub 仓库 Secrets（Actions） | `.github/workflows/release.yml` 在 runner 上还原 keystore 并写入临时 `local.properties`；缺任一项发版失败 |
| WebDAV 服务器地址 / 用户名 / 密码 / 远程目录 / UA | App 内运行期设置，存本机 DataStore | 用户自行填写；密码用 Keystore 加密存储；默认远程目录 `HealthNote`，默认 UA `HealthNote/1.10` |
| 业务默认值 | 代码常量 | 步数目标 `8000`（`SettingsStore`，历史遗留）、药品提醒默认提前 `30` 天且总开关默认开、经期提醒时间等见 `SettingsStore` / 方案文档 |

**待补充**：4 个 GH Secrets 当前是否已配置、由谁维护（核对位置：GitHub 仓库 Settings → Secrets and variables → Actions；工作流只引用名称，仓库内不可见其值）。

---

## 5. 目录结构与核心模块职责

```
HealthNote/
├─ .github/workflows/release.yml   tag v* 触发：单测 → release 构建 → 校验 → GitHub Release
├─ app/
│  ├─ build.gradle.kts             版本号唯一来源、签名、三种构建类型、依赖、APK 命名
│  ├─ proguard-rules.pro           Room 实体保留、PDFBox dontwarn
│  └─ src/
│     ├─ main/
│     │  ├─ AndroidManifest.xml    权限、MainActivity、经期提醒两个 Receiver
│     │  ├─ assets/indicator_dict.json   体检指标词典种子（存量归档模式不再 seed）
│     │  ├─ res/                   仅中文；values/strings.xml（应用名「健康手记」）、主题、图标
│     │  └─ java/com/yue/health/
│     ├─ staging/res/values/strings.xml  测试版应用名「健康手记（测试）」
│     └─ test/java/com/yue/health/       13 个 JVM 单测文件（248 条）
├─ docs/
│  ├─ CONVENTIONS.md               日常协作、交付、提交、文档同步、环境坑（唯一约定来源）
│  └─ 健康管理App-需求与实现方案.md   需求 / 规则 / 页面 / 各版本实现记录
├─ preview/                        两个交互演示 HTML（历史方案验证用，不参与构建）
├─ gradle/wrapper/                 Gradle 9.9.3 wrapper（腾讯镜像地址，CI 会改写为官方地址）
├─ CHANGELOG.md                    版本更新日志（Release 正文来源）
└─ README.md                       功能、构建、目录、里程碑
```

### 5.1 核心源码模块（`app/src/main/java/com/yue/health/`）

| 路径 | 职责 |
|---|---|
| `HealthApp.kt` | `Application`：懒加载 Room `HealthDatabase` 与 `SettingsStore`；启动时调度药品提醒；初始化 `WebDavSync`，监听 12 张业务表的 Room 失效通知以触发「修改后自动上传」 |
| `MainActivity.kt` | 单 Activity（`FragmentActivity`，为 BiometricPrompt）；edge-to-edge；`HealthTheme` 包住 `AppRoot`；应用锁覆层 `LockScreen` 与根级 `BackHandler`；`onStop` 上锁；处理 `open_cycle_tab` 深链 |
| `AppRoot.kt` | 5 个 Tab 枚举 `HealthTab`（身体 / 经期 / 眼镜 / 体检 / 药品，各自强调色与图标）+ `NavHost` + 设置路由；收集 `navBarConfig` 决定底栏顺序与显隐；启动停在第一个可见标签；当前标签被隐藏时返回自动切换 |
| `core/db/` | Room 实体 `Entities.kt`（14 个实体）、`Daos.kt`、预设字段 `BodyPreset.kt`、`HealthDatabase.kt`（`health.db`，v7，`exportSchema = false`，迁移 1→7，预设字段 seed 回调） |
| `core/data/` | `SettingsStore.kt`（DataStore `health_prefs`：步数目标、`reminderFiredFor`、药品提醒、WebDAV 地址 / 用户名 / 密码密文 / 目录 / UA / 自动上传 / 上次同步 / 最近错误、本机最后修改时间、底栏 `nav_bar_order` / `nav_bar_hidden`）；`NavBarConfig.kt`（底栏顺序 / 显隐纯函数，至少保留 1 个可见） |
| `core/design/` | `Color` / `Type` / `Theme` / `Components`（卡片、墨色胶囊按钮）/ `Inputs`（时间选择、chip、步进器）/ `HealthTopBar`（统一顶栏与设置齿轮）/ `FormFocus`（多输入框回车「下一项」与键盘避让）/ `CalendarDatePicker`（自绘月历弹窗）/ `MonthPicker`（全屏月份选择） |
| `feature/cycle/` | `CyclePredictor`（CAL-1 预测纯函数）、`CycleMarkPlanner`（选中日期 → 标记开始 / 标记结束 / 取消标记 / 置灰）、`ReminderTimeResolver`（提醒时间纯函数）、`ReminderScheduler`（`AlarmManager.setAndAllowWhileIdle`、通知渠道 `period_reminder`、`ReminderReceiver`、`ReminderBootReceiver`）、`CycleRepository` / `CycleViewModel` 及页面 |
| `feature/body/` | `BodyModels`（字段定义、BMI / 腰臀比、校验纯函数）、`BodyChart`（Canvas 折线）、`BodyRepository` / `BodyViewModel`、主页 / 趋势 / 字段管理 / 记录弹层 |
| `feature/optics/` | `OpticsModels`（验光 / 眼镜模型与校验）、`OpticsRepository` / `OpticsViewModel`（同事务保证仅一副当前佩戴；删验光保留眼镜并置空来源）、编辑 / 列表 / 主页 |
| `feature/lab/` | `LabModels`（归档排序、比较矩阵等纯函数，解析为存量）、`PdfVault`（AndroidKeyStore AES-256-GCM 加密、SHA-256 查重）、`PdfTextExtractor`（存量，归档模式不调用）、`LabRepository` / `LabViewModel`、`PdfViewer`（系统 `PdfRenderer`）、列表 / 浏览 / 对比 |
| `feature/med/` | `MedModels`（有效期状态、分组、过敏原匹配纯函数）、`MedRepository` / `MedViewModel`、列表 / 编辑 / 详情、`MedReminder`（WorkManager 每日检查，对齐 09:00，临期 / 过期合并通知） |
| `feature/lock/` | `AppLock`（根级锁定状态机，冷启动 / 切后台上锁）、`AppLockStore`（独立 DataStore `app_lock`）、`PinCrypto`（Keystore AES-256-GCM）、`LockModels`（4 位 PIN、5 次错误 30 秒冷却纯函数）、`LockScreen` |
| `feature/backup/` | `BackupModels` / `BackupJson`（`format=healthnote-backup`、`formatVersion=1`）、`BackupRepository`（明文 zip 导出 / 覆盖恢复）、`SecretCrypto`（WebDAV 密码 Keystore 加密）、`WebDavClient`（HttpURLConnection + Basic Auth：PROPFIND / HEAD / MKCOL / PUT / GET）、`WebDavSync`（立即同步 / 冲突判定 / 3 秒防抖自动上传 / 恢复期间暂停监听）、`DataSyncScreen`（含 WebDAV 设置弹窗） |
| `feature/settings/` | `SettingsScreen`（设置页，含「导航栏」「数据与同步」「安全」等卡片）、`NavBarSettingsScreen`（拖动排序 + 显示开关 + 恢复默认） |

---

## 6. 数据与外部服务依赖

### 6.1 本机数据（全部在应用私有目录，`android:allowBackup="false"`，不参与系统备份）

| 数据 | 位置（以正式版为例） | 说明 |
|---|---|---|
| 业务数据库 | `/data/data/com.yue.health/databases/health.db`（含 `-wal` / `-shm`） | Room v7，14 个实体：`period_record`、`cycle_settings`、`body_field`、`body_value`、`refraction_exam`、`glasses`、`t_lab_report`、`t_lab_indicator`、`t_indicator_dict`、`t_unit_conv`、`t_medication`、`t_medication_batch`、`t_allergy_record`、`t_medication_log`；明文 SQLite（未加密） |
| 轻量偏好 | `files/datastore/health_prefs.preferences_pb` | `SettingsStore`（提醒、药品提醒、WebDAV 配置、底栏配置等） |
| 应用锁状态 | `files/datastore/app_lock.preferences_pb` | `AppLockStore`（开关、PIN 密文、失败次数、冷却截止） |
| 加密体检 PDF | `files/lab_reports/*.enc` | AndroidKeyStore 别名 `healthnote_lab_pdf` 的 AES-256-GCM 加密；查看时解密到 `cacheDir` 临时文件、用完即删 |
| WebDAV / PIN 密文 | 存在上述 DataStore 中 | 用 AndroidKeyStore 加密；密钥不出设备 |

> 共存测试版 `com.yue.health.test` 使用各自独立的目录与数据库，与正式版互不影响。

### 6.2 备份与外部服务

- **本地备份压缩包**（用户经系统文件选择器导出 / 导入）：明文 zip，含 `backup.json`（全部结构化业务数据 + 体检元数据）与 `pdfs/report_<id>.pdf`（**明文 PDF**）；导入时覆盖式整库替换并按本机 Keystore 重新加密 PDF。**不包含**：DataStore 偏好（底栏配置、应用锁、提醒设置、WebDAV 配置等）与 Keystore 本身。
- **WebDAV**：唯一外部服务依赖，纯用户自备（如坚果云、Nextcloud 等支持 Basic Auth 的标准 WebDAV）。远端只保存单个文件，默认目录 `HealthNote/healthnote-backup.zip`（明文，与本地备份同格式）；支持自定义 `User-Agent`（留空默认 `HealthNote/1.10`，内置「Zotero 8」填入 `Zotero/8.0`）；`usesCleartextTraffic="true"` 允许 `http://`。自动上传默认开启，数据写入后防抖 3 秒上传；冲突时不自动覆盖，由用户选择。
- **没有**：自有后端、账号 / 登录服务、统计 / 崩溃上报 SDK、推送服务、地图 / 支付 / 第三方 API。
- **构建与发布依赖**：GitHub（源码托管、Actions、Release、Secrets）、Maven 仓库（阿里云镜像 / Google / Maven Central / Gradle Plugin Portal）、Gradle 发行包（腾讯云镜像 / 官方）。
- **Android 系统能力**：`AlarmManager`（经期提醒，非精确闹钟）、`WorkManager`（药品提醒）、通知（Android 13+ `POST_NOTIFICATIONS`）、`RECEIVE_BOOT_COMPLETED`、`USE_BIOMETRIC`、系统 `PdfRenderer`、SAF（文件导入导出）、AndroidKeyStore。

Manifest 权限仅 5 项：`INTERNET`、`ACCESS_NETWORK_STATE`、`POST_NOTIFICATIONS`、`RECEIVE_BOOT_COMPLETED`、`USE_BIOMETRIC`。新增权限需同步说明用途。

---

## 7. 部署与发布方式

### 7.1 日常交付（不发生部署）

1. 按四步闭环改完代码 → 跑通 `:app:testDebugUnitTest :app:assembleRelease :app:assembleStaging` → 模拟器验证（涉及写数据必须先备份、验后还原，见 §8）。
2. 交付两个 APK 给用户实机验收：`HealthNote-<versionName>-android-test.apk`（共存测试版）与 `HealthNote-<versionName>-android.apk`（正式版）。
3. **用户明确说「提交 / 推送」后才 commit / push**，禁止顺手提交。

### 7.2 自动发版（GitHub Actions）

唯一工作流 `.github/workflows/release.yml`，触发条件：推送 `v*` tag；权限 `contents: write`；`ubuntu-latest`，超时 30 分钟。步骤：

1. Checkout；安装 Temurin JDK 21；配置 Gradle。
2. 把 wrapper 的 `distributionUrl` 改为官方 `gradle-9.9.3-bin.zip`。
3. 安装 SDK：`platforms;android-37.1`、`build-tools;37.0.0`、`platform-tools`。
4. 解析版本：tag 去掉 `v` 后必须等于 `appVersionName`，否则失败。
5. 从 4 个 Secrets 还原 keystore 并写临时 `local.properties`（缺任一项失败）。
6. `./gradlew :app:testDebugUnitTest :app:assembleRelease`。
7. 校验 APK：存在、证书 `CN=HealthNote` 且 SHA-256 等于 `869a02d0…e8441`、badging 包名 `com.yue.health` 与 versionName / versionCode 一致。
8. 从 `CHANGELOG.md` 用 awk 提取 `## <version>` 整段作为 Release 正文；缺失则失败。
9. 上传 Actions artifact（保留 30 天）并用 `softprops/action-gh-release@v2` 创建 GitHub Release，附 release APK。

### 7.3 发版操作清单

1. 更新 `app/build.gradle.kts`：`appVersionName` 升 SemVer（新功能 / 行为变更升 minor，修复 / 工程调整升 patch），`versionCode` +1。
2. 在 `CHANGELOG.md` 顶部写 `## <versionName>` 段（用户视角；末尾固定「升级：同一签名，可直接覆盖安装，数据不会丢失；要求 Android 8.0 及以上。」）。
3. 同步文档：`README.md`（版本号、产物名、单测数、里程碑）、`docs/健康管理App-需求与实现方案.md`（及上级目录副本）、`docs/CONVENTIONS.md`（单测基线）、当日开发日志。
4. 提交并推送 `main`：`git push git@github.com:GitYue1001/HealthNote.git main`（如 SSH 不通则用 HTTPS + 自己的 GitHub 凭据）。
5. 打 **annotated tag** 并推送：`git tag -a v<versionName> -m "..."`、`git push git@github.com:GitYue1001/HealthNote.git v<versionName>`；用 `git ls-remote` 核对远端 `main` / tag 与本地一致。
6. 等待 Actions → Releases 页面出现新版本并检查附件大小 / 正文。

> **没有** `main` 推送触发的 CI、PR 检查、代码扫描工作流；也**没有** staging 的自动发布（staging 仅本地构建交付）。
> **待补充**：分支保护 / 合并规则、是否有协作者权限与发布权限要求（仓库内无相关配置；核对位置：GitHub 仓库 Settings → Branches / Collaborators）。

---

## 8. 常见问题排查

| 现象 | 原因与处理 |
|---|---|
| 构建一启动就失败：`缺少签名配置：请在 local.properties 配置 healthnote.release.storeFile`（或 `找不到 release 签名密钥`） | `app/build.gradle.kts` 在配置阶段读取签名配置，debug / 单测同样需要。按 §3.2 第 3 步在**仓库根目录**建 `local.properties` 并放好 keystore 文件。 |
| 本地构建卡在依赖下载 / 5xx | 本地默认优先阿里云镜像；网络环境不同可临时设 `CI=true` 改走官方源（会跳过阿里云镜像）。 |
| Gradle wrapper 下载慢或失败 | 仓库 `gradle-wrapper.properties` 指向腾讯云镜像；可临时改成本地可访问的 `distributionUrl`，但**不要提交**（CI 会自行改写为官方地址）。 |
| Windows Git Bash 报 `xargs` / 参数过长 | 环境变量过大，用 §3.3 的精简 `env -i ... ./gradlew` 方式运行。 |
| 模拟器 `adb root` 失败 / `run-as` 读不到数据 | 模拟器是 `user` 镜像不可 root；release 包非 debuggable。需要读写数据库时覆盖安装 debug 包（同签名，数据保留），用 `run-as com.yue.health`。 |
| adb 命令作用到错误设备 | 本机约定有两个设备，所有命令固定 `-s emulator-5554`。 |
| 写入验证后数据被污染 | 按 CONVENTIONS：先 `am force-stop`，`adb -s emulator-5554 exec-out run-as com.yue.health tar -cf - databases files/datastore > db-backups/<时间戳>.tar` 备份；验后删 `health.db-wal` / `health.db-shm` 再还原并核对 md5。**严禁 `pm clear`、卸载重装或清除存储**；只读验证（点开页面、截图、翻页）无需备份。 |
| SAF 导入 / 选文件闪退 | 检查是否有人把 `androidx.fragment:fragment` 降回旧版；必须保持 `fragment 1.9.2` + `biometric 1.4.0`。 |
| 表单输入框被软键盘遮挡 | 滚动容器里 `imePadding()` 必须写在 `verticalScroll()` **之前**；`adb input text` 前先 `keyevent 4` 收键盘。 |
| 输入法回车没有跳到下一项 | 多输入框表单依赖 `rememberFormFocus()` 按视觉顺序注册；新增字段时勿漏注册 / 调整顺序。 |
| 覆盖安装失败或数据丢失 | 1.15.0 及更早版本用旧 debug 签名，与 1.15.1+ 专用签名不兼容：需导出备份 → 卸载旧版 → 安装新版 → 导入备份。此后同一签名可直接覆盖。 |
| 模拟器装完旧版本无法降级 | Android 不允许 versionCode 降低；本地调试需递增 versionCode 或先卸载（仅限测试包 `com.yue.health.test`）。 |
| 体检 PDF 导入后解析不出指标 | 预期行为：1.7.0 起归档模式已关闭解析入口，只做加密存储、浏览与原件对比；指标列表 / 比对矩阵界面已移除。 |
| WebDAV 测试连接 / 上传失败 | 地址必须以 `http://` 或 `https://` 开头；部分网盘校验客户端类型可填自定义 UA（「Zotero 8」为 `Zotero/8.0`）；`usesCleartextTraffic` 已允许 http；检查上次错误提示与网络。自动上传失败只静默记录到 `lastError`，不会打断本地使用。 |
| WebDAV 提示冲突 | 「立即同步」检测到本机与远端都变化时不自动覆盖，由用户选择上传或从云端恢复；从云端恢复后 350ms 内暂停脏标记，避免刚恢复又触发自动上传。 |
| 恢复备份后应用锁 / 底栏配置没了 | 正常：备份只含 12 张业务表 + PDF，不含 DataStore 偏好与 Keystore；应用锁、WebDAV 配置、底栏顺序 / 显隐需重新设置。 |
| 经期提醒不准时 | 使用 `setAndAllowWhileIdle` 非精确闹钟（不申请精确闹钟权限），Doze 下最坏可延迟数十分钟；检查通知权限、电池优化白名单与「经期提醒」设置。 |
| 药品提醒不触发 | WorkManager 每日一次、对齐 09:00 前后（本身非精确）；检查设置里总开关、系统通知权限、是否被厂商省电策略限制。 |
| 单测报 `android.util.Log` 未 mock | 不要移除 `testOptions.unitTests.isReturnDefaultValues = true`（PDFBox-Android 静态块会调用）。 |
| Release 包启动崩溃且 debug 正常 | 检查 `proguard-rules.pro`（Room 实体保留规则）与反射 / 序列化相关新增代码是否被 R8 裁剪；用 `:app:assembleRelease` 产物复测。 |
| CI 发版失败：tag 与 appVersionName 不一致 / 找不到 CHANGELOG 段 / 证书指纹不符 / 包名版本不符 | 分别核对 `app/build.gradle.kts` 版本、`CHANGELOG.md` 的 `## <version>` 段、签名密钥是否仍为原 release 密钥、是否误改 `versionCode` 解析或 APK 命名。 |
| 新机器推不上 GitHub | 使用该机器上自己的 SSH key 或 HTTPS 凭据；`ssh -T git@github.com` 自检。原维护者的 `~/.ssh/config`（`ssh.github.com:443`）不属于仓库内容。 |
| 中文资源缺失 / 系统语言英文时界面异常 | `androidResources.localeFilters += "zh-rCN"` 只保留中文资源，属预期；界面本身也只有中文。 |

---

## 9. 已知限制与风险

### 产品 / 功能限制

- **仅 Android**，无 iOS / 桌面 / 网页端；仅支持 Android 8.0+。
- **无账号、无云服务、无多端实时同步**；跨设备只能靠备份压缩包或 WebDAV 手动 / 自动覆盖式同步，无合并能力。
- **经期**：预测仅供参考（界面有免责声明）；进行中的经期**没有最长天数上限**，从开始日到今天的任意一天都可「标记结束」（2026-12-30 用户确认保持现状）；提醒为非精确闹钟。
- **体检报告**：归档模式，无 OCR、无指标解析 / 趋势 / 结构化对比；历史解析问题不再修复。
- **手环 / Health Connect**、**Excel 导入导出**已移除。
- **应用锁**：4 位 PIN（非密码）；未做防截屏 / 截屏拦截；生物识别失败 3 次或取消后回退 PIN；默认关闭。
- **备份与 WebDAV**：压缩包与远端文件均为**明文**（含健康数据与体检 PDF 原件），只适合放在用户信任的位置；未做数据库整库加密（方案文档 §8.3 提到待评估）。
- **偏好不迁移**：底栏配置、应用锁、提醒设置、WebDAV 配置、药品提醒设置均在本机 DataStore / Keystore，不进入备份与 WebDAV；换机或清除数据后需重配。
- **PDF 与 PIN / WebDAV 密码密文设备绑定**：AndroidKeyStore 密钥随卸载 / 清除数据 / 换机销毁，旧密文无法解密；体检 PDF 依赖备份 zip 中的明文 PDF 重新导入加密。
- **`android:allowBackup="false"`**：系统云备份 / 换机助手不会带走数据。
- **仅简体中文**；资源被裁剪为仅 `zh-rCN`。
- **无 `main` 推送 CI、无静态检查 / 格式化门禁、无 UI 自动化测试**；验证依赖 JVM 单测 + 人工 / 模拟器验收。

### 工程与运维风险

- **签名密钥不在仓库**：新机器克隆后无法直接构建，必须从原维护者处取得密钥与口令（或自建密钥并放弃覆盖升级 / 改 CI）。密钥丢失将无法再发布可覆盖安装的更新（只能换钥并让用户卸载重装、丢数据）。**这是接手时的首要风险。**
- **CI Secrets 仅存在于 GitHub**：仓库内只能看到名称；若仓库转移 / Secrets 被清空，发版会直接失败。
- **文档多处同步**：`README.md`、`docs/健康管理App-需求与实现方案.md`、上级目录同名副本、`CHANGELOG.md`、`docs/CONVENTIONS.md` 与开发日志需手工保持一致，容易漂移；改规则常量必须同步方案文档 §2.2 与单测。
- **存量代码**：体检解析（PDFBox / LabModels 解析分支 / 词典种子）仍在仓库但不参与运行与打包；改动时避免误开入口或重新引入 PDFBox 运行时依赖导致 APK 膨胀（约 +5.8MB）。
- **历史遗留**：`SettingsStore.stepGoal` 步数目标仍在但手环模块已移除；`preview/` 为历史演示页，不参与构建。
- **模拟器验证约定**：模拟器中的用户测试数据需保留，违规操作（`pm clear` 等）会造成不可恢复的数据丢失。

### 待补充信息（仓库内无法确认，接手后请向原维护者或平台核对）

| 事项 | 核对位置 |
|---|---|
| 正式 release keystore 文件、口令、`密钥信息.txt` 的获取方式与保管人 | 仓库外 `HealthNote-keys/`（约定路径见 `CONVENTIONS.md` §8）；GitHub Settings → Secrets and variables → Actions 只存 Base64 / 口令，需仓库管理员权限查看 / 导出 |
| 4 个 Release Secrets 当前是否有效及维护人 | GitHub 仓库 Settings → Secrets and variables → Actions |
| 分支保护、协作者与合并 / 发布权限要求 | GitHub 仓库 Settings → Branches / Collaborators（仓库内无配置） |
| 许可证与版权声明 | 仓库根目录当前**未见** LICENSE / COPYING 文件，对外分发或接受外部贡献前需确认 |
| 真机兼容性（厂商 ROM、厂商省电对提醒的影响、生物识别机型覆盖） | 仓库内无真机测试记录；现有验收记录仅来自模拟器 |
| 是否 / 计划上架应用商店、隐私政策文本 | 仓库内无相关文件或流程 |
| 依赖升级节奏与安全补丁政策 | 仓库内无 dependabot / renovate 等配置，版本在 Gradle 文件中手工维护 |

---

## 10. 后续更新或维护规范（摘要，完整版见 `docs/CONVENTIONS.md`）

1. **四步闭环**：先出方案 + 最终呈现效果 + 待决策点，不动代码 → 用户确认后才改 → 改完跑单测与构建（release + staging），模拟器验收并交付两个 APK，不主动提交 → 用户说提交 / 推送才 commit / push。
2. **版本**：每次交付 `versionCode` +1；`versionName` SemVer（功能 / 行为变更升 minor，修复 / 工程调整升 patch）；只改 `app/build.gradle.kts`，并同步 `CHANGELOG.md` 一段。
3. **测试只增不减**：基线 248 条 JVM 单测；纯函数与校验规则改动必须补 JVM 单测；单测未过或数量减少不交包。
4. **数据安全**：模拟器写数据前备份、验后还原并核对 md5；严禁清数据；只读验证不必备份；截图走 `screencap` + `pull`。
5. **提交**：一个需求一个提交；提交前跑通 `:app:testDebugUnitTest :app:assembleRelease`；提交信息中文，前缀 `feat:` / `fix:` / `chore:` / `docs:` / `build:`。
6. **发版**：先提交并推送 `main`，再推 annotated tag `v<versionName>`，由 `release.yml` 自动构建并发布 Release；Release 正文来自 CHANGELOG 对应段，不写对比链接。
7. **文档同批同步**：README、方案文档（`docs/` 与上级目录两份一致）、`preview/`（涉及交互演示时）、`CHANGELOG.md`、开发日志；约定变更时更新 `docs/CONVENTIONS.md`。
8. **代码风格**：Kotlin 官方风格；ponytail 原则——最小改动完整解决问题、先找已有实现、不加未被要求的抽象、修根因；UI 上多行字段标签垂直居中，滚动容器中 `imePadding()` 在 `verticalScroll()` 之前。
9. **不可随意改动的高风险点**：release 签名密钥与证书指纹（含 `release.yml` 校验）、`fragment 1.9.2` / `biometric 1.4.0` 版本约束、Room 迁移链与 `exportSchema = false`（改表结构必须补 Migration 并验证旧库升级）、`isReturnDefaultValues = true`、`localeFilters` 与 `packaging.resources.excludes`、备份格式 `formatVersion`、WebDAV 远端文件名 `healthnote-backup.zip`。
