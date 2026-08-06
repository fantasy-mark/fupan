## 上下文

当前日复盘 4 字段（预案 / 今日大盘感受 / 复盘总结 / 明日计划），`preplan` 字段在真实使用中很少写——交易是反应性的，事前计划常常写不准。`DailyReview` Room 实体里**已经有** `preplan` 列（v2 架构），spec 说「全字段可空」，但**UI 根本没几个用户真用**。`tomorrowPlan` 反而是**唯一有跨日价值的**——昨天写的就是今天该看的。

`HomeViewModel` 已经通过 `dailyReviewRepository.observeAll()` 拿到所有日复盘数据，banner 数据**不需要额外查询**。

## 目标 / 非目标

**目标：**

- 日复盘 UI 从 4 字段变 3 字段（去 preplan）
- 用户可主动创建任意日期的日复盘（含无交易 / 未来日期）
- 首页顶部加显眼的 banner，显示「昨日日复盘里的明日计划」

**非目标：**

- 不做 banner 点击跳转（v1 只展示）
- 不做 banner 自定义颜色 / 优先级（先用 Material 3 主题）
- 不做超过 1 天前的「明日计划」轮播（只显示昨天）

## 决策

### D1. `preplan` 列删除（Room v2 → v3 destructive migration）

**选择**：`DailyReview` Room 实体删 `preplan` 字段、`AppDatabase` version 2 → 3、`fallbackToDestructiveMigration()`。

**替代方案**：（a）保留列、UI 隐藏；（b）保留列、改名（如 `_preplan_deprecated`）。

**理由**：
- 用户明确要求**去除预案**，含数据列本身
- 现实使用中几乎没人写过 preplan 字段
- v1→v2 的 destructive migration 教训是「**silently** clear all data」+ **没备份保护**才出问题；现在 v0.3.0+ 有自动备份（spec data-backup），destructive migration 的风险已大大降低
- 保留列是「不破坏历史数据」的策略性选择，**与本变更目标（去除）相悖**

**破坏性 schema 升级的强制约束**（**继承**自主规范 `daily-review` 现有「破坏性 schema 升级的兼容性告警」段）：
- 在 `AppDatabase` 注释里**必须**标注「v2 → v3 含 destructive migration，旧 preplan 数据丢失」
- 在 CHANGELOG 与 settings 页**必须**告知用户
- **必须**先检查自动备份（spec data-backup）正常工作，v0.3.0+ 才有这层保险

**约束**：
- 旧 v2 安装首次启动 v3 → 数据库重建（v2 数据全没）
- spec `data-backup` v0.3.0+ 已在外部目录（`Android/data/com.example.fupan/files/backup/`）留有最近一次备份，**恢复时 identityHash 不匹配会被拒**——这是预期的，v3 用户的旧 v2 备份恢复不了
- 真正能从 v2 → v3 过渡的路径是**先在 v2 上导出日复盘（暂不支持）**或**手动截图保存**。v3 发布前**必须**发 changelog 警告

### D2. Banner 视觉与布局

**选择**：首页 Column 顺序（top-down）：
```
TopAppBar
↓ 横幅（占满宽度，比概览条**更显眼**——背景色用 tertiaryContainer）
↓ 常驻概览条（持仓 + 累计已实现）
↓ 时间轴 LazyColumn
```

横幅布局：
- **背景**：`MaterialTheme.colorScheme.tertiaryContainer`（与概览条 surfaceVariant 区分）
- **图标**：左侧 `Icons.Default.Star` 或 `Icons.Default.Flag`（让用户不读字也能识别「重要」）
- **标题**：「📌 今日计划」（小字）
- **正文**：昨日的 tomorrowPlan 文字，最多 3 行 `maxLines = 3` + `overflow = TextOverflow.Ellipsis`
- **不可折叠**（v1）：永远展开；不要加展开/收起按钮

**替代方案**：
- (a) 用 `surfaceVariant` —— 跟现有概览条同色，弱
- (b) 用 `primaryContainer` —— 太抢戏
- (c) 做成可折叠 —— 复杂且会被用户折叠后忘掉

**理由**：用户原话「要求显眼」=必须不与已有元素混淆；tertiaryContainer 是 Material 3 中用于「中等重要但非主操作」语义，合适。

### D3. 「昨天」按 epochDay - 1 算

**选择**：`HomeViewModel.bannerText` = `dailyReviews.find { it.date == today - 1 }?.tomorrowPlan?.takeIf { it.isNotBlank() }`

**替代方案**：
- (a) `LocalDate.now().minusDays(1)` —— 与时区相关
- (b) `Instant.now() - 1 day` —— 涉及 ZonedDateTime 转换

**理由**：项目所有日期都是 epochDay 整数，**无时区**。`today - 1` 直接整数减法，与 LocalDate/Instant 转换的时区问题完全隔离。**今天 0:01 看到的「昨天」是日历上的昨天，与 23:59 看到的是同一个 epochDay - 1**。

**约束**：`LocalDate.now().toEpochDay()` 在 HomeViewModel 启动时算一次，存为 val 不重复算。

### D4. Banner 在 `combine` 块内算，不独立查询

**选择**：在 HomeViewModel 已有的 `combine(observeOpenTrades, observeClosedTrades, observeAllReviews, observeAllImages, dismissed, restoreState)` 里直接派生 `bannerText`，**不**新增数据库查询或 Flow。

**替代方案**：单独 `dailyReviewRepository.observeByDate(today - 1)` 查一次。

**理由**：`observeAllReviews` 已经在订阅，banner 是它的派生计算，**零额外开销**。如果用单独查询，等于每开一次 app 多订阅一个 Flow，多一次数据库回调。

**代码形态**：
```kotlin
val yesterday = LocalDate.now().toEpochDay() - 1
val bannerText = reviews.firstOrNull { it.date == yesterday }
    ?.tomorrowPlan?.trimOrNull()?.takeIf { it.isNotEmpty() }
```

### D5. 点击 banner 的行为：v1 只展示，不跳转

**选择**：banner 是 `Card`，**没有 onClick**，纯展示。

**替代方案**：点击 → 跳昨日日复盘编辑页。

**理由**：v1 阶段先观察用户行为。banner 消失条件是「日复盘写完」，写完后用户通常会主动去时间轴看，不强制跳转。但**保留扩展空间**——后续可加 `onClick = { onOpenDailyReview(yesterday) }`，仅需一行改动。

### D6. 无交易时主动创建日复盘：复用 `ensureExists`

**选择**：`DailyReviewViewModel` 加一个 `onCreateForDate(date: Int)` 方法，调用 `repository.ensureExists(date)` 然后打开编辑页。

**替代方案**：
- (a) 新建 `createForDate(date)` 接口
- (b) 让 UI 直接传 date 字符串到编辑页

**理由**：`ensureExists(date)` 已存在（`upsert` 语义），直接复用。**实现零新逻辑**。

**UI 入口**：日复盘编辑页**新增**一个「选日期」按钮（date picker），可挑任何日期；新日期不预创建，等用户输入字段时再 `ensureExists`。

**等等**——这有设计漏洞：如果用户选了 8/10、没输入就退，banner 不会出现（因为没存），下次再选 8/10 又得重新建。**两次访问体验不一致**。

**修正**：选日期时**立即** `ensureExists` 创建空壳，**即使没输入**。这样下次还能看到日期节点。这与现有「无交易时主动创建空壳被允许」场景一致（已写进 spec）。

### D7. 时间轴聚合规则扩展

**选择**：`HomeViewModel.buildTimeline` 的过滤条件从「`all.isEmpty() && timeline.isEmpty()`」扩展为「`all.isEmpty() && reviewsByDate.values.none { !it.isBlank }`」。具体：保留「有交易」的日期 + 保留「有内容」的日复盘日期 + 保留「用户主动创建」的日复盘日期（无论是否空壳）。

**替代方案**：完全依赖 `reviewsByDate` 过滤，不再用 `all.isEmpty()` 判断。

**理由**：spec 已写：3 条件满足之一即保留。新条件只与「isEmpty」判断耦合（首页空状态 banner），不动时间轴聚合逻辑本身。

### D8. `DailyReviewViewModel.UiState.preplan` 字段直接删

`DailyReview` 实体（Room）已删 `preplan` 列，对应的 UiState 字段也没意义——**直接删**。不留死代码。

**理由**：D1 已经 destructive，UiState 留着 `preplan` 字段没数据源，会变 0 编译错误/警告。与 D1 一致。

## 风险 / 权衡

- **用户期望 banner 永远在，时间轴变矮** → 缓解：banner 限制 3 行（不挤压首页），时间轴仍可滚动查看全量
- **v2 → v3 升级丢 preplan 数据** → 缓解：preplan 实际几乎没人写（design 上下文已说明），丢的全是「写过但没用的数据」；v0.3.0+ 有自动备份（spec data-backup）兜底；CHANGELOG 必须明示
- **跨日边界（23:59 → 00:00）** → 缓解：epochDay - 1 的整数减法与时区无关，无论用户在午夜哪一侧打开 app 都看到「昨天」
- **主动创建无交易日复盘产生空壳** → 缓解：spec 已规定「全字段为空也允许存在」；用户想清可以显式删（spec daily-review 已定义删除语义）
- **点击 banner 不跳转** → 缓解：v1 阶段可观察，spec 注明「可点击 → 跳编辑页（v1 可不实现）」

## 迁移计划

**v0.3.0 → v0.4.0 含 destructive migration**：

实施步骤（按依赖排序）：
1. `DailyReview` Room 实体：删 `preplan` 字段
2. `AppDatabase` version 2 → 3，注释里**加破坏性升级告警**（继承自主规范「破坏性 schema 升级的兼容性告警」段）
3. `DailyReviewViewModel` 删 preplan 相关 setter、UiState.preplan 字段（D8）
4. `DailyReviewScreen` 删「预案」Field composable
5. HomeViewModel：新增 `bannerText`、`yesterday` 计算
6. HomeScreen：新增 `TomorrowPlanBanner` composable，放在概览条之上
7. `DailyReviewViewModel` 新增 `onCreateForDate(date)` 方法
8. `DailyReviewScreen` 新增「选日期」按钮
9. ANDROID_SOP.md 与 README 反映字段变更
10. CHANGELOG / GitHub Release notes **必须**显著标记「⚠ v2 → v3 destructive migration，preplan 数据将丢失」

## 待定问题

- **主动创建无交易复盘：UI 入口在哪？** —— spec 已加 1 个场景「用户主动创建」，但入口设计（日期选择器弹窗、首页按钮、时间轴「+」按钮）需要在实现时定。**留给 task 阶段**
- **「明日计划」截断后是否要带「...查看全文」？** —— 当前 spec 只说「截断」没说「展开」，v1 不做
- **未来是否支持多天「明日计划」（看周一写的为周二三四五的）？** —— 超出本变更
