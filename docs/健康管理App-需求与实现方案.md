# 健康管理 App 需求与实现方案（v0.2）

> 定位：纯本地、无账号、隐私优先的个人健康记录 App。五大模块：女性生理周期（含经期提醒）、身体围度、验光与眼镜、体检报告归档（1.7.0 起关闭识别解析）、药品与过敏（1.8.0 起）。（早期规划的手环模块曾按 Health Connect 只读链路实现但未随发布交付，**已于 1.5.0 整体移除**——见 §5。）
> 已确认范围（2026-12-17）：仅 Android；新建独立 App；非小米手机 + 小米手环 10；无小米开放平台账号；做经期提醒。
> 因此手环数据只走 **Health Connect**，不做小米运动健康数据服务 SDK（仅限小米手机 HyperOS 4.0+ 且需开放平台审批）。
> 实现进度：**M0–M8 已实现**（M4 手环集成已于 1.5.0 移除；工程 `HealthNote/`，包名 `com.yue.health`；经期模块：CAL-1、月历/日历弹窗与全屏月份选择、标记开始/结束、记录编辑/删除、首次引导、周期与提醒设置、经期提醒；身体模块：字段化存储（7 项预设 + 自定义字段）、BMI / 腰臀比概览、指标卡、按天记录编辑与字段级校验、字段独立删除、首页长按拖动卡片排序、日历弹窗左右滑动切月、趋势页；验光与眼镜模块：验光记录 / 眼镜两张表、球镜绝对值 + 远视勾选、柱镜绝对值一律按负柱镜保存、步进 + 手输、当前佩戴唯一约束、验光记录带入、保存验光后一键生成眼镜草稿、删除验光保留眼镜；体检报告 PDF 模块 1.6.0 起提供导入加密与内置查看，**1.7.0 起改为归档模式**：按体检日期由早到晚排序、纯 PDF 浏览、双栏 PDF 对比（对比文件自选、每栏可更换）、报告卡片可编辑（日期/机构/备注），识别解析入口已关闭但存量代码与数据保留；1.8.0 已交付药品与过敏模块（药物/批次分离、有效期提醒、过敏记录、可选用药日志，底栏 5 Tab），187 个 JVM 单测通过；1.8.1 放宽批次日期输入（多种写法识别 + 日历图标直弹统一月历）；1.8.2 有效期日历的月份选择页放开未来月份/年份（与翻月、日期可选上界一致）；1.9.0 应用锁已实现（4 位 PIN 默认关闭由用户开启、Keystore AES-GCM 加密存储、离开即锁、可选生物识别、5 次错误 30 秒冷却持久化，未做防截屏），210 个 JVM 单测通过；1.9.1 修复 SAF 导入闪退（显式 fragment 1.9.2、biometric 1.4.0）、生物识别自动弹一次且失败 3 次/取消回退 PIN、锁屏遮挡应用内弹窗；1.9.2 体检卡片主标题改为体检日期、小字显示「机构 · 页数」与备注，生物识别自动触发改用 repeatOnLifecycle(RESUMED)+150ms 焦点等待修复快速切出返回偶发不弹）；1.10.0 新增「设置 → 数据与同步」：备份压缩包（backup.json + 解密后的 PDF，暂不加密）导出与覆盖恢复、WebDAV 同步（测试连接 / 上传 / 从云端恢复 / 立即同步冲突二选一 / 修改后 3 秒自动上传默认开启；密码 Keystore AES-GCM 加密存储）；1.10.1 曾扩充 Excel 模板填写说明；**1.11.0 按用户要求移除 Excel 导入导出**，并新增身体单项/全部记录弹层、经期记录卡（最近 2 条）与经期页设置齿轮、五页统一顶栏齿轮；**1.12.0** 多输入框表单回车改为「下一项」跳转（最后一项收起键盘），指标概览 BMI 旁显示状态标签（偏低 / 正常 / 偏高）与正常范围 18.5–23.9；**1.12.1** 修复填写验光 / 眼镜等表单时输入框被键盘遮挡（滚动容器 `imePadding()` 移到 `verticalScroll()` 之前）；**1.12.2** 身体趋势页「＋ 记录一次」按钮上移到趋势图下方，补录经期后可按实际时长延长结束日（距开始日不足 15 天时改为延长而非另起一次）；**1.13.0** 新增药品保存后直接进详情、新增批次数量默认 1、眼镜新增镜框尺寸（宽□鼻梁宽-镜腿长，DB v7）；**1.14.0** 记录入口收敛（眼镜主页两卡整卡点击、记录页新增置顶、经期主页整卡入口）；**1.15.0** 压缩 APK（PDFBox 改为 compileOnly 不打包、仅保留中文资源，8.21MB → 2.35MB）；**1.15.1** 切换专用 release 签名密钥（debug/release 同签名，旧调试签名版本首次需备份→卸载→重装→恢复）；**1.16.0** WebDAV 服务器设置收进「WebDAV 设置」弹窗，新增自定义 UA 与「Zotero 8」预设（`Zotero/8.0`）；**1.17.0** 底栏标签顺序可自定义与隐藏（设置 → 导航栏，拖动排序、开关隐藏、至少保留 1 个、恢复默认）；**1.17.1** 选中进行中经期的开始日时按钮改为「取消标记」（直接删除该条进行中记录，无二次确认；已结束记录行为不变）；**1.17.2** WebDAV 同步安全修复（同步基线与同步位置绑定、换位置后冲突二选一、自动上传与手动共用互斥锁并先查云端变化、原子上传、恢复本机备份后作废基线并重排经期提醒）；**1.18.0** 药品列表小字取消剂型改为「用途 · 用量」、新增用量字段并删除商品名（DB v7→v8）、详情页操作按钮上方新增「药物信息」卡、新增 MIT LICENSE；当前 278 个 JVM 单测通过。

---

## 0. 一页结论

1. **形态**：独立 Android 原生 App（Kotlin + Compose M3 + Room），底部 5 个 Tab（身体 / 经期 / 眼镜 / 体检 / 药品；手环模块已于 1.5.0 移除，见 §8），首页右上角设置齿轮。数据默认全部落本地；仅当用户主动配置 WebDAV 同步或导出时才会联网 / 写出文件（1.10.0 起）。
2. **模块 1（经期）**：纯手动。小米运动健康未公开预测公式，按它公开的输入项（最近经期开始日、平均周期、平均经期天数）和输出口径（经期 / 排卵日 / 排卵期 / 安全期）固化为规则集 **CAL-1**（§2.2），常量可调，上线前用样本逐日对照小米 App 校准。**包含经期提醒**（本地通知，§2.4）。明确标注「仅供参考，不能用于避孕」。
3. **模块 2（身体）**：纯手动，7 项预设字段（身高、体重、胸围、腰围、臀围、大腿围、小腿围）+ 用户自定义字段；字段间数据相互独立，可一次填写多项、也可单独删除某一字段某天的数据；按字段出趋势。
4. **模块 3（验光/眼镜）**：纯手动，两张表（验光记录、眼镜信息），支持一键带入、历史查询、设为当前佩戴。
5. **模块 4（手环）**：~~数据链路（2026-12-18 定稿）……授权引导页给出逐步指引。~~ **已于 1.5.0 移除**（2026-12-18 用户决定）：手环数据链路各方案（官方 App + 桥接模块需常驻 OPPO 健康；Gadgetbridge 需独占连接且手环 10 支持属实验性）体验成本均偏高，且小米专有指标（训练效果 / 训练负荷 / 恢复时长 / 元气值）任何链路都拿不到，故放弃手环集成，底栏回到 3 Tab。

---

## 1. 信息架构

```
底部导航：身体 │ 经期 │ 眼镜 │ 体检          设置（右上角）      默认进入「身体」（手环 Tab 已于 1.5.0 移除）
```

| Tab | 页面 |
|---|---|
| 身体 | 身体主页（指标概览）· 记录编辑 · 指标趋势 |
| 经期 | 经期主页（今日状态 + 图例 + 月历 + 标记开始/结束 + 历史）· 经期记录列表 · 周期与提醒设置 |
| 眼镜 | 眼镜主页（当前佩戴 + 历史）· 眼镜编辑 · 验光记录列表 · 验光编辑 |
| 体检 | 归档列表（按体检日期由早到晚）· 导入 · PDF 浏览 · PDF 对比（两栏，每栏可更换） |
| 设置 | 通知与提醒 · 关于与隐私 · 免责声明（「数据源与授权（Health Connect）」随手环模块于 1.5.0 一并移除） |

---

## 2. 模块一：女性生理周期

### 2.1 数据字段

**经期记录 `PeriodRecord`**

| 字段 | 类型 | 必填 | 规则 |
|---|---|---|---|
| id | INTEGER PK | 是 | 自增 |
| startDate | TEXT（ISO 日期） | 是 | 经期开始日；与已有记录的经期区间不得重叠，重叠时提示「合并为同一次 / 修改原记录」 |
| endDate | TEXT | 否 | 结束日；需 ≥ startDate，且 ≤ 下一次记录 startDate − 1；未填视为经期进行中或按平均经期长度展示 |
| flow | TEXT | 否 | `LIGHT` / `MEDIUM` / `HEAVY` |
| note | TEXT | 否 | ≤ 200 字 |
| createdAt / updatedAt | INTEGER | 是 | 毫秒时间戳 |

**周期设置 `CycleSettings`（单行）**

| 字段 | 默认 | 范围 | 说明 |
|---|---|---|---|
| cycleLength | 28 | 21–45 天 | 「我的周期长度」，AUTO 模式下仅在历史不足时兜底 |
| periodLength | 5 | 2–10 天 | 「我的经期天数」，用于预测经期段与无结束日时的展示 |
| cycleMode | AUTO | AUTO / MANUAL | AUTO = 按历史周期均值预测；MANUAL = 固定用 manualCycleLength |
| manualCycleLength | null | 21–45 天 | MANUAL 时必填 |
| reminderEnabled | false | 布尔 | 经期提醒开关；打开时申请通知权限并预约 |
| reminderDaysBefore | 1 | 0–3 天 | 预计经期开始前 N 天提醒；0 = 当天 |
| reminderTime | 09:00 | 本地时间 | 提醒时刻 |

### 2.2 计算规则 CAL-1

> 依据：小米运动健康「经期助手」的输入项是最近经期开始日、平均周期长度、平均经期天数，输出是经期、排卵日、排卵期（易孕期）、安全期，属于日历法。**官方未公开具体公式**，以下为与之口径一致的确定性规则，全部用 `LocalDate` 按自然日计算，四舍五入为普通取整。

记号：`L` = 最近一条经期记录的 startDate；`P` = periodLength；`C` = 预测周期长度。

| 规则 | 内容 |
|---|---|
| R1 周期 | 周期 = 相邻两次经期 startDate 之差（天）。 |
| R2 有效周期 | 21–35 天为有效周期，参与均值；36–60 天保留为历史、不参与均值；< 15 天视为误录/重复，保存时拦截；15–20 天不参与均值并提示不规律。 |
| R3 预测周期 C | AUTO：最近 `CAL_RECENT_CYCLES = 6` 个有效周期的算术平均，四舍五入；有效周期不足 2 个时用设置里的 cycleLength。MANUAL：manualCycleLength。 |
| R4 规律性 | 最近 3 个有效周期的（最大值 − 最小值）> `CAL_IRREGULAR_SPREAD = 7` 天，标注「周期不规律」，仍照常预测。 |
| R5 预测窗口 | 对第 k 个未来周期（k = 1…6，覆盖约半年）：下次经期首日 `N_k = L + k·C`；预测经期段 `[N_k, N_k + P − 1]`；排卵日 `O_k = N_k − 14`；排卵期（易孕期）`[O_k − 5, O_k + 4]`（共 10 天）；安全期 = 本周期窗口 `[N_{k−1}, N_k − 1]` 去掉「经期段」与「排卵期」后的日期。 |
| R6 当日状态优先级 | 实际经期 > 预测经期 > 排卵日 > 排卵期 > 安全期。实际记录永远覆盖预测。 |
| R7 未按时来潮 | 今日 > `N_1 + P − 1` 且仍未录入新经期：状态显示「经期推迟 n 天，请补录」，预测不再向后自动滚动；补录后以新记录为新锚点重算。 |
| R8 经期段展示 | 有 endDate 用实际；否则展示 `[startDate, startDate + P − 1]`，今日在其中显示「经期第 n 天」。 |
| R9 无记录 | 不展示任何预测，只显示首次引导。 |

**示例（28 天周期，P=5，L=12-01）**：N₁=12-29，排卵日 12-15，排卵期 12-10 ~ 12-19，前安全期 12-06 ~ 12-09，后安全期 12-20 ~ 12-28。
**示例（30 天周期，P=5，L=12-01）**：N₁=12-31，排卵日 12-17，排卵期 12-12 ~ 12-21，前安全期 12-06 ~ 12-11，后安全期 12-22 ~ 12-30。
**边界**：21 天短周期时 `N_k − 20` 可能早于经期结束日，用「集合相减」而非写死区间，自然得到空的前安全期，不会出现日期既算经期又算安全期。

**与小米对齐的校准方法**：把 `CAL_LUTEAL_DAYS = 14`、`CAL_FERTILE_BEFORE = 5`、`CAL_FERTILE_AFTER = 4`、`CAL_RECENT_CYCLES = 6` 提为常量；上线前准备 3 组样本（规律 28 天、规律 30 天、不规律）在小米运动健康里录入相同数据，逐日比对，差异只改常量不动结构。最可能与小米不一致的点是「均值取最近几个周期」，需实测确认。

### 2.3 页面结构与交互（参考小米运动健康「女性健康」页）

1. **经期主页**
   - 顶栏：居中标题「经期」，标题下方为月份下拉「2026 年 12 月 ▾」（点击进全屏月份选择页）；右上角 ⋮ 菜单：经期记录 / 周期与提醒设置。
   - 主卡片（白底大圆角）：
     - 顶部「今日」大字 + 一行状态文案（整块可点：点后选中今天并滑回今天所在月）：「处于经期第 n 天」/「预计处于经期第 n 天」/「预计今天是排卵日」/「预计处于排卵期第 n 天」（n 为排卵期第几天，1–10）/「处于安全期」/「预计经期已推迟 n 天，请补录」/ 无记录时「还没有经期记录」。
     - 分隔线 → 图例（4 项）：经期（实心粉圆）/ 预测经期（粉斜纹圆）/ 排卵日（实心琥珀橙圆，深墨字）/ 排卵期（青斜纹圆）。
     - 月历：周一至周日；**行数按当月实际周数（4–6 行，非闰年 2 月且 1 号为周一时为 4 行）**，首行前导空位填上月末尾日期、末行尾随空位填下月初日期；实际经期 = 实心粉圆白字；预测经期 = 粉斜纹圆；排卵日 = 实心琥珀橙圆 + 深墨字；排卵期 = 青斜纹圆；安全期 = 无底色数字；**非本月日期色块照常显示，数字换灰以区分**（经期为半透明白字、排卵日为半透明深墨字）。**选中日 = 墨色外圈**（默认选中今天）。
     - 月历左右滑动切换上 / 下月（初始范围 2015-01 ~ 2035-12；在月份选择页选了更早的月份会自动向前扩展），顶部月份文字跟随当前页；滑动只改显示月份、不改变选中日。点选邻月日期会跳到该月并选中该日。
     - 月份选择页（全屏）：左上 ← 返回、标题「选择月份」+ 当前显示月份；按年分组纵向滚动，年份粉色大字、4 列排 1–12 月；当前显示月为粉底圆形；未来月份整组置灰不可选（左右滑动仍可滑到未来月份看预测）；年份不设下限、可一直向上翻（未来年份到今年为止整组置灰不可选），打开时自动定位到当前显示月份所在年。
     - 分隔线 → 底部操作行：左侧仅保留选中日提示（选中日不是今天时显示小字「已选 12-05」），右侧胶囊按钮按状态显示「标记开始」「标记结束」或「取消标记」；原「记录经期」入口已移除。
   - 主卡片下方：一行小字（平均周期 28 天 · 平均经期 5 天 · 下次提醒 12-28 09:00）；「历史记录」卡片（起止日期、持续天数、流量，点击进编辑 / 删除）。
2. **选日期 → 标记开始 / 标记结束**（核心交互：先点日期格选中，按钮随所选日期与记录状态变化）

| 当前记录状态 | 所选日期 D | 按钮 | 行为 |
|---|---|---|---|
| 无进行中经期（所有记录都有结束日，或没有记录） | D 不在任何已记录经期内 | 标记开始 | 新建记录 startDate = D。若 D 晚于最近一条记录的结束日 → 新建进行中记录（endDate 为空）；若 D 早于最近一条记录 → 作为历史补录，endDate 自动取 min(D + P − 1, 下一条开始 − 1) |
| 同上 | D 落在某条已结束记录 [S, E] 内 | 标记结束 | 把该记录 endDate 改为 D（D = S 时为 1 天经期）；按钮上方提示「将把 12-01 的经期结束日改为 12-03」 |
| 有进行中记录（最新一条 endDate 为空，开始日 S） | D = S | 取消标记 | 删除该进行中的记录（无二次确认），提示「将取消 12-01 开始的经期标记」；仅进行中记录适用，已结束记录选中开始日仍按原规则修改结束日 |
| 有进行中记录 | D > S | 标记结束（主样式） | 该记录 endDate = D |
| 有进行中记录 | D < S | 置灰不可点 | 提示「进行中的经期从 12-01 开始，请选择之后的日期」 |
| 任意 | 「标记开始」会与已有记录重叠，或与相邻记录开始日间隔 < 15 天（R2） | 置灰不可点 | 提示具体原因 |

   - 点任意日期格即选中（墨圈移过去）；切月不改变选中日。
   - 每次标记后立即重算 CAL-1、刷新月历与「今日」文案，并重排提醒（§2.4）。
   - 撤销 / 修正：⋮ →「经期记录」→ 编辑（开始日、结束日、流量、备注）或删除（二次确认）；进行中的开始也可在记录列表里删除。
3. **经期记录列表**（⋮ 进入）：按开始日倒序；每条显示起止日期、持续天数、流量；点击进入编辑页（底部弹层：开始日期、结束日期、流量、备注），删除二次确认。
4. **周期与提醒设置页**（⋮ 进入）：周期长度、经期天数、自动/手动；经期提醒开关、提前天数（0–3 天）、提醒时间；通知权限未授予时显示「通知权限未开启」，点击跳到系统通知设置。
5. **首次引导**：无记录时主卡片显示「还没有经期记录」+ 引导填写「最近一次经期开始日 + 经期天数 + 周期长度（默认 28/5）」→ 保存后生成首轮预测，随后提示开启经期提醒。

**流程**：选中日期 → 按上表标记开始 / 标记结束 → 重算有效周期与 C → 刷新月历、图例与状态文案 → 重排提醒闹钟（§2.4）。

### 2.4 经期提醒

| 项 | 规则 |
|---|---|
| 触发 | 对 CAL-1 的 `N_1`（下一次预测经期首日）：提醒日 = `N_1 − reminderDaysBefore`，当日 `reminderTime` 发一条本地通知。 |
| 文案 | 提前 > 0 天：「预计 {MM月dd日} 来经期（还有 N 天）」；提前 0 天：「预计今天来经期」。点击通知打开经期 Tab。 |
| 实现 | `AlarmManager.setAndAllowWhileIdle`（非精确闹钟，不申请 `SCHEDULE_EXACT_ALARM`，最多延迟几分钟）→ `BroadcastReceiver` 校验后发系统通知并预约下一次；通知渠道「经期提醒」默认重要性。 |
| 去重 | 记录 `reminderFiredFor = N_1`；同一 `N_1` 只提醒一次；`N_1` 变化（补录/修改经期或设置）后重新预约。 |
| 重排时机 | 经期记录增删改、周期/提醒设置变更、闹钟触发后、开机（`BOOT_COMPLETED`）、应用更新（`MY_PACKAGE_REPLACED`）。 |
| 不提醒的情况 | 无任何经期记录；提醒时间点已过（不补发旧提醒）；`N_1` 已过（推迟中，交给状态卡「经期推迟 n 天，请补录」）；通知权限被关闭。 |
| 权限 | Android 13+ 运行时权限 `POST_NOTIFICATIONS`（开关打开时申请；被拒绝则开关回弹并说明）；`RECEIVE_BOOT_COMPLETED`（普通权限）。 |

---

## 3. 模块二：无法从手环读取的身体数据

### 3.1 数据字段

**字段定义 `body_field`（`BodyField`）**

| 字段 | 类型 | 说明 |
|---|---|---|
| id | Long | 自增主键 |
| presetKey | String? | 预设字段的稳定键（HEIGHT / WEIGHT / BUST / WAIST / HIP / THIGH / CALF）；自定义字段为 NULL |
| name | String | 显示名称（唯一，≤ 10 字） |
| unit | String | 单位（≤ 6 字符，自动字段：身高 cm、体重 kg、围度 cm） |
| minValue / maxValue | Double? | 预设字段的校验范围（自定义字段为空，仅校验 ≥ 0 且 ≤ 100000） |
| decimals | Int | 小数位 0–2（预设均为 1；自定义默认 1） |
| isPreset | Boolean | 是否预设（预设不可删除） |
| sortOrder | Int | 展示顺序（预设 0–6，自定义依次追加） |

**字段数值 `body_value`（`BodyValue`）**：`id`、`fieldId`（外键 → body_field.id，`ON DELETE CASCADE`）、`date`（yyyy-MM-dd）、`value`（Double）、`note`（≤ 200 字，可空）、`createdAt / updatedAt`；唯一键 `(fieldId, date)`。

**预设字段默认值**

| 字段 | 单位 | 范围 | 小数 |
|---|---|---|---|
| 身高 HEIGHT | cm | 80–250 | 1 位 |
| 体重 WEIGHT | kg | 20–300 | 1 位 |
| 胸围 BUST | cm | 20–200 | 1 位 |
| 腰围 WAIST | cm | 20–200 | 1 位 |
| 臀围 HIP | cm | 20–200 | 1 位 |
| 大腿围 THIGH | cm | 20–200 | 1 位 |
| 小腿围 CALF | cm | 10–100 | 1 位 |

**规则**
- **字段间数据相互独立**：每个字段每天最多一个数值（`(fieldId, date)` 唯一）；可以在同一次记录里一起填写多个字段，但修改 / 清空 / 删除某一字段只影响该字段当天的数据，不影响同一天的其他字段。
- 按天记录弹层：选定日期后自动带入该日期已有的各字段数值与备注；保存时逐字段比对——新填 / 修改的写入，被清空且原来有值的删除该字段当天数据；所有字段都为空时不允许保存。
- 至少填写一项数值，否则不允许保存；日期不能晚于今天。
- 预设字段不可删除；自定义字段可新增、删除，删除字段会级联删除该字段的全部历史数值（二次确认）；新增字段追加到列表末尾。
- 字段顺序由 `body_field.sortOrder` 决定（默认按预设顺序 身高→体重→胸围→腰围→臀围→大腿围→小腿围，自定义字段在后）：在身体主页**长按字段卡片拖动**调整（已录入实卡与未录入虚线卡均可拖）：长按约 0.5s 震动后卡片浮起（放大 1.05、半透明、投影）跟手；卡片网格为绝对定位 + 位移动画，拖动中按悬浮卡片中心所在格子**实时换位**，其他卡片平滑滑动让位（无占位虚影、无目标描边）；靠近列表上下边缘自动滚动；松手后悬浮卡片以 180ms 动画落回格子并按新顺序写库（`sortOrder` 重写为 0..n-1），首页指标卡、记录弹层、趋势页字段 chips 同步。拖动期间及松手后 400ms 内屏蔽卡片点击，避免误进趋势页；普通点击仍进入趋势 / 记录。字段管理页只负责增删，不再提供上下箭头。
- 派生指标不落库、UI 实时计算：BMI = 体重 ÷ (身高/100)²（1 位小数，1.12.0 起按显示值按中国成人标准判定 < 18.5 偏低、18.5–23.9 正常、≥ 24.0 偏高，概览卡显示状态标签与「正常范围 18.5–23.9」）；腰臀比 = 腰围 ÷ 臀围（2 位小数）；取预设「身高 / 体重」「腰围 / 臀围」字段各自最新值，缺字段则不显示。
- 每个字段的趋势只取该字段自己的数值，按日期升序连线。
- 数据库升级（v1→v2）：旧表 `body_measurement` 的 7 列拆到 `body_value`，同一天同一字段有多条时保留最新（id 最大）一条，然后删除旧表。

### 3.2 页面结构与交互

1. **身体主页**
   - 字段卡片（2 列网格，覆盖 7 项预设 + 全部自定义字段）：最新值 + 较上次变化（▲/▼ + 差值，颜色用中性色而非红绿，避免误读为涨跌好坏）+ 最近测量日期；未录入显示虚线卡「＋ 记录一项」。
   - 有身高和体重时，概览顶部显示 BMI（带状态标签与正常范围）/ 腰臀比；有记录时显示「近 30 天」迷你折线（优先体重）。
   - 右上「＋ 记录」；「全部指标」行右侧「管理字段」入口；点击已录入的卡片进入该字段趋势页。
2. **记录编辑弹层（按天）**：日期行 + 当前全部字段的数字输入框（占位符显示「上次：xx」；所选日期已有记录时带入原有数值并给出说明）+ 备注；清空某项后保存只删除该字段当天数据；保存前逐字段校验，错误红字显示在字段下方。日期选择为自绘月历弹窗，月历可左右滑动切换月份（也可点左右箭头、点选邻月补位日期跳月、点顶部月份打开与经期主页一致的全屏月份选择页，年份不限、可一直向上翻；行数按当月 4–6 行自适应；未来日期不可选）。
3. **字段管理页**：列出所有字段（名称、单位、小数位、「预设 / 自定义」标签）；预设不可删除，自定义字段可删除（二次确认，连同历史数据）；底部「＋ 新增字段」填写名称、单位、小数位（0/1/2），校验必填、长度、重名。首页排序在身体主页长按拖动完成。
4. **趋势页**：顶部字段切换 chips（含自定义字段）；范围 30 天 / 90 天 / 1 年 / 全部；折线图 + 数据点点击显示数值；下方历史列表（点击进入该日期编辑弹层；删除仅删除该字段当天数值，二次确认提示不影响其他字段）。

**流程**：保存 → 按字段增删改写库 → 主页卡片与对应趋势自动刷新（Room `Flow`）。

---

## 4. 模块三：验光与眼镜

### 4.1 数据字段

**验光记录 `RefractionExam`**

| 字段 | 单位 | 范围 / 规则 |
|---|---|---|
| id | — | 自增 |
| examDate | 日期 | 必填，不晚于今天 |
| leftSph / rightSph 球镜（度数） | D | 0 ~ 20.00（表单按绝对值输入、不带正负号），步进 0.25；默认按近视保存为负值，每眼可勾选「远视」按远视保存为正值 |
| leftCyl / rightCyl 柱镜（散光） | D | 录入填绝对值 0 ~ 10.00，步进 0.25；统一按**负柱镜**存储，轴位原样保留、不做正柱镜转置（正柱镜验光单需自行换算为负柱镜后录入） |
| leftAxis / rightAxis 轴位 | ° | 1–180 整数；对应眼 CYL ≠ 0 时必填，CYL = 0 时禁用置空；填 0 按 180 处理 |
| pd 双眼瞳距 | mm | 40–80，步进 0.5，必填 |
| leftPd / rightPd 单眼瞳距 | mm | 可选，20–45 |
| optometrist / org | — | 可选，验光机构或验光师 |
| note | — | 可选 |

**眼镜信息 `Glasses`**

| 字段 | 单位 | 范围 / 规则 |
|---|---|---|
| id | — | 自增 |
| name | — | 内部字段；卡片标题固定显示配镜日期（不可修改），不提供名称编辑 |
| purchaseDate | 日期 | 可选 |
| isCurrent | 布尔 | 仅一副为 true；设新当前时同事务清除旧的 |
| leftSph / rightSph / leftCyl / rightCyl / leftAxis / rightAxis / pd | 同验光记录 | 同规则；可带 leftPd / rightPd |
| refractiveIndex 折射率 | — | 预设 1.50 / 1.56 / 1.60 / 1.67 / 1.74，可选「其他」手填 1.40–1.90，步进 0.01 |
| weightG 重量（整副） | g | 0–100，2 位小数，必填 |
| frameMaterial / frameNote | — | 可选（镜架材质、品牌、型号） |
| sourceExamId | 外键，可空 | 来源验光记录；源记录删除时置空，眼镜保留 |
| note | — | 可选 |

### 4.2 页面结构与交互

1. **眼镜主页（当前佩戴）**
   - 当前眼镜卡片：标题直接显示配镜日期（如「2026年12月18日配镜」，不可修改，卡片内不再重复显示日期）；左眼 / 右眼两栏（度数、散光、轴位），下方一行：瞳距、折射率、重量、镜框尺寸；整卡点击进入眼镜记录列表，无「编辑」按钮。未设置当前且列表非空时，显示最新一副并标注「未设为当前」；完全没有眼镜时显示同尺寸占位卡、点击进入新增眼镜。
   - 最近验光卡片：紧接眼镜卡片下方，白色、与眼镜卡片同尺寸同结构（标题为最近一次验光日期，左右眼大号度数 + 散光/轴位，底部瞳距 · 单眼瞳距 · 机构 · 验光师）；整卡点击进入验光记录列表、无验光记录时点击进入新增验光，无「查看」按钮。
   - 「全部眼镜」不在眼镜主页内联展示，统一收进眼镜记录页；主页下方原有「验光记录」「眼镜记录」两个入口已移除。
   - 底部按钮：「＋ 新增眼镜」「＋ 新增验光」（直接进入新增验光页，不必先进验光记录列表）。
2. **眼镜编辑页**：不提供名称输入（标题固定为配镜日期）；左右眼数值输入（数字键盘，0.25 步进选择器 + 手输均可，单位后缀 D / °；球镜、柱镜均按绝对值填写；球镜由左右眼各带的「远视」勾选框决定正负（不勾选默认按近视保存），柱镜一律按负柱镜保存）、瞳距、折射率下拉、重量（最多 2 位小数）；顶部「从验光记录带入」→ 弹出验光历史选择器，选中后回填左右眼与瞳距（不覆盖已填的重量/折射率）。
3. **验光记录列表**：按日期倒序，每条显示日期、左右眼度数 / 散光 / 轴位、瞳距；新增按钮置顶（右上「＋ 新增」已移除），编辑 / 删除。
4. **验光编辑页**：日期、左右眼三组数值（球镜、柱镜均按绝对值填写；球镜由左右眼各带的「远视」勾选框决定正负（不勾选默认按近视保存），柱镜一律按负柱镜保存）、双眼瞳距（可选单眼）、机构、备注；保存后弹「是否据此新建一副眼镜？」。
5. **眼镜记录页**：顶栏返回 + 标题（右上「＋ 新增」已移除）；新增按钮置顶；列表卡片标题为配镜日期、度数摘要、瞳距/折射率/重量、当前标签；点击编辑，支持设为当前与删除二次确认。

**流程**：新增验光 → 保存 → 一键生成眼镜草稿（带入数据）→ 补填折射率/重量 → 保存并设为当前。

---

## 5. 模块四：展示从小米手环同步的数据（已于 1.5.0 整体移除，以下为历史方案存档）

### 5.1 接入结论

只走 **Health Connect**。链路：**小米手环 10 → 官方小米运动健康（云同步）→ 米系穿戴桥接·飞跃版（LSPosed 模块）→ Health Connect → 本 App**。
不采用小米运动健康数据服务 SDK（仅小米手机 HyperOS 4.0+ 且需开放平台审批）；国行小米运动健康不接入 Health Connect，Mi Fitness 国际版方案（路径 A）已确认弃用。手机条件：一加（ColorOS / Android 16，已 root），模块 hook 小米运动健康 / OPPO 健康（com.heytap.health）后经「Health Connect 中枢」写入。备选来源（白名单兼容）：Gadgetbridge（蓝牙直连，AGPL）、Notify、小米健康云同步类工具。

| 项 | 说明 |
|---|---|
| 系统要求 | Android 9+；Android 13 及以下需安装 Health Connect APK，Android 14+ 系统内置 |
| 用户侧前置（一次性） | root + LSPosed/Vector 框架；安装「米系穿戴桥接·飞跃版」并勾选作用域；官方小米运动健康开启「同步到云端」；模块内开启「Health Connect 中枢」写入（详见 §5.2） |
| App 侧授权 | 系统权限弹窗，逐项允许 |
| 延迟 | 手环 → 小米运动健康（云同步）→ 模块（约 30 分钟一次增量镜像）→ Health Connect → 本 App；需官方 App 完成过一次云端同步 |
| 数据保留 | Health Connect 原始细粒度数据保留约 30 天，本 App 必须定期同步并落库 |

### 5.2 用户侧开启步骤（写入 App「授权引导页」）

1. 官方 **小米运动健康** → 我的 → 设置 → 开启「**同步到云端**」，并让手环完成一次云同步（模块从云端取数）。
2. 安装 **米系穿戴桥接·飞跃版**（root + 支持 libxposed API 102 的框架，如 Vector），勾选作用域（com.mi.health / com.heytap.health 等）。
3. 模块内开启「**Health Connect 中枢**」写入（步数、心率、静息心率、血氧、带阶段睡眠；首次回填 90 天，之后增量，约 30 分钟冷却）。
4. 回到本 App「手环」Tab → 去授权 → 在系统弹窗中允许读取（含「允许读取以往数据」）。

> 若已授权但读不到数据：先确认官方 App 已云同步、模块镜像在跑（OPPO 健康 6.11.11+ 自带 HC 集成时模块自动停止镜像，数据直接经 OPPO 健康进 HC），再检查手环佩戴与共享开关。

### 5.3 展示的数据项与 Health Connect 权限

| 展示数据 | Health Connect 权限（AndroidManifest） | 读取的记录类型 |
|---|---|---|
| 步数 | `android.permission.health.READ_STEPS` | StepsRecord |
| 卡路里 | `android.permission.health.READ_ACTIVE_CALORIES_BURNED`、`android.permission.health.READ_TOTAL_CALORIES_BURNED` | ActiveCaloriesBurnedRecord / TotalCaloriesBurnedRecord |
| 运动距离 | `android.permission.health.READ_DISTANCE` | DistanceRecord |
| 心率 | `android.permission.health.READ_HEART_RATE` | HeartRateRecord（采样序列） |
| 静息心率 | `android.permission.health.READ_RESTING_HEART_RATE` | RestingHeartRateRecord |
| 血氧 | `android.permission.health.READ_OXYGEN_SATURATION` | OxygenSaturationRecord |
| 睡眠 | `android.permission.health.READ_SLEEP` | SleepSessionRecord（含 stages） |
| 运动记录（P1） | `android.permission.health.READ_EXERCISE` | ExerciseSessionRecord |
| 体重 / 体脂（可选，只读展示） | `android.permission.health.READ_WEIGHT`、`android.permission.health.READ_BODY_FAT` | WeightRecord / BodyFatRecord |

**接入要点**
- Android 15+ 后台读取加 `android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND`；读取 30 天前历史加 `android.permission.health.READ_HEALTH_DATA_HISTORY`（按目标版本与官方文档核对）。
- 必须有隐私政策页：`intent-filter` 声明 `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE`，系统授权页里点「隐私政策」能打开；上架 Google Play 需完成健康数据申报。
- 授权用 `PermissionController.createRequestPermissionResultContract()`，不是 `requestPermissions`。每次同步前 `getGrantedPermissions()` 检查，用户可能在系统设置里撤销。
- 处理 Health Connect 未安装 / 版本过旧（引导安装或更新）。
- 读不到数据时区分：未授权 / 已授权但无数据（引导检查小米运动健康共享开关与手环同步）。

### 5.4 本地缓存表

| 表 | 字段 | 唯一键 |
|---|---|---|
| `t_band_daily` | date PK、steps、distanceM、activeKcal、totalKcal、hrAvg/min/max、restingHr、spo2Avg/min、sleepTotalMin、sleepDeepMin、sleepLightMin、sleepRemMin、sleepAwakeMin、updatedAt | date |
| `t_band_hr` | id、ts、bpm | (ts, bpm) `INSERT OR IGNORE` |
| `t_band_sleep` | id、date、startTs、endTs、deepMin、lightMin、remMin、awakeMin | (date, startTs) |
| `t_band_workout` | id、sourceId、type、startTs、durationSec、distanceM、kcal、avgHr、maxHr | sourceId |
| `t_sync_state` | source PK、lastCursorTs、lastSyncAt、lastStatus、lastError | source |

### 5.5 同步策略

1. **接口**：`HealthConnectSource`：`availability()`（Available / NeedInstallHC / NeedUpdateHC / Unsupported）、`ensureAuthorized()`、`readDaily(...)`、`readSamples(...)`。
2. **首次全量**：步数 / 卡路里 / 距离 / 睡眠 / 血氧 / 静息心率拉 90 天；心率明细拉 30 天（Health Connect 原始数据只留约 30 天，必须尽早落库）。
3. **增量**：每次从 `lastCursorTs − 24h` 读到当前时间，靠唯一键幂等去重；成功后推进游标，并重算受影响日期的 `t_band_daily`。只统计「认可来源白名单」（米系穿戴桥接·飞跃版 / OPPO 健康 / Gadgetbridge / Notify / 小米运动健康）写入的记录，排除手机自身计步等本机来源；无认可来源数据时进入空状态，不用手机计步补数。
4. **触发**：进入手环页且距上次 > 5 分钟；下拉刷新；手动「立即同步」；WorkManager 周期任务 6 小时一次，失败指数退避。
5. **状态可视**：未授权 / 已授权无数据 / 同步中 / 同步成功（上次同步时间）/ 失败（原因 + 重试）。

### 5.6 页面结构与交互

1. **手环主页**
   - 顶部状态条：Health Connect 连接状态 + 上次同步时间 + 「同步」按钮；未连接时整条可点 → 授权引导页。
   - 今日概览卡片：步数（进度环对照目标值，默认 8000 可改）、活动卡路里、距离、最近心率、静息心率、血氧、睡眠时长。
   - 趋势区：指标 chips（步数 / 睡眠 / 心率 / 血氧 / 卡路里 / 距离），周 / 月切换，柱状或折线。
   - 睡眠卡：时长 + 深睡 / 浅睡 / REM / 清醒时长与分期条。
   - 运动记录列表（P1）：类型、开始时间、时长、距离、平均心率。
2. **授权引导页**：说明读取哪些数据、用途、如何撤销；展示 §5.2 的四步（官方 App 云同步 → 桥接模块 → HC 中枢 → 本 App 系统弹窗允许）；主按钮「去授权」；按实际状态显示已授权 / 无数据排查指引。
3. **空状态**：已授权但 3 天无数据 → 提示检查手环是否佩戴、官方 App 是否云同步、桥接模块镜像与 HC 中枢是否开启。

---

## 6. 实现方案

### 6.1 技术选型

| 层 | 选型 | 说明 |
|---|---|---|
| 语言 / UI | Kotlin 2.x、Jetpack Compose、Material 3 | 与 Screen-trace 同栈 |
| 导航 | Navigation Compose | 5 个 Tab |
| 数据库 | Room（Flow + 迁移） | 表多、聚合 SQL 多，Room 比手写 SQLite 省模板代码 |
| 偏好 | DataStore Preferences | 提醒设置与 `reminderFiredFor`、步数目标 |
| 图表 | Vico（Compose）或自绘 Canvas | 折线 / 柱状 |
| 本地通知 | AlarmManager + BroadcastReceiver + NotificationCompat | 经期提醒 |
| 后台 | WorkManager | 手环周期同步 |
| 时间 | java.time（minSdk 26 可直接用 LocalDate / LocalDateTime / ZoneId） | 避免时区/跨年问题 |
| SDK | minSdk 26，targetSdk 36/37，compileSdk 37 | 与现有工具链一致 |
| 后端 | 无 | 不登录、不上传；导出 / 导入 JSON 作为备份（P1） |

### 6.2 工程结构

```
app/src/main/java/com/<pkg>/health/
  core/db/            AppDatabase、Entities、DAOs、Converters
  core/design/        Theme、通用卡片/输入组件
  feature/cycle/      CyclePredictor（纯函数）、CycleRepository、CalendarScreen、CycleEditSheet、CycleSettingsScreen、ReminderScheduler、ReminderReceiver
  feature/body/       BodyRepository、BodyHomeScreen、BodyEditScreen、TrendScreen
  feature/optics/     OpticsRepository、GlassesHomeScreen、GlassesEditScreen、ExamListScreen、ExamEditScreen
  feature/band/       BandRepository、BandHomeScreen、AuthGuideScreen、BandSyncWorker
  data/health/        HealthConnectSource（availability / auth / read）
  MainActivity + AppNavHost
```

### 6.3 数据库与持久化汇总

- `period_record`（startDate 索引）、`cycle_settings`（单行 id=1）
- `body_field`（presetKey 唯一、name 唯一，预设字段种子）、`body_value`（`(fieldId, date)` 唯一索引、`date` 索引、fieldId 外键 `ON DELETE CASCADE`）；Room v2，含 v1→v2 迁移
- `refraction_exam`（examDate 索引）、`glasses`（isCurrent 索引，sourceExamId 外键 ON DELETE SET NULL）
- `t_band_daily`、`t_band_hr`、`t_band_sleep`、`t_band_workout`、`t_sync_state`
- DataStore：`reminderFiredFor`（ISO 日期）、`stepGoal`
- 所有业务表带 `createdAt / updatedAt`；删除均为硬删除（本地个人数据，不做回收站）。

### 6.4 关键算法实现

```kotlin
enum class DayType { ACTUAL_PERIOD, PREDICTED_PERIOD, OVULATION, FERTILE, SAFE }
data class DayMark(val date: LocalDate, val type: DayType, val cycleDay: Int, val note: String?)
data class CycleSummary(val days: List<DayMark>, val nextPeriodStart: LocalDate?, val avgCycle: Int, val avgPeriod: Int, val irregular: Boolean, val overdueDays: Int)

object CyclePredictor {
    const val LUTEAL_DAYS = 14
    const val FERTILE_BEFORE = 5
    const val FERTILE_AFTER = 4
    const val RECENT_CYCLES = 6
    const val IRREGULAR_SPREAD = 7

    fun predict(records: List<PeriodRecord>, settings: CycleSettings, today: LocalDate, range: ClosedRange<LocalDate>): CycleSummary
}
```

- 输入记录先按 startDate 排序；逐日遍历 `range`，每一天按 R5–R8 判定，输出 `DayMark` 列表 + 周期统计（平均周期、平均经期、是否规律、是否推迟、`nextPeriodStart` 供提醒使用）。
- 单测覆盖：28 天标准例、30 天标准例、21 天短周期（前安全期为空）、< 15 天误录拦截、36–60 天不参与均值、不规律判定、推迟提示、跨年、无记录。
- 该函数不依赖 Android，`feature/cycle` 可纯 JVM 测试。

### 6.5 经期提醒实现要点

- `ReminderScheduler.reschedule(context)`：读最近记录 + 设置 → `CyclePredictor` 取 `nextPeriodStart` → 若 `reminderEnabled` 且通知权限已授予，且（提醒日 > 今天）或（提醒日 == 今天 且 `reminderTime` 未过）→ `AlarmManager.setAndAllowWhileIdle(RTC_WAKEUP, triggerAt, PendingIntent(ReminderReceiver))`；否则取消已有闹钟。`PendingIntent` 用固定 requestCode + `FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`，重排即覆盖。
- `ReminderReceiver.onReceive` → 重新 `predict` 校验：`nextPeriodStart` 仍是预约的那一个且今日 == 提醒日 → 发通知（渠道「经期提醒」）→ 写入 `reminderFiredFor`；随后调用 `reschedule` 预约下一次。
- 重排调用点：经期记录 / 设置变更统一走 Repository 层调用；`BOOT_COMPLETED`、`MY_PACKAGE_REPLACED` 的 Receiver 内调用；时区/时间被修改可选处理（`ACTION_TIME_CHANGED`，P1）。
- 测试：单测 `ReminderTimeResolver`（纯函数：给定记录、设置、今天、当前时刻 → 返回应预约的时间戳或 null）；真机测：打开提醒 → 改系统时间到提醒前几分钟 → 到点收到通知；杀掉进程 / 重启后仍能提醒。

### 6.6 隐私与合规

- 纯本地存储、无账号、无后端；App 只在读取 Health Connect 时接触系统健康数据，不上传。
- 首次进入各 Tab 展示数据用途说明；Health Connect 权限可随时在系统设置撤销，App 每次同步前校验。
- 经期页固定展示：「预测基于历史记录，仅供参考，不能作为避孕或医疗依据」。
- 上架国内应用商店需隐私政策、权限使用说明（通知、Health Connect 读取）；Google Play 需健康数据申报（如发布）。

### 6.7 里程碑

| 阶段 | 内容 | 交付 |
|---|---|---|
| M0 | 工程骨架、Room、导航、设置页 | 可运行空壳（4 Tab） |
| M1 | 周期模块 + CAL-1 单测 + 经期提醒 | 经期 Tab 可用、通知能到 |
| M2 | 身体模块 | 身体 Tab 可用 |
| M3 | 验光与眼镜模块 | 眼镜 Tab 可用 |
| M4 | Health Connect 通道 + 手环页 | ~~手环 Tab 可用~~ 手环集成未随发布交付，已于 1.5.0 整体移除（存档见 §5） |
| M5 | 体检报告 PDF 模块（v1.6.0，见 §8.1） | ✅ 已交付：导入加密 / 内置查看 / 文本解析待确认 / 归一换算 / 比较矩阵；OCR 待后续版本 |
| M6 | 药品与过敏模块（v1.8.0，见 §8.2） | 药箱 Tab 可用 |
| M7 | 打磨 + 导出备份 + 应用锁（v1.8.0，见 §8.3） | 完整版 |

### 6.8 已确认与默认假设

已确认：仅 Android；独立新 App；非小米手机 + 小米手环 10；无开放平台账号；做经期提醒。

默认假设（有异议请直接说，否则按此执行）：
1. 包名暂定 `com.yue.health`，应用名暂定「健康手记」，均可改。
2. 提醒默认：提前 1 天、09:00；开关默认关闭，首次引导经期设置后提示开启。
3. 提醒只做「预计经期开始」一类；不做排卵期提醒、不申请精确闹钟权限。
4. 手环只走 Health Connect，不做小米 SDK、不做直接蓝牙连接；体重/体脂手环数据仅可选展示（P1），不写进模块二的手动记录。
5. 不登录、无后端、无云同步；备份导出（JSON）放 P1。
6. 经期预测常量按 §2.2 的默认值实现，小米 App 对照校准放在真机阶段由你确认。

---

## 7. UI 设计规范

**关键词**：温暖克制的「健康手账」。纸感浅底 + 白色大圆角卡片 + 墨色主按钮；颜色只用来标注状态和数据，不做装饰。

| 项 | 规范 |
|---|---|
| 主题 | Jetpack Compose Material 3；**关闭 dynamicColor**（固定品牌色，避免壁纸取色破坏经期/阶段的语义色）；浅色 + 深色两套 |
| 底色 / 卡片 | 浅色：暖米白底（约 `#FAF8F5`）、卡片 `#FFFFFF`；深色：`#141312` 底、`#1E1D1B` 卡片；卡片 1dp 暖灰描边，**不用阴影** |
| 主色与按钮 | 主按钮 / FAB 用「墨色」（`onSurface` 反色）胶囊按钮；主色不用于大面积铺底 |
| 语义色 | 经期 `#EE5A86`（实心圆，白字）、预测经期（同色 135° 斜纹圆）、排卵日 `#F29B38`（实心琥珀橙圆，深墨字 `#3D2600`）、排卵期 `#45BEDC`（斜纹圆，深墨字 `#0E2A33`），圆形色块内文字用对应反白 / 深墨字保证对比度；不规律 / 推迟提示用 warning 容器；身体图表用青绿 `#3F9A8C`；眼镜用蓝 `#4C7FC4`。斜纹用纯色条纹（非渐变装饰），图例与日期格同款样式；排卵日与排卵期同时拉开色相（橙 vs 青）和样式（实心 vs 斜纹） |
| 字体 | 系统默认字体；大数字 28–32sp / 500 且等宽数字（`tabular-nums`），页面标题 20sp，卡片标题 15sp，正文 14sp，辅助 12sp；最多两个字重 |
| 形状与间距 | 卡片圆角 20dp、内边距 16dp、卡间距 12dp、页面左右边距 16dp；输入框圆角 12dp；底部弹层顶部圆角 24dp；可点区域 ≥ 48dp |
| 图标 | Material Symbols Rounded，线性风格，24dp |
| 底栏 | 5 个图标 + 文字 Tab，顺序：**身体 / 经期 / 眼镜 / 体检 / 药品**，默认进「身体」（M1 时为 3 Tab，1.8.0 扩为 5 Tab）；选中项用本模块强调色；不用悬浮按钮遮挡内容 |
| 顶栏 | 各主页面共用 `HealthTopBar`：设置齿轮 48dp 点击区、24dp 图标，距右 8dp、距顶 8dp（统一坐标）；身体页「＋ 记录」放齿轮左侧；经期页标题居中、下方月份下拉；子页面返回箭头不变 |
| 动效 | 只保留必要动效：月历左右滑动跟手切月、趋势图入场绘制、页面切换；无弹跳、无炫光 |

**各屏要点**（示样见对话内 UI 图）
- **经期**：对齐小米运动健康「女性健康」页。顶栏居中「经期」+ 下方月份下拉「2026 年 12 月 ▾」，右上设置齿轮（1.11.0 起由 ⋮ 改为与其他页统一，点击进设置页；周期与提醒设置从设置页「经期提醒」进入）；点月份下拉进全屏月份选择页（参考小米「历史数据」：← 返回、标题、当前月份副标题、按年分组粉色年份大字 + 4 列月份、当前显示月粉底圆、未来月份置灰不可选）；白底主卡内依次为「今日」大字 + 状态文案、分隔线、四项图例（经期 / 预测经期 / 排卵日 / 排卵期，色点与日期格同款：实心粉圆、粉斜纹、实心琥珀橙圆、青斜纹）、月历（可左右滑动切月、行数按当月实际周数 4–6 行、首尾空位由邻月日期补满且色块照常显示数字换灰、选中日墨色外圈，默认今天）、分隔线、底部操作行（左侧仅保留「已选 M-d」提示，右侧胶囊按钮「标记开始」/「标记结束」）；主卡下方一行统计小字 + 「经期记录」整卡（最近 2 条，整卡点击进入完整记录页，1.14.0 起）。**不再用 FAB**，操作全部走底部按钮；规则见 §2.3 状态表。多输入框表单（含经期记录弹窗以外的各编辑页 / 弹窗）回车键为「下一项」，规则见 §8.6。
- **身体**：BMI / 腰臀比横条；2 列指标卡（最新值大号 + 较上次变化 + 日期，未录入虚线卡「＋ 记录一项」，长按卡片可拖动排序，标题下有小字提示）；点某指标卡（或该指标趋势页「＋ 记录一次」）只弹出该指标的记录弹层，右上「＋ 记录」弹出全部指标（1.11.0 起）；一张近 30 天迷你折线卡，点卡片进趋势页（chips 切指标 + 范围 + 大折线 + 历史列表）。
- **眼镜**：顶部两张同尺寸大卡——墨色「当前佩戴」主卡（标题为配镜日期，左右眼两栏大号度数 + 散光/轴位，底部一行瞳距 · 折射率 · 重量 · 镜框尺寸）与白色「最近验光」卡（同结构显示最新验光）；两卡整卡点击进对应记录页，无记录时点卡片直接新增，卡片上无「编辑 / 查看」按钮；不再内联全部眼镜列表；底部仅保留墨色胶囊「新增眼镜」「新增验光」。
- **手环**：（已于 1.5.0 移除，历史方案存档见 §5。）
- **编辑页**：统一用底部弹层或全屏表单；数字输入框右侧带单位后缀，度数/轴位/瞳距用步进 ± 按钮 + 手输；底部固定墨色「保存」按钮，校验失败在字段下方红字提示。

**可达性与边界**：所有状态色块配文字 / 图例；支持系统字体放大与深色模式；所有色值集中放 `core/design/Color.kt` 与 `Theme.kt`，不在页面里写死颜色。

---

## 8. 后续规划（2026-12-18 确认）

手环模块移除后新增两大模块与收尾项，分版本交付（一需求一提交，单测基线 91 条只增不减）。

### 8.1 体检报告 PDF 模块（v1.6.0 起，M5；v1.7.0 起为归档模式）

- **导入与存储**：SAF 选 PDF（免存储权限）→ SHA-256 查重 → 信封加密（Android Keystore 包封文件密钥 + 软件 AES-256-GCM）写入应用私有目录；记录文件名、哈希、导入时间、体检日期（手动填写）、机构、备注、页数（系统 `PdfRenderer` 读取）；原始 PDF 只在应用内打开，内置 `PdfRenderer` 渲染（缩放/拖动/翻页/跳页，体积增量 ≈0）；删除报告二次确认并连带删除 PDF 文件（存量指标行随外键级联删除）。
- **归档模式（v1.7.0 用户决定）**：关闭文本提取 / 指标解析 / 自动读日期，导入只做校验、查重、加密与落库；列表按体检日期由早到晚排序（日期必填用于排序）；点报告进入整页 PDF 浏览，不再有指标列表、手动添加、确认与解析提示。旧版解析代码、词典、比较矩阵纯函数与单测保留但界面入口已移除，存量报告与指标数据不删除。已知解析问题（体格检查跳过、跨行项目名、单边参考值、MCHC 等）随功能关闭不再修复，恢复解析时按当日开发日志定位。
- **报告信息编辑（v1.7.1）**：列表卡片提供「编辑」入口，可修改体检日期（必填，带日期选择器）、机构与备注；保存只更新记录，PDF 文件不变，列表按新日期重新归位，浏览页顶部信息同步刷新。导入入口统一收敛到底部「导入体检报告 PDF」按钮（右上角「＋」移除）。
- **列表卡片信息层级（v1.9.2）**：主标题为体检日期，小字第一行「体检机构 · 页数」（机构空则回退 PDF 文件名），有备注时小字第二行显示备注（单行省略）；右侧编辑/删除图标位置不变。
- **PDF 对比（v1.7.0；v1.7.1 调整）**：从浏览页点「对比」进入两栏原件对照，竖屏上下排列、横屏左右排列；进入时左栏=当前报告，右栏空置并自动弹出按体检日期排序的选择列表，由用户自选对比文件；每栏标题带体检日期 / 机构与「更换」按钮（自动排除另一栏已选），选中即替换本栏。例：先看 1 与 2，再把左栏换成 3 → 变成 3 与 2；两栏独立翻页 / 缩放 / 跳页。
- **本地 OCR**（ML Kit 中文 bundled）作为后续独立版本，禁止云端 OCR；当前归档模式下不做 OCR。

### 8.2 药品与过敏模块（v1.8.0 已实现，M6）

- **药物条目与批次分离**：Medication（名称/通用名/用途/用量/剂型/备注；1.18.0 删除商品名、新增用量，原「病症用途」统一称「用途」）+ MedicationBatch（数量/单位/有效期/购买日期/存放位置/提醒提前天数/备注），一药多批次；药箱按「已过期 / 临期 / 有效」分组，支持名称、通用名、用途、用量搜索；删除条目提示连带删除批次。底栏扩为 5 Tab（身体/经期/眼镜/体检/药品，药品暖橙 #C97A2B）；DB v5→v6 纯新增 4 张表（t_medication / t_medication_batch / t_allergy_record / t_medication_log）。
- **有效期提醒**：WorkManager 定期本地检查（无常驻服务）；临期默认提前 30 天可配置，过期也提醒；Android 13+ 按需申请通知权限，无权限时页面内引导；文案只提示「临近有效期/已过期」，不做用药建议。
- **过敏记录**：AllergyRecord（类型药物/食物/环境/其他、过敏原、反应类型、严重程度轻/中/重/过敏性休克史、确认时间、备注）；药物过敏与其他过敏分开筛选；重度置顶高亮并预留「紧急医疗信息卡」同步位；录入药物时与过敏原做简单字符串/别名匹配，命中给「可能相关过敏史，请自行核对」提示，不做医学判断、不自动禁止。
- **可选用药日志**：MedicationLog（批次/服用时间/剂量/备注），可选功能，不影响药箱主流程；后续可与生理周期症状、体检指标做关联视图。
- **日期输入柔性解析（v1.8.1）**：批次弹窗的有效期与购买日期由严格 `yyyy-MM-dd` 放宽为 `parseFlexibleDate`——支持 `yyyy-MM-dd`、`yyyy/M/d`、`yyyy.M.d`（月日可不补零）、`yyyyMMdd`（8 位纯数字），以及只到月的写法（`2026-03` / `202603` / `2026年3月`，按药盒习惯取该月最后一天）；两字段尾部新增日历图标，弹与其他模块一致的 `HealthDatePickerDialog`（有效期可选未来，购买日期只允许过去），原「选择日期…」文字按钮移除；解析失败给出可复制示例的错误提示。
- **有效期日历放开未来（v1.8.2）**：`MonthPickerScreen` 增加上限参数 `maxMonth`（默认 `todayMonth`，经期等旧调用不变）；`HealthDatePickerDialog` 在 `allowFuture=true` 时把今天+5 年作为上限传入，因此有效期日历的「选择月份」页可直选今天之后的月份与年份（与翻月/滑动上界一致），今天之后的日期也可选；购买日期（`allowFuture=false`）保持只能选过去。
- **隐私**：药品/过敏/体检数据属敏感数据；应用锁（生物识别/PIN）与数据库加密选项放 v1.8.0；提供用户主动触发的本地加密备份导出，不自动上传；不加广告、统计、推送 SDK。

### 8.3 收尾（M7）

- **应用锁（v1.9.0 已实现）**：默认关闭，由用户在「设置 → 安全」自行开启；4 位数字 PIN（固定长度，自绘数字键盘，输满自动校验，两次确认设置）；PIN 不存明文，用 Android Keystore AES-256-GCM 加密后存独立 DataStore 文件 `app_lock`；连续 5 次错误进入 30 秒冷却倒计时（计数与截止时间持久化，重启仍生效）；冷启动与切后台返回即锁（离开即锁），锁屏为不透明覆层、不销毁导航栈，解锁回到原页面，锁定时屏蔽返回键；可选生物识别解锁（BiometricPrompt，设备支持且已录入指纹/人脸时可开，锁屏前台自动弹一次，连续失败 3 次或取消回退 PIN，键盘指纹键可再试）；1.9.1 显式依赖 fragment 1.9.2 与 biometric 1.4.0，修复旧 fragment 1.2.5 与 activity 1.13 请求码不兼容导致的 SAF 导入闪退；锁定时不渲染应用内弹窗，解锁后恢复；PIN 无法找回，忘记只能清除应用数据。MainActivity 改继承 FragmentActivity；新增 `androidx.biometric:biometric:1.1.0` 与 `USE_BIOMETRIC` 权限（无运行时弹窗；当时仍无 INTERNET，1.10.0 起为 WebDAV 同步新增，见 §8.4）；数据库不变（v6）；按用户决定未启用防截屏（FLAG_SECURE）。新增 12 条纯逻辑单测（总 210 条）；APK 体积 +0.6MB 至约 8.6MB。
- 数据库整库加密：SQLCipher 约 +6~8MB，待评估后拍板；替代方案仅对导出文件加密（≈0）。
- 体检模块本地 OCR（ML Kit 中文 bundled）作为独立增强版本，体积影响在上届时再确认。

### 8.4 导出导入与 WebDAV 同步（v1.10.0 已实现，M8；Excel 已按用户要求在 1.11.0 移除）

用户决定（2026-12-19）：① 备份改为包含 JSON 与 PDF 的压缩包（JSON 含体检报告日期、机构、备注等元数据）；② 曾要求 Excel 不含 PDF、按覆盖导入并提供模板下载，**1.11.0 因填表规则过于复杂按用户要求整套移除**（xlsx 读写/校验/模板/界面入口与 17 条测试一并删除，备份压缩包与 WebDAV 不受影响）；③「修改后自动上传」开关默认打开；④ WebDAV 密码加密存在本机。**文件加密暂未实现**（备份压缩包、远端文件均为明文；后续再加口令加密）。

- **入口**：设置页新增「数据与同步」卡片（位于关于与隐私前），进入独立页面 `DataSyncScreen`（路由 `settings/data`，锁定时不渲染确认弹窗）。
- **备份压缩包（.zip，明文）**：`backup.json`（`format=healthnote-backup`、`formatVersion=1`、`appVersion`、`exportedAt` + 12 组实体：经期记录、周期设置、身体字段、身体记录、验光记录、眼镜、体检报告、指标、药品、药品批次、过敏记录、用药日志）+ `pdfs/report_<id>.pdf`（从加密库解密出的原 PDF）。导入为覆盖恢复：先校验 JSON，再对每份 PDF 重新加密落盘生成新 `pdfPath` 并清理不再引用的旧加密文件与缓存；缺 PDF 时保留元数据并提示。
- **Excel（已于 1.11.0 移除）**：v1.10.0–1.10.1 曾支持 11 张表（不含 PDF）的导出、模板下载与逐行校验覆盖导入；因填写规则复杂，1.11.0 删除 `XlsxCodec.kt`、`BackupExcel`、仓库与界面入口及对应单测。
- **WebDAV 同步**：HttpURLConnection + Basic Auth；远端单文件 `<服务器地址>/<远程目录>/healthnote-backup.zip`（默认目录 `HealthNote`）；`PROPFIND Depth 0` 取大小与 Last-Modified（失败回退 HEAD）作为签名；`MKCOL` 逐级建目录、`PUT` 上传、`GET` 下载；错误码映射中文提示。操作：保存并测试连接 / 上传到云端 / 从云端恢复（二次确认）/ 立即同步。立即同步按「上次同步时间、上次远端签名、上次本机变更时间」判断：均无变化 → 已是最新；仅本机变化 → 上传；仅远端变化 → 下载恢复；双方都变 → 冲突弹窗二选一「用本机覆盖云端 / 用云端覆盖本机」；本机从未同步且云端已有备份 → 冲突；远端被删 → 重新上传。
- **修改后自动上传（默认开启）**：`HealthApp` 向 Room `InvalidationTracker` 注册 12 张数据表的 Observer，写入后记录 `lastLocalChangeAt`，满足开关开启且地址非空时 3 秒防抖后自动上传覆盖云端（失败写入最近错误，不弹窗）；下载恢复期间以 `suppressTracking` 暂停监听并在结束后延时 350ms 复位，避免恢复触发回环。
- **密码存储**：`SecretCrypto` 使用 Android Keystore 独立别名 `healthnote_webdav_secret` 做 AES-256-GCM，密文（IV+密文 Base64）存 DataStore `health_prefs`；界面密码留空保存表示保持原密文；测试连接 / 同步时解密使用。
- **权限与隐私文案**：新增 `INTERNET`、`ACCESS_NETWORK_STATE` 与 `usesCleartextTraffic=true`（仅用于用户主动配置的 WebDAV 同步；界面对 http:// 明文传输有安全提示）；设置页隐私说明同步更新。数据库仍为 v6（仅新增 `BackupDao`，无结构变化、无迁移）。
- **Threading 坑（已修）**：网络调用必须在 IO 线程；`WebDavSync.uploadNow/downloadNow/syncNow` 与界面「测试连接」均切 `Dispatchers.IO`，否则 `NetworkOnMainThreadException`。
- 单测：1.10.0 曾新增 20 条（XlsxCodec / BackupExcel / WebDavPaths），1.10.1 新增 2 条模板测试；1.11.0 移除 17 条 Excel 测试、新增 3 条单指标弹层测试，总 **218 条**；1.10.1 versionCode 23，1.11.0 versionCode 24；APK 约 8.6MB。
- **后续**：备份内容加密（口令派生密钥 + AES-GCM，压缩包与远端同步覆盖）；SQLCipher 整库加密视体积再评估。
- **v1.17.2 重做**：同步基线与并发处理已重写（基线绑定同步目标、自动上传入锁并检查云端变化、原子上传），详见 §8.14。
- **v1.18.0 药品字段与详情页**：药品列表小字改为「用途 · 用量」、新增用量字段、删除商品名、详情页操作按钮上方新增药物信息卡，详见 §8.15。

### 8.5 界面调整（v1.11.0）

- **身体记录单项 / 全部两种弹层**：`BodyRecordEditSheet` 新增 `onlyFieldId`；点身体界面某个指标卡（未录入卡）或该指标趋势页「＋ 记录一次」时只显示并只提交该指标（标题「记录 · 指标名」），同天其它指标数据不受影响；仅首页右上角「＋ 记录」弹出全部指标（按天整体编辑语义不变）。纯函数 `bodySheetFields / bodySheetPrefill / bodySheetNote / bodySheetHasExisting / bodySheetBlankError` 承载筛选、预填、提示，新增 3 条单测。
- **经期记录卡**：日历下方统计小字后展示「经期记录」卡，由最近 3 条改为最近 2 条；点标题或「全部」进入完整经期记录页；经期页右上角 ⋮ 菜单移除（周期与提醒设置从设置页「经期提醒」进入）。
- **统一顶栏齿轮**：新增 `core/design/HealthTopBar.kt`，身体 / 经期 / 眼镜 / 体检 / 药品共用；设置齿轮固定 48dp 点击区、24dp 图标，距屏幕右侧 8dp、距顶部 8dp；身体页「＋ 记录」放在齿轮左侧，经期页居中标题 + 月份下拉、齿轮钉在右上同一坐标；子页面返回箭头不变。

### 8.6 输入体验与 BMI 状态（v1.12.0，v1.12.1 修复键盘遮挡，v1.12.2 趋势页按钮上移与经期结束日可延长）

- **回车「下一项」**：新增 `core/design/FormFocus.kt`（`FormFocusController` / `rememberFormFocus` / `bindField` / `FormFieldSpec` / `nextFormOrder`）。各表单按视觉顺序号注册输入框（可留空号）；回车调用 `next(order)`，跳到下一个已注册（可见且可用）的输入框并弹出键盘；已是最后一项则取消焦点并收起键盘。`PlainField`、`StepField`、`FieldInputRow` 新增可选 `formField` 参数，未传时保持原行为；原生 `OutlinedTextField` 用 `formField / formImeOptions / formImeActions` 接入。单输入框页面 / 弹窗（药品搜索、经期备注、PDF 跳页）不接入。
- **覆盖表单**：身体记录弹层（可见字段 0..n-1 → 备注 1000）、验光编辑（左眼 0–2 → 右眼 3–5 → 双眼瞳距 6 → 左右单眼瞳距 7–8 → 机构 9 / 验光师 10 / 备注 11；禁用轴位不参与，柱镜回车直接跳下一项）、眼镜编辑（左眼 0–2 → 右眼 3–5 → 瞳距 6–8 → 其他折射率 9 仅选「其他」时 → 重量 10 / 镜框宽 11 / 鼻梁宽 12 / 镜腿长 13 / 材质 14 / 品牌 15 / 备注 16）、药品编辑（名称 0 → 通用名 1 → 用途 2 → 用量 3 → 备注 4）、药物详情「记一次用药」（剂量 0 / 备注 1）与「批次」弹窗（数量 0 / 单位 1 / 有效期 2 / 购买日期 3 / 存放位置 4 / 备注 5）、过敏记录弹窗（过敏原 0 / 反应 1 / 确认时间 2 / 备注 3）、新增字段弹窗（名称 0 / 单位 1）、体检报告信息弹窗（日期 0 / 机构 1 / 备注 2）、数据与同步 WebDAV 设置弹窗（地址 0 / 用户名 1 / 密码 2 / 远程目录 3 / User-Agent 4）。弹窗 / 底部弹层内的表单在窗口内容 lambda 内创建控制器。
- **多行备注**：仍自动换行显示（最多 3–4 行），但回车不再插入换行：软键盘「下一项」触发 `onNext`，物理 / 输入法 KeyEvent 回车由 `Modifier.enterKeyAsFormAction` 拦截并执行跳转 / 收起。
- **跳转后自动滚动**：`FormFieldSpec` 增加 `BringIntoViewRequester` 与焦点回调；`bindField` 注册时一并登记滚动请求器，输入框通过 `Modifier.formField` 挂上 `bringIntoViewRequester + onFocusChanged`。`rememberFormFocus` 用 `LaunchedEffect(windowHeight, imeBottom, focusedOrder)` 在窗口 / 键盘尺寸变化或焦点切换时，延迟 160ms（避开键盘动画）对当前焦点项调用 `bringIntoView()`（仅焦点项不可见时才滚动）。**关键（v1.12.1 修复）**：滚动容器必须把 `imePadding()` 放在 `verticalScroll()` **之前**，让滚动容器 bounds 本身排除键盘区域；若 `imePadding` 写在 `verticalScroll` 之后，仅作为内容内边距、容器 bounds 仍是全屏，`bringIntoView` 会误判被键盘盖住的输入框「已可见」而不滚动。已覆盖验光编辑、眼镜编辑、身体记录弹层、新增字段、药品编辑、数据与同步 WebDAV；原本无滚动容器的 AlertDialog（记一次用药 / 批次、过敏、新增字段、体检报告信息）内容 Column 补 `verticalScroll + imePadding` 且顺序正确。
- **BMI 状态**：`BodyModels.kt` 新增 `BMI_NORMAL_RANGE = "18.5–23.9"`、`enum BmiLevel`（偏低 / 正常 / 偏高）与 `bmiLevel(bmi)`，先四舍五入到 1 位小数再比较（与 `formatBmi` 显示一致；WS/T 428-2013 中国成人标准）。概览卡 BMI 标签行：标题右侧胶囊标签（正常 = 身体青绿 `BodyTeal`，偏低 = 蓝 `OpticsBlue`，偏高 = 暖橙 `MedAmber`，底色 16% 透明度）；有 BMI 时第三行改为「正常范围 18.5–23.9」，无身高体重时保持「--」与「需记录身高和体重」、不显示标签；腰臀比块不变。
- 单测：新增 `BodyModelsTest.bmi_level_follows_china_adult_standard_on_displayed_value`（18.4 / 18.5 / 23.9 / 24.0 边界与 18.46→18.5、23.94→23.9、23.96→24.0 显示一致性）与 `FormFocusTest` 3 条（顺序前进、跳过未注册项与空号、单项 / 未知项无边），总 **222 条**；1.12.0 versionCode 25，1.12.1 versionCode 26（修复键盘遮挡，单测数量不变）。
- **v1.12.2 趋势页按钮上移**：`BodyTrendScreen` 的「＋ 记录一次」由 `LazyColumn` 末尾移到趋势图卡片之后、历史记录标题之前，独立于 `history.isNotEmpty()` 判断，无记录时也可补记。
- **v1.12.2 补录经期可延长结束日**：`CycleMarkPlanner.decide` 的「标记结束」区间由 `[开始日, 当前结束日]` 扩到 `[开始日, min(开始日 + MIN_RECORD_GAP − 1 = 14 天, 下一条开始日 − 1 天)]`。补录时系统按设置自动定结束日（开始日 + 经期天数 − 1）；此前实际结束日晚于自动结束日的日期会被当成另起一次经期、以「与上一次经期开始日间隔不足 15 天」拦截，现在改为延长这一条的结束日（按钮亮「标记结束」，文案「将把 M-d 的经期结束日改为 M-d」）。距开始日满 15 天仍走新建；区间上限受下一条开始日收紧，不会与前一条重叠。更新 `CycleMarkPlannerTest` 2 条旧断言（间隔不足→延长），新增 4 条（自动结束日之后延长、14 天边界、15 天另起、有下一条时上限收紧），总 **226 条**；1.12.2 versionCode 27。


### 8.7 药品与眼镜录入体验（v1.13.0）

- **新增药品保存后直接进详情**：`MedEditScreen` 新增 `onSaved(Long)` 回调；`AppRoot` 对 `medicationId=0`（新增）导航到 `med/detail/{id}` 并 `popUpTo("med/edit?medicationId=0") { inclusive = true }`，返回不会回到已保存的编辑页；编辑已有药品仍走原 `onBack()`。
- **新增批次数量默认 1**：`BatchEditDialog` 新建批次时数量框由空改为 `1`，编辑旧批次仍回填原数量；单位、有效期、购买日期等其余字段不变。
- **眼镜镜框尺寸**：`GlassesEntity.frameParams` / `Glasses.frameParams` 保存 `x□y-z` 字符串（x=镜框宽、y=鼻梁宽、z=镜腿长，单位 mm，例 `52□18-145`）。`GlassesEditScreen` 在重量下方加三个选填输入框，中间固定 `□` 与 `-`，提示「如 52□18-145」；回车顺序改为重量 10 → 镜框宽 11 → 鼻梁宽 12 → 镜腿长 13 → 材质 14 → 品牌 15 → 备注 16。`OpticsModels` 新增 `acceptFrameNumber` / `frameNumberError` / `formatFrameParams` / `splitFrameParams`：每格只收 1–999 正整数或留空，三格全空存 `null`，只填部分时保留分隔符（如 `52□-145`）。展示在眼镜主页当前佩戴大卡 meta 末尾（「镜框 52□18-145」）与眼镜记录列表副标题；`BackupJson` 导出 / 恢复同步该字段。数据库 v6 → v7 增加 `MIGRATION_6_7`（`ALTER TABLE glasses ADD COLUMN frameParams TEXT`），老数据为 `NULL`，升级不丢数据。
- 单测：新增 3 条镜框尺寸纯函数测试（拼接 / 拆分、空值、输入与范围校验），总 **229 条**；1.13.0 versionCode 28。

### 8.8 记录入口收敛（v1.14.0）

- **眼镜主页整卡点击**：`OpticsScreen` 的 `RxBigCard` 去掉 `actionText` / `onAction`，改为整卡 `onClick`——当前佩戴卡进眼镜记录页（无眼镜时占位卡进新增眼镜），最近验光卡进验光记录页（无验光时进新增验光）；主页下方「验光记录」「眼镜记录」两个按钮移除，只保留底部两个新增药丸按钮；`AppRoot` 去掉 `onOpenGlassesEdit` 传参。
- **记录页新增按钮置顶**：`ExamListScreen` / `GlassesListScreen` / `CycleRecordListScreen` 的「新增」按钮从 LazyColumn 末尾移到首项；两个眼镜记录页顶栏去掉右上「＋ 新增」，避免同页两个新增入口。
- **经期主页精简**：`CycleScreen` 删掉标记按钮旁的「记录经期」文字入口（保留「已选日期」提示），「经期记录」标题与最近两条记录合成单张整卡点击进完整列表，并去掉原右侧「全部」字样。
- 单测保持 **229 条**；1.14.0 versionCode 29。

### 8.9 APK 体积压缩（v1.15.0）

- **背景**：解析入口自 1.7.1 起关闭，但 `pdfbox-android` 仍以 `implementation` 引入，APK 内约 5.78 MB 为运行期用不到的 PDFBox 资源（`org/bouncycastle/**` 约 4.15 MB，`assets/com/tom_roush/**` 字体 / CMap 约 1.63 MB）。
- **依赖改为 compileOnly**：`app/build.gradle.kts` 中 `pdfbox-android` 由 `implementation` 改为 `compileOnly` + `testImplementation`；解析源码 `PdfTextExtractor` 与 `LabModels` 存量代码、单测均保留，R8 自动剔除不可达引用（dex 中 PDFBox / FontBox / BouncyCastle 引用为 0）。恢复解析功能时改回 `implementation` 并恢复 `PdfTextExtractor.init` 调用。
- **资源精简**：`androidResources.localeFilters += "zh-rCN"` 只保留中文语言资源（默认 `values` 始终保留）；`packaging.resources.excludes` 排除 `.version` 标记、`.kotlin_module`、`app-metadata.properties`、`version-control-info.textproto`、`DebugProbesKt.bin`、`kotlin-tooling-metadata.json`；保留 `META-INF/services` 与现有 4 个 ABI（每 ABI 仅 ~66KB）。
- **结果**：release APK 8.21 MB → **2.35 MB**（-71%；`classes.dex` 约 3.8 MB 未压缩，包内压缩后约 2 MB，其余为 `resources.arsc`、`res` 与 `lib`）。功能、数据库、备份格式均无变化。
- 单测保持 **229 条**；1.15.0 versionCode 30。

### 8.10 专用 release 签名密钥（v1.15.1）

- **背景**：1.15.0 及更早版本复用 `~/.android/debug.keystore`（公开口令、工具自动生成），存在丢失 / 被重生成后无法覆盖升级的风险；决定切换专用 release keystore。
- **密钥**：仓库外 `HealthNote-keys/healthnote-release.jks`（PKCS12，别名 `healthnote`，RSA 2048，SHA384withRSA，有效期 36500 天至 2126-12-01，`CN=HealthNote, O=Yue, C=CN`），证书 SHA-256 `86:9A:02:D0:BA:2E:87:AD:8E:F3:E1:42:E5:95:D5:E4:68:D3:87:A1:09:A1:12:C5:04:B1:A8:FE:BD:9E:84:41`；口令见同目录 `密钥信息.txt`；备份副本 `C:\Users\Yue\HealthNote-keys-backup\`，另需用户自存云盘 / U 盘。密钥与口令不进仓库。
- **构建配置**：`app/build.gradle.kts` 删除 `signingConfigs.local`，新增 `release` 签名配置，从本机 `local.properties`（已在 `.gitignore`）读取 `healthnote.release.storeFile / storePassword / keyAlias / keyPassword`，缺失或文件不存在直接报错不回退；`debug` 与 `release` 两个 buildType 共用该签名（debug 仍 debuggable、不混淆）。
- **迁移**：1.15.0 及更早版本为旧调试签名，无法覆盖安装 1.15.1——需先导出备份、卸载旧版、安装 1.15.1、导入备份；1.15.1 起同一签名可持续覆盖安装。`CHANGELOG.md` 1.15.1 段已写明。
- 功能、数据库、备份格式与 1.15.0 相同；单测保持 **229 条**；1.15.1 versionCode 31。
- **自动发版**：新增 `.github/workflows/release.yml`，由推送 `v*` tag 触发：校验 tag 与 `appVersionName` 一致 → 用仓库 Secrets 的 `RELEASE_KEYSTORE_BASE64` 还原密钥并写 `local.properties` → 跑单测 + `assembleRelease` → 校验 APK 包名 / 版本 / 证书 DN 与 SHA-256 → 提取 `CHANGELOG.md` 对应版本段生成 Release 正文并上传 APK；缺 Secrets、缺日志段或校验不符直接失败。四个 Secrets：`RELEASE_KEYSTORE_BASE64`、`RELEASE_KEYSTORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD`。

### 8.11 WebDAV 设置弹窗与自定义 UA（v1.16.0）

- **WebDAV 设置弹窗**：`DataSyncScreen` 的 WebDAV 卡片不再直接展开服务器地址 / 用户名 / 密码 / 远程目录输入框，改为一行「WebDAV 设置」（副标题 `url.ifBlank { "未配置服务器" }`，单行省略）；点击弹出 `WebDavSettingsDialog`（`AlertDialog`），内含 服务器地址 / 用户名 / 密码 / 远程目录 / User-Agent 五个 `PlainField` 与底部「取消」「保存并测试连接」。原卡片上的「保存并测试连接」移除；卡片保留「修改后自动上传」开关、`上传到云端 / 从云端恢复 / 立即同步`、上次同步、最近错误与安全提示。
- **弹窗交互**：表单控制器 `rememberFormFocus()` 在 `AlertDialog` 的 `text` lambda 内创建，回车顺序 0 服务器地址 → 1 用户名 → 2 密码 → 3 远程目录 → 4 User-Agent；内容容器 `Column(Modifier.imePadding().verticalScroll(...))`（`imePadding` 在 `verticalScroll` 之前）；地址为空 / 非 `http://` / `https://` 时在地址框下给出错误并拦截保存；密码留空保持原密文。保存动作关闭弹窗、写入配置（`saveConfig`）并在 IO 线程 `testConnection()`，结果显示在页面顶部状态条。
- **自定义 UA**：`WebDavConfig.userAgent: String = ""`；`WebDavClient.open()` 使用 `WebDavUserAgents.resolve(config.userAgent)` 设置 `User-Agent` 请求头。`WebDavUserAgents`（纯函数对象）：`DEFAULT = "HealthNote/1.10"`（留空或仅空白时使用，保持原有行为）、`ZOTERO_8 = "Zotero/8.0"`、`resolve(custom) = custom.trim().ifBlank { DEFAULT }`。弹窗 UA 输入框下方提供「Zotero 8」按钮，点击把 UA 输入框直接设为 `Zotero/8.0`（可继续手动修改）。
- **持久化**：`SettingsStore` 新增 `WEBDAV_UA`（DataStore key `webdav_ua`）与 `getWebDavUa()`；`setWebDavConfig(..., ua: String = "")` 同时保存 UA；`WebDavSync.loadConfig` 与弹窗 `currentConfig` 均带上 UA，测试连接 / 上传 / 下载 / 自动上传全部生效。老用户未存过 UA 则读出空串 → 默认 `HealthNote/1.10`。
- 单测：新增 `WebDavUserAgentsTest` 4 条（空 / 空白回退默认、自定义去首尾空白、Zotero 8 预设解析、`WebDavConfig` 默认 UA 为空），总 **233 条**；1.16.0 versionCode 32。

### 8.12 底栏标签自定义顺序与隐藏（v1.17.0）

- **需求**：导航底栏的标签顺序由用户自己定，也可以隐藏不用的标签；设置页新增「导航栏」卡片（位于「提醒与数据源」与「安全」之间），副标题实时显示「当前可见标签 · 已隐藏：…」，点击进入「底栏导航」设置页。
- **数据模型**：`core/data/NavBarConfig.kt`（纯数据 + 纯函数）：`order` 为全部标签 id 的完整排列（含被隐藏的，保留相对位置）；`hidden` 为隐藏集合；`visible = order.filter { it !in hidden }`；`DEFAULT_ORDER = [body, cycle, optics, lab, med]`；`move(from, to)` 换位、`setVisible(id, shown)` 显隐（隐藏时拒绝隐藏最后一个可见标签）、`parse(orderRaw, hiddenRaw)` 从逗号分隔字符串恢复（丢弃未知 / 重复、补齐缺失、忽略未知隐藏项、全隐藏时回退显示第一个）。
- **持久化**：`SettingsStore` 新增 `navBarConfig: Flow<NavBarConfig>` 与 `saveNavBarConfig()`，DataStore key `nav_bar_order`、`nav_bar_hidden`（本机偏好，不随备份 / WebDAV 同步迁移）；老用户未设置时读出默认全显示。
- **底栏导航设置页**：`feature/settings/NavBarSettingsScreen.kt`：说明文案 + 一张 `HealthCard` 顺序列出 5 个标签，每行从左到右为拖动手柄（`Icons.Rounded.DragHandle`，`detectDragGestures` 拖动，越过半行高即与相邻标签换位，拖动中该行 `graphicsLayer.translationY` 跟手 + 阴影浮起；行用 `key(tab.route)` 保证换位时手势不中断）、标签图标（原强调色，隐藏时降透明度）、标签名（隐藏时变灰）、Switch（显示 / 隐藏；仅剩 1 个可见标签时禁用关闭）；底部「恢复默认」按钮（默认顺序并全部显示）；本地状态先同步更新界面再异步落库。
- **AppRoot 集成**：启动先读取 `navBarConfig` 再渲染 `NavHost`；`startDestination = remember { 第一个可见标签.route }` 固定首次值，之后调整顺序不会重建导航图 / 丢返回栈；底栏只渲染 `visibleTabs`（按配置顺序，选中高亮仍用各标签强调色）；配置在设置页修改后，若返回的 Tab 已被隐藏则自动切到第一个可见标签（`lastTabRoute` + `redirectOnReturn`）；经期提醒通知深链仍可直达隐藏的经期页（此时底栏无选中项，不影响手动切换可见标签）。
- **单测**：新增 `NavBarConfigTest` 13 条（默认值、自定义顺序与隐藏、未知 / 重复 id 丢弃、缺失补齐、全隐藏回退、逗号空白处理、换位、首尾移动、换位保留隐藏集合、越界 / 原地不动不生效、隐藏与显示、拒绝隐藏最后一个、未知 id 无操作），总 **246 条**；1.17.0 versionCode 33。

### 8.13 进行中经期选中开始日改为「取消标记」（v1.17.1）

- **需求**：选中「标记开始」的那一天时，不再按 1 天经期「标记结束」，而是提供「取消标记」撤销这次标记。用户确认：只对进行中的记录生效；无需二次确认。
- **决策**：`MarkDecision` 新增 `Cancel(recordId, startDate, hint)`，`actionLabel = "取消标记"`；`CycleMarkPlanner.decide` 在「有进行中记录」分支里 `selected == ongoing.startDate` 时返回 `Cancel`，提示「将取消 M-d 开始的经期标记」；`D > S` 仍为 `End`，`D < S` 仍置灰；已结束记录（含 1 天经期）选中开始日保持原逻辑（修改结束日 / 提示已是结束日）。
- **交互**：`CycleScreen` 处理 `Cancel` 时直接调用 `vm.deleteRecord(recordId)`（复用仓储 `deleteRecord`：删记录 + 重排提醒），无确认框；月历、今日状态、统计与记录卡随数据流即时刷新。
- **单测**：更新 1 条（进行中选中开始日：`End` 1 天 → `Cancel`），新增 2 条（已结束记录选中开始日仍改为 1 天；1 天已结束记录选中开始日仍置灰），总 **248 条**；1.17.1 versionCode 34。

### 8.14 WebDAV 同步安全修复（v1.17.2）

- **根因**：同步基线（`lastSyncAt` / `remoteSig`）与「同步目标是谁」未绑定——换服务器 / 远程目录只写 url/dir，旧基线继续生效，`syncNow` 判「仅远端变化」即直接下载覆盖本机；自动上传不入互斥锁、上传前不查云端变化，且基线时间取「上传完成时刻」，会吞掉上传期间的本机改动；上传直接 PUT 覆盖正式文件；本机 zip 恢复未纳入同步互斥与基线作废，恢复后 3 秒又被自动传上云，且不重排经期提醒。
- **纯函数策略**：新增 `WebDavSyncPolicy`：`targetKey(url, dir, user)`（scheme/host 小写、去尾斜杠、目录去首尾斜杠）、`normalizeUrl` / `normalizeHost`、`decide(...)`（立即同步决策表：无基线 / 换目标 / 旧版遗留基线 / 正常基线的上下行与冲突）、`decideAutoUpload(...)`（UPLOAD / SKIP_NOT_DIRTY / SKIP_NO_BASELINE / SKIP_REMOTE_CHANGED）、`shouldRecordBaseline`、`conflictMessage`。旧版遗留基线（`syncTarget` 为空串）在云端签名未变且本机有改动时上传，云端签名变了则弹冲突，不自动下载。
- **同步目标与基线**：`SettingsStore.getWebDavState()` 一次性读取配置与基线；新增 DataStore key `webdav_sync_target`，`setWebDavLastSync(at, remoteSig, targetKey)` 一并写入；新增 `resetWebDavBaseline()`（清 `last_sync_at` / `remote_sig` / `sync_target` / `last_error`）与 `clearWebDavPassword()`。
- **改配置入口**：`DataSyncScreen` 保存设置改调 `WebDavSync.saveConfig(...)`（在互斥锁内）：取消待执行的防抖；同步目标变化 → 重置基线；更换主机（`normalizeHost` 变化）且密码留空 → 清掉旧密码密文，避免把旧密码发给新主机；保存并测试连接后提示「已更换同步位置，同步状态已重置」；密码是否已保存按密文是否为空刷新。
- **并发与基线时间**：`onLocalDataChanged` 只记 `lastLocalChangeAt` 后重启防抖计时器，防抖到期另起独立协程执行上传（新改动取消计时器不会打断正在进行的上传）；`autoUpload` 与 `uploadNow / downloadNow / syncNow / saveConfig / withLocalRestore` 共用同一把 `Mutex`；手动操作开始前取消待执行防抖。上传类操作的基线时间取「快照开始时刻」，写基线前用 `shouldRecordBaseline` 校验目标未变。
- **自动上传**：锁内重读状态，先 `metadata()` 查云端再走 `decideAutoUpload`；`SKIP_NO_BASELINE` / `SKIP_REMOTE_CHANGED` 写 `lastError` 提示用户手动「立即同步」。
- **恢复路径**：`suppressTracking` 由布尔改为 `AtomicInteger` 计数 + `ignoreLocalChangesUntil` 静默窗口（恢复成功后 1 秒内的迟到 Room 失效回调也不算新改动）。`downloadLocked` 基线记下载响应头元信息（`DownloadedBackup.meta`，即实际导入那一版），不再用下载后再查的 PROPFIND。本机 zip 恢复统一走 `WebDavSync.withLocalRestore { repo.importZipFrom(uri) }`：持锁、抑制自动上传、成功后重置基线。`BackupRepository.importZipBytes` 成功后清 `reminderFiredFor` 并 `ReminderScheduler.reschedule(app)`。
- **原子上传与签名归一**：`WebDavClient.upload` 先 PUT 到 `healthnote-backup.uploading.zip`（`WebDavPaths.tempFileUrl`，保留 `.zip` 后缀以兼容数据胶囊等「只允许上传 .zip/.prop」的网盘），成功后 `MOVE` 到正式文件名（`Destination` + `Overwrite: T`）；MOVE 返回 401/507 直接报错，其余非 2xx 视为服务器不支持，DELETE 临时文件后降级直传正式文件。临时文件 PUT 返回 400/403/405/415 时同样 DELETE 临时文件并降级直传正式文件；401 与网络错误直接报。`WebDavException` 携带 `httpCode` 供降级判断；PUT 401 提示「认证失败（用户名或密码错误）」，403 提示「无权写入，或被服务器拒绝（403）；部分网盘仅允许上传 .zip 等指定文件类型」。
- **数据胶囊实测（v1.17.2）**：`https://data.cstcloud.cn/dav` 只允许 PUT `.zip` / `.prop`，原临时文件名 `healthnote-backup.zip.uploading` 被 403 拒绝且被误报为认证失败；改用 `.uploading.zip` 后原子上传可用。上传完成后统一用 `metadata()` 取签名（查不到时长度 + 时间兜底）。
- **HTTP 客户端改用 OkHttp（v1.17.2）**：模拟器验证发现 Android 自带 HttpURLConnection 会拒绝标准方法之外的 PROPFIND / MKCOL / MOVE（请求到不了服务端），原实现里 PROPFIND 一直静默回退 HEAD、MKCOL 从未真正建目录；改为 OkHttp 4.12.0（新增依赖 `com.squareup.okhttp3:okhttp:4.12.0`，`Request.Builder.method("PROPFIND"/"MKCOL"/"MOVE", …)`），原子上传与自动建目录才真正生效。基线重置区分两种场景：换同步位置时 `resetWebDavBaseline(keepTarget = 旧目标)` 保留旧目标标识，冲突弹窗显示「已更换同步位置…」；本机备份恢复时清空目标，冲突显示「本机尚未与云端同步过…」。
- **单测**：新增 `WebDavSyncPolicyTest` 23 条 + `WebDavPathsTest` 临时文件 2 条，共 **273 条**；1.17.2 versionCode 35。

### 8.15 药品字段与详情页改版（v1.18.0）

- **字段调整**：`Medication` / `MedicationEntity` 删除 `brandName`（商品名），新增 `dosage`（用量，如「每次 1 粒，每日 3 次」）；`usageDesc` 标签统一改为「用途」（历史数据原样沿用）。编辑页字段顺序：名称（必填）→ 通用名 → 用途 → 用量 → 剂型 → 备注；回车顺序同步为名称 0 → 通用名 1 → 用途 2 → 用量 3 → 备注 4；过敏原提示匹配范围改为药名 / 通用名 / 用途；搜索范围改为药名 / 通用名 / 用途 / 用量。
- **列表与副标题**：`MedModels.kt` 新增纯函数 `medicationSummary(usageDesc, dosage)` / `medicationSummary(Medication)`：把用途与用量以「 · 」拼接，任一为空只显示另一个，都空返回空串，**不再显示剂型**。`MedScreen` 药品卡片小字与 `MedDetailScreen` 顶栏副标题均改用该函数。
- **详情页药物信息卡**：`MedDetailScreen` 在 LazyColumn 第一项（「记一次 / 添加批次」按钮上方）插入 `MedInfoCard`：标题「药物信息」，5 行 `MedInfoRow`（通用名 / 用途 / 用量 / 剂型 / 备注）；标签固定 56dp 宽、`Row(verticalAlignment = CenterVertically)` 与内容垂直居中；空值显示灰色「未填写」。未加载到药物时不显示该卡。
- **数据库 v7 → v8**：`MIGRATION_7_8` 因 `t_medication` 被子表（`t_medication_batch` / `t_medication_log`）外键级联引用、SQLite 删列需重建父表，按「新建 t_medication_new 并回填（dosage 空串）→ 暂存两张子表数据到临时表 → DROP 两张子表与旧药物表 → 重命名新表 → 重建子表并回填 → 重建两个索引 → DROP 临时表」执行，避免 DROP 父表时级联删掉批次与日志。已在 SQLite（外键开启）验证：药物 / 批次 / 日志保留、`foreign_key_check` 为空、索引齐全。
- **备份兼容**：`BackupJson` 导出 medications 写 `dosage`、不再写 `brandName`；导入时 `dosage = o.s("dosage")`，旧备份缺该字段按空串处理、旧 `brandName` 自动忽略；`formatVersion` 保持 1。
- **许可证**：新增 MIT `LICENSE`。
- **单测**：`MedModelsTest` 新增 5 条（`medicationSummary` 都空 / 仅用途 / 仅用量 / 两者都有 / 去空格且不显示剂型），共 **278 条**；1.18.0 versionCode 36。

---

*文档随实现同步更新；任何规则常量改动需同步修改 §2.2 与单测。*
