# 健康管理 App 需求与实现方案（v0.2）

> 定位：纯本地、无账号、隐私优先的个人健康记录 App。四大模块：女性生理周期（含经期提醒）、身体围度、验光与眼镜、小米手环数据。
> 已确认范围（2026-12-17）：仅 Android；新建独立 App；非小米手机 + 小米手环 10；无小米开放平台账号；做经期提醒。
> 因此手环数据只走 **Health Connect**，不做小米运动健康数据服务 SDK（仅限小米手机 HyperOS 4.0+ 且需开放平台审批）。
> 实现进度：**M0、M1、M2、M3 已完成**（工程 `HealthNote/`，包名 `com.yue.health`；经期模块：CAL-1、月历/日历弹窗与全屏月份选择、标记开始/结束、记录编辑/删除、首次引导、周期与提醒设置、经期提醒；身体模块：字段化存储（7 项预设 + 自定义字段）、BMI / 腰臀比概览、指标卡、按天记录编辑与字段级校验、字段独立删除、首页长按拖动卡片排序、日历弹窗左右滑动切月、趋势页；验光与眼镜模块：验光记录 / 眼镜两张表、球镜绝对值 + 远视勾选、柱镜绝对值一律按负柱镜保存、步进 + 手输、当前佩戴唯一约束、验光记录带入、保存验光后一键生成眼镜草稿、删除验光保留眼镜；91 个 JVM 单测通过）。

---

## 0. 一页结论

1. **形态**：独立 Android 原生 App（Kotlin + Compose M3 + Room），底部 4 个 Tab 直接对应 4 个模块，右上角「设置」。数据全部落本地，不上传云端。
2. **模块 1（经期）**：纯手动。小米运动健康未公开预测公式，按它公开的输入项（最近经期开始日、平均周期、平均经期天数）和输出口径（经期 / 排卵日 / 排卵期 / 安全期）固化为规则集 **CAL-1**（§2.2），常量可调，上线前用样本逐日对照小米 App 校准。**包含经期提醒**（本地通知，§2.4）。明确标注「仅供参考，不能用于避孕」。
3. **模块 2（身体）**：纯手动，7 项预设字段（身高、体重、胸围、腰围、臀围、大腿围、小腿围）+ 用户自定义字段；字段间数据相互独立，可一次填写多项、也可单独删除某一字段某天的数据；按字段出趋势。
4. **模块 3（验光/眼镜）**：纯手动，两张表（验光记录、眼镜信息），支持一键带入、历史查询、设为当前佩戴。
5. **模块 4（手环）**：不直接连手环（私有协议，第三方无法直连）。数据链路：**小米手环 10 → 小米运动健康 → Health Connect → 本 App**。本 App 侧只需对接 Health Connect 一套接口；用户在小米运动健康里做一次性开启（§5.2），App 授权引导页给出逐步指引。

---

## 1. 信息架构

```
底部导航：身体 │ 经期 │ 眼镜 │ 手环          设置（右上角）      默认进入「身体」
```

| Tab | 页面 |
|---|---|
| 身体 | 身体主页（指标概览）· 记录编辑 · 指标趋势 |
| 经期 | 经期主页（今日状态 + 图例 + 月历 + 标记开始/结束 + 历史）· 经期记录列表 · 周期与提醒设置 |
| 眼镜 | 眼镜主页（当前佩戴 + 历史）· 眼镜编辑 · 验光记录列表 · 验光编辑 |
| 手环 | 手环主页（数据源状态 + 今日概览 + 趋势 + 睡眠）· 授权引导 |
| 设置 | 通知与提醒 · 数据源与授权（Health Connect）· 关于与隐私 · 免责声明 |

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
     - 分隔线 → 底部操作行：左侧「记录经期」（选中日不是今天时，下方小字「已选 12-05」），右侧胶囊按钮，按状态显示「标记开始」或「标记结束」。
   - 主卡片下方：一行小字（平均周期 28 天 · 平均经期 5 天 · 下次提醒 12-28 09:00）；「历史记录」卡片（起止日期、持续天数、流量，点击进编辑 / 删除）。
2. **选日期 → 标记开始 / 标记结束**（核心交互：先点日期格选中，按钮随所选日期与记录状态变化）

| 当前记录状态 | 所选日期 D | 按钮 | 行为 |
|---|---|---|---|
| 无进行中经期（所有记录都有结束日，或没有记录） | D 不在任何已记录经期内 | 标记开始 | 新建记录 startDate = D。若 D 晚于最近一条记录的结束日 → 新建进行中记录（endDate 为空）；若 D 早于最近一条记录 → 作为历史补录，endDate 自动取 min(D + P − 1, 下一条开始 − 1) |
| 同上 | D 落在某条已结束记录 [S, E] 内 | 标记结束 | 把该记录 endDate 改为 D（D = S 时为 1 天经期）；按钮上方提示「将把 12-01 的经期结束日改为 12-03」 |
| 有进行中记录（最新一条 endDate 为空，开始日 S） | D ≥ S | 标记结束（主样式） | 该记录 endDate = D |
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
- 派生指标不落库、UI 实时计算：BMI = 体重 ÷ (身高/100)²（1 位小数）；腰臀比 = 腰围 ÷ 臀围（2 位小数）；取预设「身高 / 体重」「腰围 / 臀围」字段各自最新值，缺字段则不显示。
- 每个字段的趋势只取该字段自己的数值，按日期升序连线。
- 数据库升级（v1→v2）：旧表 `body_measurement` 的 7 列拆到 `body_value`，同一天同一字段有多条时保留最新（id 最大）一条，然后删除旧表。

### 3.2 页面结构与交互

1. **身体主页**
   - 字段卡片（2 列网格，覆盖 7 项预设 + 全部自定义字段）：最新值 + 较上次变化（▲/▼ + 差值，颜色用中性色而非红绿，避免误读为涨跌好坏）+ 最近测量日期；未录入显示虚线卡「＋ 记录一项」。
   - 有身高和体重时，概览顶部显示 BMI / 腰臀比；有记录时显示「近 30 天」迷你折线（优先体重）。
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
   - 当前眼镜卡片：标题直接显示配镜日期（如「2026年12月18日配镜」，不可修改，卡片内不再重复显示日期）；左眼 / 右眼两栏（度数、散光、轴位），下方一行：瞳距、折射率、重量；右上「编辑」。未设置当前且列表非空时，显示最新一副并标注「未设为当前」。
   - 最近验光卡片：紧接眼镜卡片下方，白色、与眼镜卡片同尺寸同结构（标题为最近一次验光日期，左右眼大号度数 + 散光/轴位，底部瞳距 · 单眼瞳距 · 机构 · 验光师）；点击进入验光记录列表；无验光记录时显示同尺寸占位。
   - 「全部眼镜」不再在眼镜主页内联展示，统一收进底部「眼镜记录」入口的独立列表页：标题为配镜日期、度数摘要、当前标签；点击查看 / 编辑；操作：设为当前佩戴、删除（二次确认）。
   - 底部按钮：「＋ 新增眼镜」「＋ 新增验光」（直接进入新增验光页，不必先进验光记录列表），下方依次「验光记录」「眼镜记录」两个入口。
2. **眼镜编辑页**：不提供名称输入（标题固定为配镜日期）；左右眼数值输入（数字键盘，0.25 步进选择器 + 手输均可，单位后缀 D / °；球镜、柱镜均按绝对值填写；球镜由左右眼各带的「远视」勾选框决定正负（不勾选默认按近视保存），柱镜一律按负柱镜保存）、瞳距、折射率下拉、重量（最多 2 位小数）；顶部「从验光记录带入」→ 弹出验光历史选择器，选中后回填左右眼与瞳距（不覆盖已填的重量/折射率）。
3. **验光记录列表**：按日期倒序，每条显示日期、左右眼度数 / 散光 / 轴位、瞳距；编辑 / 删除。
4. **验光编辑页**：日期、左右眼三组数值（球镜、柱镜均按绝对值填写；球镜由左右眼各带的「远视」勾选框决定正负（不勾选默认按近视保存），柱镜一律按负柱镜保存）、双眼瞳距（可选单眼）、机构、备注；保存后弹「是否据此新建一副眼镜？」。
5. **眼镜记录页**：顶栏返回 + 标题 + 右上「＋ 新增」；列表卡片标题为配镜日期、度数摘要、瞳距/折射率/重量、当前标签；点击编辑，支持设为当前与删除二次确认；底部「＋ 新增眼镜」。

**流程**：新增验光 → 保存 → 一键生成眼镜草稿（带入数据）→ 补填折射率/重量 → 保存并设为当前。

---

## 5. 模块四：展示从小米手环同步的数据

### 5.1 接入结论

只走 **Health Connect**。链路：**小米手环 10 → 小米运动健康（Mi Fitness）→ Health Connect → 本 App**。
不采用小米运动健康数据服务 SDK：该 SDK 仅支持小米手机 HyperOS 4.0+、需在小米开放平台注册审批，当前条件（非小米手机、无开放平台账号）不满足。

| 项 | 说明 |
|---|---|
| 系统要求 | Android 9+；Android 13 及以下需安装 Health Connect APK，Android 14+ 系统内置 |
| 用户侧前置（一次性） | 小米运动健康里开启「同步到云端」并连接 Health Connect（详见 §5.2） |
| App 侧授权 | 系统权限弹窗，逐项允许 |
| 延迟 | 手环 → 小米运动健康 → Health Connect → 本 App，通常十几分钟到半小时；需用户打开过小米运动健康完成同步 |
| 数据保留 | Health Connect 原始细粒度数据保留约 30 天，本 App 必须定期同步并落库 |

### 5.2 用户侧开启步骤（写入 App「授权引导页」）

1. 打开 **小米运动健康** → 我的 → 设置 / App 设置 → 开启「**同步到云端**」（不开启可能不向 Health Connect 写入）。
2. 我的 → **第三方数据**（部分版本叫「数据共享」）→ **Health Connect** → 连接 / 连接应用 → 勾选要共享的数据（步数、心率、睡眠、卡路里、距离、血氧等）并允许。
3. 打开小米运动健康让手环数据同步到手机；确认手机系统里的 Health Connect 有小米运动健康的数据。
4. 回到本 App「手环」Tab → 去授权 → 在系统弹窗中允许读取。

> 不同版本的小米运动健康菜单名略有差异；若已授权但读不到数据，优先检查第 1、2 步和手环是否已同步。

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
3. **增量**：每次从 `lastCursorTs − 24h` 读到当前时间，靠唯一键幂等去重；成功后推进游标，并重算受影响日期的 `t_band_daily`。只统计/优先采用来源为小米运动健康（Mi Fitness）的记录，避免手机自身计步重复。
4. **触发**：进入手环页且距上次 > 5 分钟；下拉刷新；手动「立即同步」；WorkManager 周期任务 6 小时一次，失败指数退避。
5. **状态可视**：未授权 / 已授权无数据 / 同步中 / 同步成功（上次同步时间）/ 失败（原因 + 重试）。

### 5.6 页面结构与交互

1. **手环主页**
   - 顶部状态条：Health Connect 连接状态 + 上次同步时间 + 「同步」按钮；未连接时整条可点 → 授权引导页。
   - 今日概览卡片：步数（进度环对照目标值，默认 8000 可改）、活动卡路里、距离、最近心率、静息心率、血氧、睡眠时长。
   - 趋势区：指标 chips（步数 / 睡眠 / 心率 / 血氧 / 卡路里 / 距离），周 / 月切换，柱状或折线。
   - 睡眠卡：时长 + 深睡 / 浅睡 / REM / 清醒时长与分期条。
   - 运动记录列表（P1）：类型、开始时间、时长、距离、平均心率。
2. **授权引导页**：说明读取哪些数据、用途、如何撤销；展示 §5.2 的四步（小米运动健康开共享 → 本 App 系统弹窗允许）；主按钮「去授权」；按实际状态显示已授权 / 无数据排查指引。
3. **空状态**：已授权但 3 天无数据 → 提示检查手环是否佩戴、小米运动健康是否开启共享与同步。

---

## 6. 实现方案

### 6.1 技术选型

| 层 | 选型 | 说明 |
|---|---|---|
| 语言 / UI | Kotlin 2.x、Jetpack Compose、Material 3 | 与 Screen-trace 同栈 |
| 导航 | Navigation Compose | 4 个 Tab |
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
| M4 | Health Connect 通道 + 手环页 | 手环 Tab 可用（真机需已开启小米运动健康共享） |
| M5 | 打磨 + 导出备份（P1） | 完整版 |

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
| 语义色 | 经期 `#EE5A86`（实心圆，白字）、预测经期（同色 135° 斜纹圆）、排卵日 `#F29B38`（实心琥珀橙圆，深墨字 `#3D2600`）、排卵期 `#45BEDC`（斜纹圆，深墨字 `#0E2A33`），圆形色块内文字用对应反白 / 深墨字保证对比度；不规律 / 推迟提示用 warning 容器；身体与手环图表用青绿 `#3F9A8C`；眼镜用蓝 `#4C7FC4`。斜纹用纯色条纹（非渐变装饰），图例与日期格同款样式；排卵日与排卵期同时拉开色相（橙 vs 青）和样式（实心 vs 斜纹） |
| 字体 | 系统默认字体；大数字 28–32sp / 500 且等宽数字（`tabular-nums`），页面标题 20sp，卡片标题 15sp，正文 14sp，辅助 12sp；最多两个字重 |
| 形状与间距 | 卡片圆角 20dp、内边距 16dp、卡间距 12dp、页面左右边距 16dp；输入框圆角 12dp；底部弹层顶部圆角 24dp；可点区域 ≥ 48dp |
| 图标 | Material Symbols Rounded，线性风格，24dp |
| 底栏 | 4 个图标 + 文字 Tab，顺序：**身体 / 经期 / 眼镜 / 手环**，默认进「身体」；选中项用本模块强调色；不用悬浮按钮遮挡内容 |
| 动效 | 只保留必要动效：月历左右滑动跟手切月、趋势图入场绘制、页面切换；无弹跳、无炫光 |

**各屏要点**（示样见对话内 UI 图）
- **经期**：对齐小米运动健康「女性健康」页。顶栏居中「经期」+ 下方月份下拉「2026 年 12 月 ▾」，右上 ⋮（经期记录 / 周期与提醒设置）；点月份下拉进全屏月份选择页（参考小米「历史数据」：← 返回、标题、当前月份副标题、按年分组粉色年份大字 + 4 列月份、当前显示月粉底圆、未来月份置灰不可选）；白底主卡内依次为「今日」大字 + 状态文案、分隔线、四项图例（经期 / 预测经期 / 排卵日 / 排卵期，色点与日期格同款：实心粉圆、粉斜纹、实心琥珀橙圆、青斜纹）、月历（可左右滑动切月、行数按当月实际周数 4–6 行、首尾空位由邻月日期补满且色块照常显示数字换灰、选中日墨色外圈，默认今天）、分隔线、底部操作行（左「记录经期」，右胶囊按钮「标记开始」/「标记结束」）；主卡下方一行统计小字 + 历史记录卡。**不再用 FAB**，操作全部走底部按钮；规则见 §2.3 状态表。
- **身体**：BMI / 腰臀比横条；2 列指标卡（最新值大号 + 较上次变化 + 日期，未录入虚线卡「＋ 记录一项」，长按卡片可拖动排序，标题下有小字提示）；一张近 30 天迷你折线卡，点卡片进趋势页（chips 切指标 + 范围 + 大折线 + 历史列表）。
- **眼镜**：顶部两张同尺寸大卡——墨色「当前佩戴」主卡（标题为配镜日期，左右眼两栏大号度数 + 散光/轴位，底部一行瞳距 · 折射率 · 重量）与白色「最近验光」卡（同结构显示最新验光）；不再内联全部眼镜列表；底部墨色胶囊「新增眼镜」「新增验光」与「验光记录」「眼镜记录」入口。
- **手环**：状态行（圆点 + Health Connect 已连接 + 上次同步）；步数主卡（大数字 + 进度条 + 活动/距离/目标）；2×2 心率 / 静息心率 / 血氧 / 睡眠；近 7 天步数柱状卡；昨晚睡眠分期条 + 图例。未连接或读不到数据时整屏切换为授权引导卡（四步开启说明 + 主按钮「去授权」）。
- **编辑页**：统一用底部弹层或全屏表单；数字输入框右侧带单位后缀，度数/轴位/瞳距用步进 ± 按钮 + 手输；底部固定墨色「保存」按钮，校验失败在字段下方红字提示。

**可达性与边界**：所有状态色块配文字 / 图例；支持系统字体放大与深色模式；所有色值集中放 `core/design/Color.kt` 与 `Theme.kt`，不在页面里写死颜色。

---

*文档随实现同步更新；任何规则常量改动需同步修改 §2.2 与单测。*
