# 交付与协作约定

> 2026-12-18 从 StudentInfo 的约定中筛选并确认采用 1–8 条，本文件是健康手记日常开发与交付的唯一约定来源。开新对话先读本文件；约定变更时同批改这里。

## 1. 协作流程（四步闭环）

1. **先方案**：收到需求先读相关代码，给出完整方案 +「最终呈现效果」+ 需要用户决策的点，**不动代码**。
2. **确认后动手**：用户回「开始」（或明确让你直接改）后才改代码。
3. **改完验收**：跑单元测试 + 构建 release / staging APK + 装模拟器验证，用 `present_files` 同时交 **staging 共存测试版 APK**（必需，可与正式版同时安装）与 release APK 给用户实机测试，**不主动提交**。
4. **提交/推送听指令**：用户说「提交」才 commit，说「推送」才 push（健康手记推送与提交同批时以用户当次指示为准）。

禁止跳步，禁止「改完顺手 commit / push」。人格常驻 ponytail：最小改动完整解决问题、先找已有实现、不加未被要求的抽象、删优于增、修根因。

## 2. 交付物与版本

- **每次改动后都要提供 APK 供实机测试**（没有改动就给当前最新版），用 `present_files` 给出。
- **验收必须同时交付共存测试版（staging）**：`com.yue.health.test`、应用名「健康手记（测试）」、同专用 release 签名、与 release 相同的 R8 混淆 / 资源压缩，数据独立空库；可与正式版 `com.yue.health` 并存、互不覆盖。`staging` 与 `debug` 都不可用于替换正式版数据。
- 统一交付 **release APK**（R8 混淆 + 资源压缩，约 2.35MB；**1.15.1 起用专用 release keystore 签名**，密钥在仓库外 `HealthNote-keys/`，路径 / 口令 / 别名只写在本机 `local.properties`，缺配置构建直接失败；debug 与 release 同签名，可互相覆盖安装且保留数据；证书 SHA-256 `86:9A:02:D0:BA:2E:87:AD:8E:F3:E1:42:E5:95:D5:E4:68:D3:87:A1:09:A1:12:C5:04:B1:A8:FE:BD:9E:84:41`。1.15.0 及更早为旧 debug 签名，首次迁移需导出备份→卸载旧版→安装新包→导入备份）。
- **APK 按版本命名**（`app/build.gradle.kts` 自动生成，勿手改文件名）：
  - release：`app/build/outputs/apk/release/HealthNote-<versionName>-android.apk`
  - staging（验收共存测试版）：`app/build/outputs/apk/staging/HealthNote-<versionName>-android-test.apk`
  - debug：`app/build/outputs/apk/debug/HealthNote-<versionName>-android-debug.apk`
- **版本号规则**：每次交付 `versionCode` +1；`versionName` 按 SemVer：新增功能 / 行为变更升 minor，修复 / 工程调整升 patch。版本号只写在 `app/build.gradle.kts` 的 `appVersionName`，`CHANGELOG.md` 同步一段。
- 标准构建（同时跑单测）：

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
export ANDROID_HOME="C:/Users/Yue/AppData/Local/Android/Sdk"
./gradlew :app:testDebugUnitTest :app:assembleRelease :app:assembleStaging --console=plain
```

- **发版（GitHub Actions 自动）**：先在 `CHANGELOG.md` 写好对应版本段并提交推送到 `main`，再给该提交打 annotated tag `v<versionName>` 推上去；`.github/workflows/release.yml` 会自动跑单测、构建并校验签名与版本的 release APK、从 `CHANGELOG.md` 提取正文创建 GitHub Release 并附 APK。依赖 4 个仓库 Secrets：`RELEASE_KEYSTORE_BASE64`、`RELEASE_KEYSTORE_PASSWORD`、`RELEASE_KEY_ALIAS`（`healthnote`）、`RELEASE_KEY_PASSWORD`；缺任一、tag 与 `appVersionName` 不一致或证书指纹不符都会直接失败。

## 3. 测试与数据安全

- **单元测试只增不减**：当前基线 **273 条 JVM 单测**（`CyclePredictor` / `CycleMarkPlanner` / `ReminderTimeResolver` / `BodyModels` / `OpticsModels` / `NavBarConfig` 等纯函数）；未通过或数量下降不交包。
- 纯函数 / 校验规则的改动**必须补 JVM 单测**；测试数变化时在交付说明里写实际条数。
- **模拟器写数据验证前先备份、验后还原**：
  1. 设备固定用 `-s emulator-5554`（本机有两个 adb 设备）。
  2. 模拟器是 `user` 镜像（不可 root），release 包不可调试；需要读写数据库验证时先覆盖安装 debug 包（与 release 同签名、数据保留，`run-as` 可用）。
  3. `adb -s emulator-5554 shell am force-stop com.yue.health`。
  4. 备份数据库与偏好设置到 `db-backups/<时间戳>.tar`（已 gitignore；Git Bash 下二进制重定向安全，PowerShell 禁用）：

     ```bash
     adb -s emulator-5554 exec-out run-as com.yue.health tar -cf - databases files/datastore > db-backups/20261218-1500.tar
     ```

  5. 验证完再次 force-stop，先删 `databases/health.db-wal` 与 `databases/health.db-shm` 再还原 tar，核对 `md5sum`；最后覆盖装回 release 包（或按用户要求保留 debug 包）。
  6. 只读验证（点开页面、截图、返回、翻页）不改数据，不需要备份。
- **严禁清除数据**：不执行 `pm clear`、卸载重装、清除存储；模拟器里的用户测试数据（体重、当前眼镜等）保留。
- **截图**：`adb -s emulator-5554 shell screencap -p /sdcard/x.png` + `adb pull`；不要用 `exec-out > x.png`（PowerShell 会写坏二进制）。
- **输入数字**：软键盘会顶起弹层，每填一项先 `adb -s emulator-5554 shell input keyevent 4` 收键盘。
- 窄屏 / 大字号验证（`wm density`、`font_scale`）后**必须重置**。

## 4. 提交

- **一个需求一个提交**；已有未提交改动先单独提交，不与新需求混在一起。
- 提交前必须跑通 `:app:testDebugUnitTest :app:assembleRelease`。
- 提交信息用**中文**，前缀沿用 `feat:` / `fix:` / `chore:` / `docs:` / `build:`。
- 推送：首选 SSH 直推 `git -c core.sshCommand="ssh -o BatchMode=yes" push git@github.com:GitYue1001/HealthNote.git main`（`~/.ssh/config` 已配 ssh.github.com:443；仓库 2026-12-25 由 Heath-info 改名 HealthNote，旧地址 GitHub 自动重定向）；失败时改走 GitHub API（blob → tree → commit → PATCH ref）。推送后用 `git ls-remote` 核对远端 sha 与本地 `HEAD` 一致，并 `git update-ref refs/remotes/origin/main <sha>` 对齐远端引用。

## 5. 文档同步清单（功能 / 范围变化时同批更新）

- `README.md`：功能说明、目录结构、构建与产物路径、里程碑。
- `docs/健康管理App-需求与实现方案.md` **与**上级目录 `../健康管理App-需求与实现方案.md`（两份保持一致）。
- `preview/` 演示页（涉及交互/动画方案验证时）。
- `CHANGELOG.md`：每次交付记一段 `## <version>`（格式见下）。
- 开发日志 `.workbuddy/memory/YYYY-MM-DD.md`。
- 约定变化时更新本文件并同步工作区长期记忆 `MEMORY.md`。

## 6. CHANGELOG 格式

- 顶部 `# 更新日志`，随后按版本倒序；每版以 `## <version>` 起头（与 `versionName` 一致，不要改格式）。
- 正文写用户视角的更新内容，末尾附「升级：同一签名，可直接覆盖安装，数据不会丢失；要求 Android 8.0 及以上。」

## 7. 环境坑

- `JAVA_HOME` 必须指向 Android Studio 自带 jbr；`ANDROID_HOME=C:/Users/Yue/AppData/Local/Android/Sdk`。
- 模拟器 `emulator-5554`，AVD 同时只能跑一个实例；启动以后台任务方式直接跑 `emulator.exe`。
- Android 模拟器是 `user` 镜像，`adb root` 不可用；release APK 非 debuggable，`run-as` 只对 debug 包有效。
- 房间数据库：`/data/data/com.yue.health/databases/health.db`（`-wal`/`-shm` 同名）；DataStore：`files/datastore/health_prefs.preferences_pb`。
- 若 SSH 直推失败且 GitHub API 推送脚本不可用，按第 4 条重建：blob 上传 → 带 `base_tree` 建树 → commit → PATCH `refs/heads/main`，并用本地 `git update-ref` 对齐。
- `settings.gradle.kts` 的阿里云镜像仓库仅在 `CI != true` 时启用（本地构建走镜像；GitHub Actions 自带 `CI=true` 走官方仓库，避免海外访问镜像返回 5xx 中断插件解析）。

## 8. 暂不采用（以后需要时再议）

- 自动发版已由 `.github/workflows/release.yml`（`v*` tag 触发）实现，见 §2；暂不加入 `main` 每次推送出包 / PR 检查。
- 英文提交信息：沿用中文。
- 更换 release 签名密钥：1.15.1 起已从 `~/.android/debug.keystore` 切换为专用 release keystore（`HealthNote-keys/healthnote-release.jks`，凭证见同目录 `密钥信息.txt` + 备份 `C:\Users\Yue\HealthNote-keys-backup\`）；以后**不得再更换**签名密钥，丢了只能卸载重装丢数据。再换钥需用户明确要求。
