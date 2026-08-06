## 为什么

仓库目前**没有任何 CI 流程**：每次构建要本地跑 `gradlew assembleDebug`，每次分发要把 APK 拷来拷去。这违背「所有动作都能在云端跑」的现代 Android 开发实践。

具体到本项目：
- 真机验收已经依赖外部 Android 设备，**远程构建 + 远程设备** 配对才是自然的端到端工作流
- 项目已经 push 到 git 但 GitHub 上**没有构建证据** —— 阅读者点进仓库只能看到源码
- 单测 78 个目前**只在本地跑过**，每次 push 没人替我验证
- debug APK 还需要 `gradlew assembleDebug` + `adb install` 两步，要让「非开发者」也能拿到 APK，需要自动化

## 变更内容

新增 GitHub Actions 工作流，自动构建 Android debug APK：

- **PR / push main**：CI 跑 `./gradlew testDebugUnitTest` + `assembleDebug`；产物作为 workflow artifacts 上传（保留 7 天），便于下载测试
- **push tag `v*.*.*`**（如 `v0.4.0`）：额外触发一次构建，成功后自动创建 **GitHub Release** 并把 APK 作为可下载资产挂上去
- **测试脚本**：用 `actions/checkout` + `actions/setup-java` + Gradle 缓存（`gradle/actions/setup-gradle`）跑标准 `./gradlew` 命令，**不引入自定义脚本**
- **不**碰 release 签名（debug APK 不需要 keystore）；**不**碰 release 优化（R8/proguard）
- **不**引入 Node / 第三方工具；只用 GitHub 官方 action

明确**不**做的事：

- **不**做 release signing / Play Store 发布（debug 已经够用，避免引入 keystore 管理的复杂度与安全事故）
- **不**做 multi-ABI 拆分 APK（debug 通用 APK 即可）
- **不**做 lint / detekt / ktlint 检查（项目目前没有强约束的代码风格规范，引入 CI 容易误报）
- **不**做 deploy-to-device 之类的 push 工作流（设备分散，本地 adb 仍然更灵活）

## 功能 (Capabilities)

### 新增功能

- `github-ci`: GitHub Actions 跑 Android 构建+测试，main/PR 出 artifacts，tag 出 Release

### 修改功能

无。本变更只新增工作流文件，不改动应用代码或既有规范。

## 影响

- **新文件**：
  - `.github/workflows/build.yml` —— 单一工作流文件，按 ref 类型分支处理（main/PR vs tag）
  - 可能的 `.github/dependabot.yml` 增量（**不在本变更范围内**，留后续）
- **构建产物**：debug APK ~19MB；Artifact retention 7 天（GitHub 默认上限）
- **远程资源**：每次 PR 触发约 6-8 分钟构建时间（Gradle 首次下载依赖、缓存命中后约 2 分钟）；GitHub Actions 免费层 2000 分钟/月足够
- **敏感信息**：本变更**不**接触任何 secret；未来如果引入 release signing，会需要 keystore + 密码 secret，那时再单独提案
- **现有 spec 影响**：无。本变更不触及 app 代码、不动 Room schema、不动备份/恢复逻辑
- **Git 仓库**：「本地 git 仓库」已 commit 在 master；远程仓库（GitHub）的初始化由用户单独执行 `git remote add origin <url> && git push -u origin master` —— **本变更不自动配置远程**
