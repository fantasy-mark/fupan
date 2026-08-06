## 上下文

仓库已经有：
- `app/build.gradle.kts` 配置好 Compose + Room + KSP + 阿里云 maven 镜像
- `gradle/libs.versions.toml` 版本目录
- `ANDROID_SOP.md` 锁定了 JDK 17 / Gradle 8.7
- 78 个单测，跑 `./gradlew testDebugUnitTest` 即可
- 一份 debug APK 构建命令：`./gradlew assembleDebug` 产 `app/build/outputs/apk/debug/app-debug.apk`

但这些**全部在本地跑**。GitHub 仓库上没有任何证据证明「这个仓库能编出能装的 APK」。

GitHub Actions 在公开仓库**免费层 2000 分钟/月**、单次 7G 内存、Ubuntu 22.04 + Android SDK 已预装，对 Android 项目开箱即用。

## 目标 / 非目标

**目标：**

- PR 与 push main 时自动跑单测 + 构建，APK 作为 artifacts 上传
- push tag `v*.*.*` 时自动出 GitHub Release，APK 附加
- 用 GitHub 官方 action（`actions/checkout` / `actions/setup-java` / `gradle/actions/setup-gradle`），不引第三方
- JDK 17 / Gradle 8.7 与本地 `ANDROID_SOP.md` 锁一致
- 单文件工作流（`.github/workflows/build.yml`），按 ref 分支

**非目标：**

- release 签名 / Play Store 发布 —— 引入 keystore 管理是独立大变更
- multi-ABI 拆分 APK
- lint / detekt / ktlint
- 自动部署到测试设备
- 配置远程仓库 —— 用户单独做

## 决策

### D1. 单工作流文件，按 ref 分支处理

**选择**：一个 `.github/workflows/build.yml`，内部用 `on: push: branches/tags` 触发；用 `if: startsWith(github.ref, 'refs/tags/v')` 区分 tag 流程。

**替代方案**：
- (a) 两个文件 `pr.yml` + `release.yml`，职责更清晰
- (b) Reusable workflow

**理由**：(a) 多文件 = 多触发，PR 也会触发 release.yml 之类，反而乱；(b) 现阶段只一个工作流，Reusable 是过度设计。单文件 + if 条件已经足够清晰。

**约束**：工作流文件**必须**在 `.github/workflows/` 下，否则 GitHub 不识别。**禁止**放在仓库根或其他位置。

### D2. 用 `gradle/actions/setup-gradle@v3` 替代 `actions/setup-java + gradle wrapper` 两步式

**选择**：直接用 `gradle/actions/setup-gradle@v3`。

**替代方案**：
- (a) `actions/setup-java@v4` + `./gradlew`（用 wrapper 自带的 gradle）
- (b) `gradle/actions/setup-gradle@v3`（**自动下载并缓存 gradle**）

**理由**：(a) 每次 runner 重新从 gradle.org 下载 wrapper zip ≈ 80MB，慢；(b) action 自带缓存，命中后基本秒级。但 **wrapper 仍是仓库里** —— `gradle/wrapper/` 提交进去，但**不**用 wrapper zip 里的 gradle 本身。两者不冲突。

### D3. 缓存策略：用 action 内置的缓存（**不**手写 `actions/cache@v4`）

**选择**：`gradle/actions/setup-gradle@v3` 默认启用缓存（gradle 依赖 + 构建缓存），无需额外 step。

**替代方案**：
- (a) 手写 `actions/cache@v4` 缓存 `~/.gradle/caches`
- (b) 启用 Gradle Build Cache（`org.gradle.caching=true`）

**理由**：(a) 自己配 cache key/path 容易写错；(b) gradle.properties 已经在 `org.gradle.caching=true`，配合 action 内置缓存已足够。**少配一项 = 少一个出错点**。

### D4. Tag 触发条件：`v*.*.*`（非全数字 tag 忽略）

**选择**：`on: push: tags: ['v*.*.*']` —— `release-test`、`1.0.0` 都不触发。

**替代方案**：
- (a) `tags: ['*']` —— 任何 tag 都触发
- (b) `tags: ['v*.*.*']` —— 严格 semver

**理由**：(a) 太宽，开发者可能为别的事打 tag；(b) 强制 semver 习惯，**意外 tag 不会创建空 Release**。**spec 已要求**「不匹配 `v*.*.*` 时不触发」。

### D5. Gradle 命令用 wrapper 还是 action 提供的？

**选择**：用 `./gradlew testDebugUnitTest assembleDebug`（wrapper），不用 action 注入的 `gradle` 命令。

**替代方案**：
- (a) `gradle testDebugUnitTest assembleDebug`（直接用 action 提供的 gradle）
- (b) `./gradlew ...`（wrapper）

**理由**：(a) action 提供的 gradle 路径可能不在 PATH 中，写出来不简洁；(b) wrapper 是仓库里固定 8.7，与本地完全一致 —— **避免任何版本漂移**。`ANDROID_SOP.md` 也明确推荐 wrapper。

### D6. 不写 `local.properties`

**选择**：CI 不需要 `local.properties`（项目里 `sdk.dir` 是给本地 IDE 用的）。GitHub Actions runner 已经预装 Android SDK。

**理由**：`gradle/actions/setup-gradle` 配合 `ANDROID_HOME` 环境变量自动发现 SDK；写 `local.properties` 进库**违反 gitignore 原则**且对 CI 无意义。

### D7. 不写 `~/.gradle/init.d/`

**选择**：CI 不用任何 gradle init script，仓库也不提交 init.d。

**理由**：阿里云镜像已经在 `settings.gradle.kts` 里，**不**需要 init script 注入镜像。少一项 = 少一个出错点。

### D8. Android SDK 依赖预装在 `ubuntu-latest` runner

**选择**：`runs-on: ubuntu-latest`。

**理由**：GitHub 自 2023 起在 Ubuntu 22.04 runner 上预装 `android-sdk` 与各 API level；`actions/setup-java@v4` + `gradle/actions/setup-gradle@v3` 会自动配置 `ANDROID_HOME` / `ANDROID_SDK_ROOT` 让 Gradle 找到。**不需要单独 `android-actions/setup-android@v3` step**，避免冗余。**如果**某个未来依赖需要额外 SDK 组件，再加那个 step。

### D9. Artifact 命名

**选择**：APK 命名为 `app-debug-{ref_name}.apk`，**包含 ref name** 便于辨识。Tag 时会是 `app-debug-v0.4.0.apk`，main 时会是 `app-debug-master.apk` 或 `app-debug-PR-42.apk`。

**替代方案**：固定名 `app-debug.apk`（简单但同名覆盖问题）

**理由**：不同构建的 artifact 落到同一目录时同名文件会**互相覆盖**。带 ref 名称才能保留历史。

### D10. 工作流文件命名：`build.yml`

**选择**：`.github/workflows/build.yml`。

**理由**：「build」足够通用；用 `ci.yml` 也不错但语义偏「集成测试」—— 本工作流核心动作就是「build」，更准确。

## 风险 / 权衡

- **首次构建慢** → 缓解：单次 6-8 分钟可接受；用户可先去开 PR，等 CI 跑完。**文档里写明** 第一次拉依赖时间长。
- **国内拉 Android SDK 慢** → 缓解：`ubuntu-latest` runner 在 GitHub 美国数据中心，**不像本地**要绕 dl.google.com；实测可正常。但万一超时，可以加 `repositories.maven { url = 'https://maven.aliyun.com/.../google' }` 镜像（项目 settings.gradle.kts 已加，CI 自动受益）。
- **GitHub Actions 资源限制**（免费层 2000 分钟/月）→ 缓解：单次 6-8 分钟，300 次/月富余。**本项目 PR 频率远低**，不构成约束。
- **Gradle 缓存膨胀** → 缓解：action 自动管理，**不**需要手动清理。
- **tag 一旦推上去就触发了** → 缓解：semver 形式 `v*.*.*` 防止误推；删除 tag 也**不会**触发（GitHub 默认行为），但**会**删除已创建的 Release 与 artifact（如果想保留需要软删除）。
- **签名密钥未引入** → 是设计取舍（明确为非目标）。未来加 release 签名的提案需单独做。
- **单 ABI 通用 APK**（不分 arm64/armv7/x86）→ debug APK 本就兼容所有 ABI，**无问题**。

## 迁移计划

新文件、零迁移。步骤：

1. 用户提交并 push 本变更到 GitHub
2. 首次 push main 触发 CI，跑通后 artifact 可下载
3. 开发者打 `git tag v0.4.0 && git push --tags` 验证 Release 自动出
4. 验证 PR 上传 artifact、tag 出 Release
5. （不在本变更）用户后续可单独加 lint 步骤、cache 优化、release 签名

## 待定问题

- **是否要在 PR 上同时跑 lint/format check？** —— 用户没勾，本变更**不加**。后续可单独提案
- **缓存 retention 7 天是否够？** —— 调试场景够；发布场景由 Release 兜底。如果嫌短可调
- **是否要 build matrix（不同 JDK 版本）？** —— JDK 17 与 `ANDROID_SOP.md` 锁一致，**不**做
- **Gradle Build Cache 是否启用远程缓存？** —— debug build 没必要；release 才需要共享缓存
