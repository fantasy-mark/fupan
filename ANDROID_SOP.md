# 复盘（Fupan）—— 项目总结 & Android 环境配置 SOP

> 适用对象：复盘项目新加入的 Android 开发同学
> 操作系统：Windows 10 / 11（64 位）
> 文档维护：`docs/ANDROID_SOP.md`

---

## 一、项目一句话总结

**复盘** 是一款**离线优先**的 Android 交易复盘 App。手动录入交易回合（一次开仓到一次平仓），按日写复盘，附 K 线截图，应用基于已平仓交易自动算出总盈亏、胜率与盈亏比这三个核心指标。所有数据存 Room 本地数据库，无网络、无账号、无云同步。

### 核心能力

| 维度 | 现状 |
| --- | --- |
| 交易模型 | **回合式** —— 一条记录 = 一次完整的建仓到清仓，不支持盘中加减仓 |
| 字段 | 22 字段：标的、开仓（日期/价/数量）、平仓（日期/价）、计划（止损/目标）、复盘（开仓理由/平仓理由/做对/做错/1–5 评分）、手续费、图片归属 |
| 排序 | 时间轴按日期倒序；持仓中按开仓日期降序；已平仓按平仓日期降序 |
| 跨日回合 | 在开仓日以「建仓」出现、在平仓日以「平仓」各出现一次 |
| 日复盘 | 仅在当天存在开仓或平仓动作时自动创建空壳；有内容的日复盘即使交易被删光也保留并仍可见 |
| 统计 | 总盈亏 / 收益曲线 / 胜率 / 盈亏比 / 盈亏总额比 / 单笔期望值；金额口径与百分比口径并列；边界场景显式分类型（`Value` / `Infinite` / `NotApplicable`）而非 nullable |
| 图片 | 内置存储 + 系统 Photo Picker；长边压到 1080、JPEG 80；缩略图 + 全屏双指缩放查看 |

### 重要设计决策（修改前请读 `openspec/changes/add-trade-journal-app/design.md`）

- **D2**：trade 表无 `status` 列，持仓中/已平仓由 `close_date IS NULL` 推导 —— 状态不可能自相矛盾
- **D3**：盈亏、盈亏百分比、持有天数不落库，读取时计算 —— 消灭「改了开仓价忘了重算盈亏」一整类 bug
- **D4**：`fupan.db`（用户数据）与 `stocks.db`（股票代码表）物理隔离为两个 Room Database —— 升级代码表时不会威胁用户数据
- **D5**：Image 表**不加**外键、不设 CASCADE —— 外键级联会留下孤儿文件，删除必须走 Repository 的级联方法
- **D6**：持仓中**不显示**浮动盈亏 —— 本应用不接行情，浮盈去券商 App 看，坦然承认而不是显示占位符
- **D12b**：交易删除后，空壳日复盘随之删除，有内容的日复盘保留并继续在时间轴上显示
- **D15**：录入表单分两阶段，必填只有 4 个字段（代码、开仓日期、开仓价、数量），其余全选填 —— 30 秒录完，对抗弃坑
- **D16 / 11.4 修订**：插入时按当时费率算 fee 并冻结，**update 时绝不重算** —— 全局费率变更不能回溯改写历史

### 技术栈

| 层 | 选型 | 版本 |
| --- | --- | --- |
| 语言 | Kotlin | 2.0.20 |
| UI | Jetpack Compose（Material 3 BOM） | 2024.09.00 |
| 导航 | Navigation Compose | 2.8.0 |
| 数据 | Room + KSP | Room 2.6.1，KSP 2.0.20-1.0.25 |
| 异步 | kotlinx-coroutines-android | 1.8.1 |
| 图片加载 | Coil | 2.7.0 |
| 设置存储 | DataStore Preferences | 1.1.1 |
| EXIF 方向 | androidx.exifinterface | 1.3.7 |
| 架构 | 单 Activity + NavHost，手写 DI（`di/AppContainer.kt`），无第三方 DI 框架 |
| 测试 | JUnit 4 + Robolectric 4.13 + Turbine 1.1.0 | 单测 69 个全绿 |
| 构建 | Android Gradle Plugin / Gradle / KSP | 8.5.2 / 8.7 / 2.0.20-1.0.25 |

### 包名 / SDK

- `applicationId` / `namespace`：`com.example.fupan`
- `compileSdk = 34`，`minSdk = 26`（Android 8.0），`targetSdk = 34`
- `versionCode = 1`，`versionName = "0.1.0"`

### 项目结构

```
fupan/
├── ANDROID_SOP.md                本文件
├── openspec/
│   ├── config.yaml
│   └── changes/add-trade-journal-app/    本变更的所有产出物
│       ├── proposal.md            what & why
│       ├── design.md              16 条技术决策
│       ├── tasks.md               71 个任务
│       └── specs/                 5 份 spec / 66 个场景
├── tools/
│   └── gen_stocks.py              预置股票代码表生成脚本（构建期跑）
├── gradle/
│   └── libs.versions.toml         版本目录（不写死版本号都在这里）
├── settings.gradle.kts            仓库镜像（阿里云优先）
├── gradle.properties              JVM/网络/代理配置
├── build.gradle.kts
└── app/
    ├── build.gradle.kts
    ├── src/main/
    │   ├── AndroidManifest.xml    不声明任何权限（spec 强制）
    │   ├── assets/stocks.db       预置 5533 只 A 股代码表
    │   ├── res/                   主题、字符串、launcher 图标
    │   └── java/com/example/fupan/
    │       ├── FupanApp.kt        Application
    │       ├── MainActivity.kt    单 Activity + NavHost
    │       ├── di/
    │       │   ├── AppContainer.kt        手写 DI 容器
    │       │   └── ViewModelFactories.kt
    │       ├── data/
    │       │   ├── AppDatabase.kt          用户库（fupan.db，4 表）
    │       │   ├── Trade / TradeDao / TradeRepository
    │       │   ├── DailyReview / DailyReviewDao / DailyReviewRepository
    │       │   ├── Image / ImageDao / ImageFileStore / ImageImporter / ImageRepository
    │       │   └── SettingsRepository     费率设置
    │       ├── data/stock/
    │       │   ├── StockInfo / StockDao / StockDatabase / StockRepository
    │       │   └── （只读预置库，不走 Migration）
    │       ├── domain/
    │       │   ├── TradeCalc.kt            pnl/pnlPct/holdDays 等派生
    │       │   ├── FeeCalculator.kt        手续费（佣金/最低/印花税/过户）
    │       │   ├── TradeValidator.kt        输入校验
    │       │   └── TradeStatistics.kt      统计聚合 + `Ratio` sealed
    │       └── ui/
    │           ├── FupanNavHost.kt
    │           ├── home/    交易时间轴首页
    │           ├── trade/   录入 / 编辑 / 详情 / 平仓补录
    │           ├── stats/   统计页（Canvas 手绘收益曲线）
    │           ├── settings/费率设置
    │           ├── daily/   日复盘编辑
    │           ├── image/   缩略图 + 全屏查看
    │           ├── stock/   股票检索组件
    │           ├── common/  Formatters / DateField
    │           └── theme/   颜色 / 主题 / 等宽数字样式
    ├── src/test/                  单元测试（69 个）
    └── schemas/                   Room 导出的 schema JSON
```

---

### 数据保留说明

v0.2.0+ 自动备份到应用专属外部存储（`Android/data/com.example.fupan/files/backup/`）：

- **触发**：退到后台时若数据有变更，自动备份 fupan.db + 全部图片
- **恢复**：下次冷启动时若内部数据库为空、外部有有效备份，会弹提示问是否恢复
- **schema 兼容性**：identityHash 一致才能恢复；破坏性 schema 升级时老备份**不可恢复**，升级前应先做一次手动备份
- **卸载风险**：外部存储在卸载时**可能**被系统清除（取决于用户是否勾「清除数据」），应用无法保证 100% 不丢
- **零网络**：整个备份/恢复流程不联网，飞行模式下正常工作

详见 `openspec/changes/add-data-backup/`。

## 二、Android 环境配置 SOP（Windows）

### 0. 推荐目录结构

| 工具 | 推荐安装路径 |
| --- | --- |
| JDK 17 | `C:\soft\jdk17\jdk-17.0.11+9` |
| Android SDK | `C:\soft\android` |
| Gradle 8.7 | `C:\soft\gradle\gradle-8.7` |
| 项目代码 | `C:\Users\Administrator\project\fupan` |

> 路径**不要带空格或中文**，否则 Gradle/SDK 工具链会触发奇奇怪怪的解析错误。

### 1. 安装 JDK 17

下载 Temurin 17 / Zulu 17 任一 LTS 版本。验证：

```bat
java -version
```

预期：`openjdk version "17.x"`。

### 2. 安装 Android SDK

1. 从 https://developer.android.com/studio#command-line-tools-only 下载 **Command line tools (Windows)** 最新版
2. 解压后整理为 `C:\soft\android\cmdline-tools\latest\bin`、`...\lib` 结构（必须叫 `latest`）
3. 环境变量：`ANDROID_HOME=C:\soft\android`，`PATH` 加 `%ANDROID_HOME%\cmdline-tools\latest\bin` 和 `%ANDROID_HOME%\platform-tools`
4. 接受 license：`sdkmanager --licenses` 一路 `y`
5. 装必需组件：

```bat
sdkmanager "platform-tools" "platforms;android-34" "build-tools;34.0.0"
```

### 3. 安装 Gradle 8.7

下载 `gradle-8.7-bin.zip`（https://services.gradle.org/distributions/gradle-8.7-bin.zip）解压到 `C:\soft\gradle\gradle-8.7`，加到 `PATH`。`gradle -v` 应输出 `Gradle 8.7`。

### 4. 仓库镜像（重要 —— 本项目已配置）

`settings.gradle.kts` 已把阿里云镜像**置于官方源之前**。原因：本机实测 `dl.google.com` 吞吐仅约 27 KB/s，单个 2.4MB 的 aar 都拉不完就超时，而 `maven.aliyun.com` 约 134 KB/s 可完整下载。

> 如果你网络能直连官方源且更快，删掉 `settings.gradle.kts` 里的 `maven("https://maven.aliyun.com/...")` 三行即可，其余配置无需改动。镜像同步存在延迟，刚发布的版本可能暂时缺失，此时会自动回落到官方源。

`gradle.properties` 已加长 HTTP 超时（120s）：

```properties
systemProp.org.gradle.internal.http.connectionTimeout=120000
systemProp.org.gradle.internal.http.socketTimeout=120000
```

### 5. 配置 `local.properties`

仓库根 `local.properties` 内容（**已存在，不要提交**）：

```properties
sdk.dir=C\:\\soft\\android
```

Windows 路径中的冒号必须用 `\\:` 转义。

### 6. 验证整条工具链

```bat
java -version
gradle -v
sdkmanager --list_installed
```

预期：

```
  openjdk version "17.x"
  Gradle 8.7
  platforms;android-34 / build-tools;34.0.0 / platform-tools
```

### 7. 构建 Debug APK

```bat
cd C:\Users\Administrator\project\fupan
gradlew.bat assembleDebug
```

成功后产物：`app\build\outputs\apk\debug\app-debug.apk`（约 18MB）。

如果构建失败，优先检查：
1. `JAVA_HOME` 指向 **JDK 17**（AGP 8.5 不接受 JDK 11/21）
2. `local.properties` 的 `sdk.dir` 是否正确
3. `gradle.properties` 中 `android.useAndroidX=true` 是否存在
4. 杀进程、关代理后重试：网络问题用阿里云镜像（见 §4）

### 8. 安装到设备

```bat
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

### 9. 验证零权限声明

```bat
"C:\soft\android\build-tools\34.0.0\aapt.exe" dump permissions app\build\outputs\apk\debug\app-debug.apk
```

**预期**：除 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（AndroidX 自动生成的签名级权限）外，无任何 `INTERNET` / 存储权限。该项目刻意不申请网络权限（design D6/D8），股票代码表随 APK 打包，运行时完全离线。

---

## 三、预置股票代码表（仅构建期联网）

`app/src/main/assets/stocks.db` 是一份随 APK 打包的只读 SQLite 库，含 5533 只 A 股代码 + 名称 + 市场 + 拼音首字母 + 全拼（**约 540KB 原始 / 272KB 压缩**）。首次启动时 Room 通过 `createFromAsset` 拷贝到 `databases/stocks.db` 并打开（`identityHash` 在构建时与 Room 编译产物一致即校验通过）。

**应用运行时不联网**。脚本只在开发者本机构建时联网拉数据。

### 更新代码表的流程

```bat
:: 一次性安装拼音依赖
pip install pypinyin

:: 全量重新生成（耗时约 1 分钟）
cd C:\Users\Administrator\project\fupan
python tools\gen_stocks.py

:: 快速验证链路（只拉 3 页 = 300 只）
python tools\gen_stocks.py --pages 3

:: 复用已缓存的分页
python tools\gen_stocks.py --from-cache
```

输出示例：

```
完成：5533 只，528 KB
市场分布：BJ=331, SH=2309, SZ=2893
抽样：
   000001 SZ       平安银行  abbr=payh full=pinganyinhang
   300750 SZ       宁德时代  abbr=ndsd full=ningdeshidai
   600519 SH       贵州茅台  abbr=gzmt full=guizhoumaotai
```

**数据源**：新浪批量行情接口（非公开），仅用于构建期拉取。已发布 APK 里的 `stocks.db` 不会受接口改版影响 —— 升级只是替换 assets 文件，用户数据（`fupan.db`）不在同一文件里。

**全拼生成坑**：`lazy_pinyin` 对中文字符返回拼音，名称里混有英数符时必须按字符降级为小写字母，否则会混过过滤。脚本已处理（含 NFKC 归一化，全角字母 Ａ 转 ASCII A）。

**schema 自校验**：脚本从 Room 自己导出的 `app/schemas/com.example.fupan.data.stock.StockDatabase/1.json` 读取建表语句和 `identityHash`，而不是手写 —— 改了 `StockInfo` 实体只需重跑脚本，预置库 schema 不可能漂移。

---

## 四、单元测试

```bat
cd C:\Users\Administrator\project\fupan
gradlew.bat testDebugUnitTest
```

当前 69 个测试全绿（7 个测试套件）。新增代码时务必**先写测试再实现**，纯逻辑（`domain/`、`ImageFileStore`）可直接 JUnit，依赖 Room 的（`TradeRepository` 之类）走 Robolectric。

```kotlin
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MyRepositoryTest {
    private lateinit var db: AppDatabase
    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).build()
    }
    @After fun tearDown() { db.close() }
}
```

**坑**：Robolectric 下 DataStore 跨测试持久化（共享 `filesDir`），`setUp` 里显式 `resetFeeRates()` 或换新目录，否则后续测试被污染。

---

## 五、端到端真机验证

**真机上唯一能验证的事**：APK 能否安装、预置库能否被 Room 正确打开、UI 能否交互、级联删除能否真清掉文件。**自动化做不掉，必须有人用 adb 走一遍**。

### 准备

1. 开发者选项 → USB 调试
2. `adb devices` 确认设备已连
3. `adb install -r app\build\outputs\apk\debug\app-debug.apk`

### 跑端到端时的关键注意

- 每次软键盘状态变化后（输入框获得焦点），`adjustResize` 会移动所有底部按钮，**坐标必须重新取**。
- `uiautomator dump` 失败时**会留下上一次的旧文件**，造成「明明跑飞了却以为还在同一页」的错觉。每次 dump 前先 `rm -f /sdcard/window_dump.xml`。
- `adb shell input text` 遇到空格会截断，要传含空格的字符串需用 `%s` 占位。
- `FATAL EXCEPTION` 用 `grep -A3 "FATAL EXCEPTION" | grep "Process: <pkg>"` 按包名过滤，否则会捕获到系统服务（华为账号等）的崩溃。
- **驱动 adb 自动化前先校验前台 Activity 是自己的包**，不匹配就中止 —— 误点进用户当前在用的应用会产生严重后果。

### 关键场景验收清单

| 场景 | 怎么验 |
| --- | --- |
| 预置库 | `run-as <pkg> sqlite3 databases/stocks.db "select count(1) from stock_info"` → 5533 |
| 预置 schema 校验 | 应用不闪退，能在搜索框输「gzmt」看到贵州茅台 |
| 零网络 | 飞行模式下 `gzmt` 仍能搜到 |
| 派生计算 | 改开仓价后盈亏自动变（不重新保存） |
| 级联删除 | 删交易后 `files/images/<日期>/` 目录空且被清理 |
| D12b | 删唯一一笔交易后查库：空壳日复盘 `daily_review=0`，有内容的 `daily_review=1` |
| 费率不回溯 | 改全局费率后建新交易，新旧 fee 都符合预期（见 `TradeRepositoryFeeTest`） |

---

## 六、CI（GitHub Actions）

每次 push main 或 PR 都会自动跑：
- `./gradlew testDebugUnitTest`（78 个单测）
- `./gradlew assembleDebug`（生成 debug APK）
- 上传 APK 作为 workflow artifact（保留 7 天）

打 `git tag v0.4.0 && git push --tags` 触发额外流程：自动创建 GitHub Release 并附 APK。

> 首次跑 6-8 分钟（拉依赖 + 构建），后续命中缓存约 2 分钟。
> tag 不以 `v*.*.*` 开头不会触发（`release-test`、`1.0.0` 都被忽略），避免误推。
> 参考：`openspec/changes/add-github-ci/` 含完整规范与设计。

## 七、常见排错速查

| 现象 | 原因 / 处置 |
| --- | --- |
| `IllegalStateException: Vertically scrollable component was measured with an infinity maximum height constraints` | 通常是 `LazyColumn` 套在 `Column(verticalScroll())` 里。改用 `Column + forEach`（适合结果有上限的列表）或把 `LazyColumn` 提升为根 |
| Compose 取的按钮 a11y 节点没有 `clickable=true` | 改用 `text` 或 `content-desc` 直接定位，不加 `clickable` 条件 |
| `withTransaction` 找不到 | 导入 `androidx.room.withTransaction` |
| `sdkmanager` 找不到命令 | `cmdline-tools/latest/bin` 没在 PATH，或目录名不是 `latest` |
| `Unsupported Java version` | `JAVA_HOME` 指向了 JDK 11/21，AGP 8.5 要求 JDK 17 |
| `Failed to install the following Android SDK packages` | 重跑 `sdkmanager --licenses`，全部输入 `y` |
| `SDK location not found` | 缺 `local.properties` 的 `sdk.dir`，或 `ANDROID_HOME` 未设 |
| Gradle wrapper 下载超时 | 手动预装 Gradle 8.7，或用阿里云镜像（见 §4） |
| Compose 编译报 Kotlin 版本不匹配 | Kotlin 与 Compose Compiler 版本必须一致，本项目锁 **Kotlin 2.0.20** + **`org.jetbrains.kotlin.plugin.compose` 插件** |
| Room 编译报 KSP 报错 | `gradle/libs.versions.toml` 中 KSP 版本必须匹配 Kotlin 版本：`ksp = "2.0.20-1.0.25"` |
| `adb install` 期间设备掉线 | adb 会在设备回来后用上一个包路径再试；先看 `adb devices` 确认设备，重新 `adb install -r` |
| `input text` 含空格被截断 | 改用 `input text "a%sb%sc"` 加 `%s` |
| 飞行模式仍能搜到股票 | 是预期的 —— 预置库是 assets 随包打入，不联网 |
| Robolectric 测试间 DataStore 污染 | `setUp()` 里 `resetFeeRates()` 或换 `cacheDir` |
| Git Bash 下 `/sdcard/...` 被转成 `C:/Program Files/Git/sdcard/...` | `adb` 命令前加 `MSYS_NO_PATHCONV=1` |
| Python urllib TLS 握手超时但 curl 正常 | 用 `subprocess` 调 curl |

---

## 七、参考命令汇总（拷贝即用）

```bat
:: 一次性配置本会话
set JAVA_HOME=C:\soft\jdk17\jdk-17.0.11+9
set ANDROID_HOME=C:\soft\android
set GRADLE_HOME=C:\soft\gradle\gradle-8.7
set PATH=%JAVA_HOME%\bin;%ANDROID_HOME%\cmdline-tools\latest\bin;%ANDROID_HOME%\platform-tools;%GRADLE_HOME%\bin;%PATH%

:: 验证
java -version
gradle -v
sdkmanager --version
adb devices

:: 构建 & 安装
cd C:\Users\Administrator\project\fupan
gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk

:: 测试
gradlew.bat testDebugUnitTest

:: 代码表生成（构建期）
pip install pypinyin
python tools\gen_stocks.py

:: 卸载（清干净）
adb shell pm clear com.example.fupan
```

---

## 八、变更记录

| 日期 | 变更 | 作者 |
| --- | --- | --- |
| 2026-08-01 | 初版（基于 SimpleNote SOP 改写：包名/路径换 fupan、补预置 stocks.db 流程、补零权限声明验证、补真机端到端验收清单、补排错速查） | Claude |
| 2026-08-01 | 补「数据保留说明」段（v0.2.0+ 自动备份到外部存储，schema 升级兼容性、卸载风险说明） | Claude |
| 2026-08-04 | 补「CI（GitHub Actions）」段（push main / tag `v*.*.*` 触发构建 + 7 天 artifact；tag 出 GitHub Release） | Claude |
| 2026-08-07 | **v0.4.0 重要升级警告**：日复盘「预案」字段被删除，**v0.3.0 → v0.4.0 升级 = 数据全丢**（destructive migration；外部 v2 备份在 v3 上 identityHash 不匹配被拒；用户决定放弃复杂的数据迁移）。升 v0.4.0 前**必须**在 v0.3.0 上自行截图/导出复盘内容 | Claude |
