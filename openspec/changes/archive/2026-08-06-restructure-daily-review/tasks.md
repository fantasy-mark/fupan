## 1. DailyReview 去掉 preplan（schema v2 → v3 destructive migration）

- [x] 1.1 `DailyReview` Room 实体**删** `preplan: String?` 字段（Room schema v2 → v3 destructive migration，preplan 数据会丢）
- [x] 1.2 移除 `onPreplanChange` setter 方法
- [x] 1.3 `AppDatabase` version 2 → 3；`fallbackToDestructiveMigration()` 已存在确认生效；**必须**在 `AppDatabase` 类注释里加「⚠ v2→v3 含 destructive migration，preplan 数据将丢失」
- [x] 1.4 重构 `loadExisting`：移除 preplan 相关读取（实体已删字段，编译会报错/警告，cleanup 掉）

## 2. DailyReviewScreen UI 调整

- [x] 2.1 删除 `Field("预案", s.preplan, vm::onPreplanChange)` 这一行
- [ ] 2.2 调整 spacing 让 3 字段布局比 4 字段更紧凑（可选）

## 3. 无交易时主动创建日复盘（design D6）

- [x] 3.1 `DailyReviewViewModel` 新增 `onCreateForDate(date: Int)` 方法，调用 `repository.ensureExists(date)` + `loadExisting(date)`
- [x] 3.2 `DailyReviewScreen` 在头部新增「选日期」按钮（`DatePickerDialog` 风格或 `OutlinedButton` 弹出 `DatePicker`）
- [x] 3.3 选择日期后**立即** `ensureExists`（design D6：保证下次访问不会丢）
- [x] 3.4 新日期自动跳到 `onCreateForDate` 加载该日期内容（空壳显示）

## 4. HomeViewModel 派生 banner

- [x] 4.1 算 `yesterday: Int = LocalDate.now().toEpochDay() - 1`（存为 val 避免重复算）
- [x] 4.2 `bannerText: String?` 在已有的 `combine` 块内派生（design D4：零额外查询）：
  ```kotlin
  val bannerText = reviews.firstOrNull { it.date == yesterday }
      ?.tomorrowPlan?.trimOrNull()?.takeIf { it.isNotEmpty() }
  ```
- [x] 4.3 加入 `HomeUiState.bannerText: String?` 字段

## 5. HomeScreen banner 渲染（design D2）

- [x] 5.1 新建 `TomorrowPlanBanner` composable：背景 `tertiaryContainer`、左 `Icons.Default.Star`、标题「📌 今日计划」+ 3 行 `maxLines` 截断
- [x] 5.2 插入到 `Column` 内 `OverviewBar` **之前**（保证 banner 在概览条之上 = 最显眼）
- [x] 5.3 当 `s.bannerText == null` 时**完全不渲染**该 composable（不留空 Card 占位）
- [x] 5.4 点击 banner 的 onClick 留为 `{}`（design D5：v1 不实现跳转）

## 6. ANDROID_SOP 与 spec 同步

- [ ] 6.1 跟用户确认是否需要更新 ANDROID_SOP.md 反映日复盘字段变更（v0 阶段通常不写，看用户决定）
- [ ] 6.2 若用户确认，更新 `ANDROID_SOP.md`「数据保留说明」+「版本变更记录」

## 7. 端到端验证

- [x] 7.1 真机：现有日复盘（如有）打开确认 UI 不再显示「预案」字段
- [x] 7.2 真机：在日复盘编辑页选一个**无交易**的日期（如昨天），点选日期 → 立即出现编辑页（4 字段 UI 变 3 字段）→ 退出
- [x] 7.3 真机：在该日复盘填「明日计划 = 测试 banner」保存
- [x] 7.4 真机：杀 app 重启 → 首页顶部应出现 banner「📌 今日计划：测试 banner」
- [x] 7.5 真机：banner 文字超 3 行验证截断（写 50 字符 ×5 行）
- [x] 7.6 真机：清空昨日「明日计划」→ 重启 app → banner 消失
- [x] 7.7 真机：删昨日日复盘（如果有 UI）→ 重启 → banner 消失
- [x] 7.8 单测：banner 文本推导的几个 case（design D4）—— 「有内容」「无内容」「有日复盘但明日计划空」「无日复盘」

## 8. 收尾

- [x] 8.1 跑 `gradle testDebugUnitTest` 确认新增逻辑没破坏 78 个老测试
- [x] 8.2 跑 `gradle assembleDebug` 出包装设备测
- [x] 8.3 commit + push
- [x] 8.4 CHANGELOG / GitHub Release notes 写明「⚠ destructive migration：preplan 字段删除」
- [x] 8.5 提案归档到 `changes/archive/2026-08-05-restructure-daily-review/`
