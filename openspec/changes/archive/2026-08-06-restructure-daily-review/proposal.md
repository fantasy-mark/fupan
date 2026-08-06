## 为什么

当前日复盘有 4 个字段（预案 / 今日大盘感受 / 复盘总结 / 明日计划），但「预案」字段在真实使用中很少写——**交易是反应性的，事前「预案」常常写不准**。同时「明日计划」是 4 字段里**唯一有跨日价值的**（昨天写的明日计划 = 今天该看的事），但当前 UI 不突出、用户要主动点进日复盘才能看到。

本变更把日复盘改成 3 字段（**今日大盘感受 / 复盘总结 / 明日计划**），并把**昨天写的「明日计划」**提到首页显眼位置，让跨日的工作流真正流动起来。

## 变更内容

3 件事：

- **去掉「预案」字段**：UI 不再展示/允许编辑。schema 上 `preplan` 列**删除**（数据无参考意义）
- **支持无交易日复盘**：当前只在「有交易」那天自动建空壳日复盘；改为**用户可以主动创建任意日期的日复盘**（含无交易日）。这一改动把日复盘从「交易的副产品」升级为「独立的工作流」
- **首页 banner 显示昨日明日计划**：当昨日日复盘存在且「明日计划」非空时，首页顶部加一个**显眼的、不可忽略的** banner，文案如「📌 今日计划：{昨日明日计划}」。这样用户一进 app 就能看到昨天为自己今天安排的事

**明确不**做的：

- **不**做「提前看到 N 天前的明日计划」（只看昨天；超过一天的计划价值递减）
- **不**做 banner 颜色 / 优先级自定义（v0 阶段先用 Material 3 tertiaryContainer 配色）
- **不**改时间轴逻辑（banner 独立于时间轴，与 OpenSpec 上一致的「时间轴 = 交易 + 复盘文字」语义不变）

## 功能 (Capabilities)

### 新增功能

- `daily-review-banner`: 首页显示昨日拟定的明日计划

### 修改功能

- `daily-review`: 字段从 4 个改 3 个（去 preplan）；支持无交易时主动创建日复盘

### 删除功能

无。

## 影响

- **代码**：
  - `DailyReview` 实体：**删** `preplan` 字段（v2 → v3 destructive migration）
  - `DailyReviewViewModel` / `DailyReviewScreen`：移除 preplan 相关字段、onPreplanChange、Field 渲染
  - `HomeViewModel` / `HomeScreen`：新增 `yesterdayPlan: String?` 字段 + `TomorrowPlanBanner` composable
  - `DailyReviewRepository`：`upsert` 接口不变，**新增** `createIfMissing(date)` 已经存在（`ensureExists`），现在也用它支持用户主动创建
- **数据**：⚠ **preplan 数据会丢**（v2 → v3 destructive migration）。preplan 字段使用率极低（design 上下文已说明），但 v2 用户**必须**看 CHANGELOG
- **schema**：**不**升级 v2 → v3。schema 不变
- **spec**：
  - 修改 `daily-review`：移除 preplan 相关场景，新增「无交易时主动创建」场景
  - 新增 `daily-review-banner` 规范
- **影响范围**：仅 UI 层 + ViewModel 层。Room 实体、DAO、Repository 的方法签名都不动
