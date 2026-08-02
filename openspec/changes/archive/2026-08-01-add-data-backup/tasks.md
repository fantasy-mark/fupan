## 1. 备份目录与元数据结构

- [x] 1.1 定义 `BackupMetadata` 数据类：createdAt / schemaVersion / identityHash / tradeCount / dailyReviewCount / imageCount
- [x] 1.2 定义 `BackupPaths`：从 `Context.getExternalFilesDir(null)` 出发，约定 `backup/fupan.db`、`backup/images/`、`backup/metadata.json` 三个固定路径
- [x] 1.3 写一个纯 JVM 单元测试：在 TemporaryFolder 下验证 BackupPaths 的相对路径拼接正确

## 2. BackupManager：核心备份与恢复逻辑

- [x] 2.1 实现 `BackupManager.backup()`：用 Room 的 `openHelper.writableDatabase` 拿到 `SupportSQLiteDatabase`，转 `db.backupTo(File)` 完成热备份；同步把 `filesDir/images/` 拷到 `backup/images/`；最后写 `metadata.json`（先全成功后写 json，保证一致）
- [x] 2.2 实现 `BackupManager.restore()`：先读 `metadata.json` 解析 → 校验 identityHash 与当前 `AppDatabase` 编译产物的 hash 一致 → 不通过抛 `IncompatibleBackupException` 返回错误给 UI → 通过则清空内部 3 张表 + 清空 `filesDir/images/` → 把 `backup/fupan.db` 拷回 `databases/` + `backup/images/` 拷回 `filesDir/images/`
- [x] 2.3 实现 `BackupManager.peek()`：在不实际恢复的情况下读取元数据并返回 `BackupSnapshot`（给恢复提示 UI 用）
- [x] 2.4 实现 `BackupManager.hasBackup()`：纯检查 `backup/metadata.json` 是否存在 —— 用于 4 条件判断中的「外部有」
- [x] 2.5 单元测试：tmp 目录里建一个测试 db，模拟备份 → 删源 → 恢复 → 校验数据一致；identityHash 不匹配时抛 IncompatibleBackupException

## 3. BackupMonitor：脏标志 + 触发

- [x] 3.1 实现 `BackupMonitor`（进程内单例）：`AtomicBoolean dirty`、`lastBackupAt: Long`，提供 `markDirty()` / `markClean()` / `isDirty()`
- [x] 3.2 改造 `TradeRepository` / `DailyReviewRepository` / `ImageRepository` 的写方法（insert/update/delete）后调用 `BackupMonitor.markDirty()`
- [x] 3.3 注入 `BackupMonitor` 到 `AppContainer`，确保各 Repository 共用同一个实例

## 4. 退到后台触发备份

- [x] 4.1 在 `MainActivity` 里加 `ProcessLifecycleOwner` 观察 `ON_STOP`：触发 `BackupManager.backup()`，先看 `BackupMonitor.isDirty()`，dirty 才走
- [x] 4.2 加去抖：`ON_STOP` 后 1 秒延迟再开始备份；期间如果 `ON_START` 到来则取消这次备份（避免切走又切回时做无用功）
- [x] 4.3 备份跑在 `Dispatchers.IO`，失败仅写 logcat 不弹任何用户可见的错误（备份是后台保障，不该骚扰用户）

## 5. 启动时恢复提示

- [x] 5.1 在 `AppContainer` 暴露 `BackupManager`，给 UI 用
- [x] 5.2 `HomeViewModel` 启动时 4 条件检测：内部 3 表 count=0、`hasBackup()`、metadata 可解析、`peek()` 返回的 identityHash == 当前 hash；全满足则 `shouldPromptRestore = true` 并附上 `BackupSnapshot`
- [x] 5.3 `HomeScreen` 在 `shouldPromptRestore=true` 时显示一个顶置横幅（不阻挡列表交互）：「发现 2026-07-31 的备份，含 23 笔交易、12 段复盘、8 张图」+「恢复」/「跳过」两个按钮
- [x] 5.4 「恢复」调用 `BackupManager.restore()` + 刷新首页；「跳过」存 `SharedPreferences` 一个标志 `restore_prompt_dismissed_for_session=true`，本次会话不再弹
- [x] 5.5 恢复成功与失败都通过 `Snackbar` 提示用户（成功：「已恢复 N 笔交易」；失败：显示具体原因）

## 6. settings 页补一段说明

- [x] 6.1 在 `SettingsScreen` 已有「数据丢失警告」卡片后追加一段「自动备份」说明：备份存在 `Android/data/com.example.fupan/files/backup/`；卸载时**可能**被系统清除；在本机中可恢复 v0.2.x 的全部数据
- [x] 6.2 此说明必须始终可见，不允许被折叠（设计约束；当前实现为 Card+Column，天然不折叠 —— 后续修改不得加折叠/展开按钮）

## 7. 端到端验证

- [x] 7.1 真机测：装 v0.2.0 → 建 2 笔交易 + 1 段复盘 + 1 张图 → 退到后台 → 查 `Android/data/.../files/backup/` 存在 metadata.json 且 fupan.db 非空
- [x] 7.2 真机测：装 v0.2.0 + 有备份 → `pm clear`（会清掉内部 + 外部）→ 重新装 → 不应该弹恢复（外部也被清了）
- [x] 7.3 真机测：v0.2.0 + 有备份 → 用 `adb shell pm clear --user-only com.example.fupan` 或类似**只清内部不清外部**的方式 → 重启 app → 应该弹恢复提示
- [x] 7.4 测 schema 不兼容：手动把外部 backup/metadata.json 的 identityHash 改成另一个值 → 启动 app → 应该提示「备份与当前版本不兼容」而不是崩溃
- [x] 7.5 飞行模式不影响备份恢复（理应如此 —— 整个流程零网络，验证一下确实如此）
- [x] 7.6 跑 `gradlew testDebugUnitTest` 确保新增逻辑没破坏 69 个老测试（实际 78/78 全绿，含 9 个新增）

## 8. 收尾

- [x] 8.1 更新 `ANDROID_SOP.md` 的「数据保留说明」与「版本变更记录」
- [x] 8.2 更新 `openspec/specs/` 的主规范（如有需要）：本变更**只新增** `data-backup` 规范，不动既有 5 份 —— 但 `add-daily-review-field-restructure` 那种破坏性升级的提醒应该补到 daily-review spec 的「未来兼容性」段，作为对读者的告警
