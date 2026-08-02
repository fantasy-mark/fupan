## 1. 工程骨架与工具链

- [x] 1.1 按 `ANDROID_SOP.md` 校验本机工具链（JDK 17 / Gradle 8.7 / SDK 34 / build-tools 34.0.0），确认 `java -version`、`gradle -v`、`sdkmanager --version` 均符合预期
- [x] 1.2 创建 Gradle 工程骨架：根 `settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`gradle/wrapper`，AGP 8.5.2 + Gradle 8.7
- [x] 1.3 创建 `gradle/libs.versions.toml` 版本目录，锁定 Kotlin 2.0.20 / KSP 2.0.20-1.0.25 / Compose BOM / Room 2.6.1 / Navigation Compose / Coil / DataStore
- [x] 1.4 创建 `app` 模块的 `build.gradle.kts`，配置 `namespace` 与 `applicationId` 为 `com.example.fupan`，compileSdk 34 / minSdk 26 / targetSdk 34，启用 Compose 与 KSP
- [x] 1.5 创建 `local.properties` 写入 `sdk.dir`，并加入 `.gitignore`
- [x] 1.6 创建 `AndroidManifest.xml`，确认**不声明 INTERNET 权限**、不声明存储权限
- [x] 1.7 创建 `FupanApp`（Application）、`MainActivity`（单 Activity）与最小 Compose 主题，跑通 `gradlew assembleDebug` 得到可安装的空壳 APK

## 2. 用户数据层（fupan.db）

- [x] 2.1 定义 `Trade` 实体：按 design D13 的字段表建表，日期字段用 epochDay(Int)，`closeDate`/`closePrice` 可空，**不含 status/pnl/holdDays 列**
- [x] 2.2 定义 `DailyReview` 实体：`date`(epochDay) 为主键，四个内容字段全部可空
- [x] 2.3 定义 `Image` 实体：`relativePath` / `ownerType` / `ownerId` / `sortOrder`，**不建外键、不设 CASCADE**
- [x] 2.4 建立索引：`Trade(openDate)`、`Trade(closeDate)`、`Trade(code)`、`Image(ownerType, ownerId)`
- [x] 2.5 编写 `TradeDao`：按持仓中（`closeDate IS NULL`，openDate 倒序）、按已平仓（closeDate 倒序）、按 code、按 id 查询，返回 Flow
- [x] 2.6 编写 `DailyReviewDao`：按 date 查询/upsert、按日期范围查询，返回 Flow
- [x] 2.7 编写 `ImageDao`：按 ownerType+ownerId 查询、批量插入、按 id 删除、按 owner 批量删除
- [x] 2.8 创建 `AppDatabase`（version 1，开启 `exportSchema`），跑通空库创建

## 3. 股票代码表（stocks.db）

- [x] 3.1 确定 A 股全量代码表的数据来源，产出含「代码 / 名称 / 市场 / 拼音首字母 / 全拼」五列的原始数据，并记录可重复的更新流程
- [x] 3.2 编写一次性脚本，将原始数据生成为预置的 `stocks.db` 文件，放入 `app/src/main/assets/`
- [x] 3.3 定义 `StockInfo` 实体与 `StockDao`，实现三路模糊匹配查询（code 前缀 / name 包含 / pinyinAbbr 前缀），并对 pinyinAbbr、name 建索引
- [x] 3.4 创建独立的 `StockDatabase`，用 `createFromAsset` 加载，配置为只读且不参与 Migration
- [x] 3.5 实现输入少于 2 个字符时不触发查询的短路逻辑，并对输入做防抖

## 4. 派生计算与 Repository

- [x] 4.1 实现派生计算：`pnl`、`pnlPct`、`holdDays`、`status`，作为 Trade 的扩展属性或独立的计算函数，**不写入数据库**
- [x] 4.2 实现手续费计算器：按佣金费率 + 佣金最低收费 + 印花税（仅卖出）+ 过户费计算单笔总费用
- [x] 4.3 实现 `SettingsRepository`（DataStore）：佣金费率、佣金最低收费、印花税率、过户费率，预置 A 股默认值
- [x] 4.4 实现 `TradeRepository`：保存交易时按当前费率算出 fee 并落库；已手工填写 fee 时不覆盖
- [x] 4.5 实现 `TradeRepository.deleteTradeCascade(id)`：查图片路径 → 删磁盘文件 → 事务内删 Image 行与 Trade 行；文件删除失败不阻断数据库删除
- [x] 4.6 实现 `DailyReviewRepository.ensureExists(date)`：保存开仓/平仓时确保当日 DailyReview 存在（不存在则建空壳）
- [x] 4.7 实现 `DailyReviewRepository.deleteCascade(date)`：同 4.5 的级联清理顺序
- [x] 4.8 实现输入校验：价格为正、数量为正整数、平仓日期不早于开仓日期，返回结构化的校验结果
- [x] 4.9 创建手写 DI 容器 `di/AppContainer.kt`，装配两个 Database、各 DAO、各 Repository
- [x] 4.10 为派生计算、手续费计算、校验逻辑编写单元测试，覆盖零盈亏、无亏损交易、平仓日期等于开仓日期等边界

## 5. 图片子系统

- [x] 5.1 实现 `ImageStorage`：按 `filesDir/images/<yyyy-MM-dd>/<uuid>.jpg` 生成路径并按需创建目录，返回相对路径（提前于第 4 组完成，因级联删除依赖它；落地为 `ImageFileStore`，纯文件操作、可在 JVM 单测）
- [x] 5.2 实现图片压缩：长边缩放至不超过 1080 像素、JPEG 质量 80 后落盘
- [x] 5.3 接入 `PickVisualMedia` 多选相册选择器，验证在 Android 13+ 与 minSdk 26 上均无需声明存储权限
- [x] 5.4 实现导入流程：选图 → 压缩落盘 → 按选择顺序写入 Image 记录的 sortOrder；用户取消时不产生任何记录与文件
- [x] 5.5 实现单张图片删除：同时删数据库记录与磁盘文件
- [x] 5.6 配置 Coil，实现缩略图网格组件（相对路径 → 绝对路径的解析）
- [x] 5.7 实现全屏图片查看器：支持双指缩放、拖动，多图时支持左右滑动切换并定位到点击的那一张

## 6. 交易录入与编辑

- [x] 6.1 实现股票检索组件：输入框 + 结果列表，展示代码与名称，选中后回填
- [x] 6.2 实现「查不到时手工输入代码与名称」的兜底入口
- [x] 6.3 实现开仓表单页：4 个必填项（代码、开仓日期、开仓价、数量），日期默认今天，选中股票后自动带出名称快照
- [x] 6.4 实现平仓补录入口与表单：平仓日期默认今天 + 平仓价，保存后回合转为已平仓
- [x] 6.5 实现完整编辑页：计划止损/目标、开仓理由、平仓理由、做对了什么、做错了什么、1–5 自评分、手续费手工覆盖、图片附件
- [x] 6.6 接入校验，未通过时在对应字段上就地提示并阻止保存
- [x] 6.7 实现删除交易回合的二次确认对话框，确认后调用级联删除
- [x] 6.8 保存开仓或平仓时调用 `ensureExists(date)` 确保当日 DailyReview 存在

## 7. 首页时间轴

- [x] 7.1 实现顶部常驻概览条：当前持仓笔数 + 累计已实现盈亏
- [x] 7.2 实现持仓中列表：显示开仓价、数量、开仓日期、持有天数，**禁止出现任何浮动盈亏字样或占位符**
- [x] 7.3 实现时间轴数据聚合：按日期倒序，每个节点携带该日 DailyReview 与当日发生开仓或平仓的交易回合；无交易的日期不产生节点
- [x] 7.4 实现跨日回合在时间轴上出现两次的逻辑（开仓日标「建仓」、平仓日标「平仓」）
- [x] 7.5 实现时间轴节点卡片 UI：日复盘文字 + 图片缩略图 + 当日交易列表（盈亏正负配色）
- [x] 7.6 实现日复盘编辑：四个字段的自动保存（防抖）与离页强制落盘
- [x] 7.7 实现首页空状态：无任何记录时的引导提示

## 8. 交易详情页

- [x] 8.1 实现详情页布局：标的信息、开仓/平仓信息、盈亏（金额 + 百分比）、持有天数、计划止损与目标
- [x] 8.2 展示复盘文字四项与自评分，未填写的字段折叠或弱化显示
- [x] 8.3 展示图片缩略图并接入全屏查看
- [x] 8.4 提供编辑与删除入口

## 9. 统计页

- [x] 9.1 实现统计计算：仅取 `closeDate IS NOT NULL` 的交易，按 design D14 的口径计算总盈亏、胜率（含平局单列）、平均盈亏比、盈亏总额比、单笔期望值
- [x] 9.2 实现金额口径与百分比口径的并列计算与展示
- [x] 9.3 实现边界处理：无已平仓交易时的空状态、无亏损交易时盈亏比的「∞/不适用」呈现，禁止除零与误导性的 0 值
- [x] 9.4 用 Compose Canvas 手绘收益曲线：横轴 closeDate、纵轴按 closeDate 升序逐笔累加的累计已实现盈亏
- [x] 9.5 在收益曲线与总盈亏处明确标注「已实现」，避免被误读为账户净值
- [x] 9.6 为统计计算编写单元测试，覆盖 9.3 的全部边界场景

## 10. 设置页

- [x] 10.1 实现费率设置界面：佣金费率、佣金最低收费、印花税率、过户费率，可恢复默认值
- [x] 10.2 验证修改费率后不回溯改写历史交易已落库的 fee
- [x] 10.3 在设置页明示「数据仅存储于本机，卸载或更换设备将丢失」

## 11. 集成验证与交付

- [x] 11.1 端到端手工验证：建仓 → 补写复盘 → 加图 → 平仓 → 查看统计 → 删除，确认全流程无异常
- [x] 11.2 验证删除后磁盘上无残留图片文件（adb 检查 `filesDir/images/`）
- [x] 11.3 飞行模式下验证股票检索与全部功能正常
- [x] 11.4 逐条对照 5 份 spec 的场景清单验证行为，记录未满足项
- [x] 11.5 `gradlew assembleDebug` 出包并 `adb install -r` 安装到真机或模拟器验证
- [x] 11.6 更新 `ANDROID_SOP.md`：把项目路径与包名从 SimpleNote 改为本项目，补充预置 `stocks.db` 的生成与更新流程
