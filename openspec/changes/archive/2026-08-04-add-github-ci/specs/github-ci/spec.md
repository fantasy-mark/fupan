## 目的
定义 GitHub Actions 跑 Android 构建+测试的工作流行为约束：PR 与 push main 出 workflow artifacts（7 天），push tag v*.*.* 额外触发 GitHub Release 并附 APK。本变更只关心构建管线本身，不涉及 release 签名与分发渠道。
## 新增需求

### 需求:PR 与 push main 触发 CI
系统必须配置 GitHub Actions 工作流，使任何对 main 分支的 push 或对任意分支的 pull_request 都触发一次构建+测试，并产出可下载的 debug APK 作为 workflow artifact。

#### 场景:PR 触发构建
- **当** 开发者向 main 提交一个 PR
- **那么** GitHub Actions 在 PR 上跑 `./gradlew testDebugUnitTest assembleDebug`；失败时 PR 状态显示「Checks failed」；成功时产出 `app-debug.apk` 作为 artifacts（保留 7 天）

#### 场景:push main 触发构建
- **当** 开发者把改动 push 到 main 分支
- **那么** GitHub Actions 跑相同测试与构建，APK 同样作为 artifacts 上传

#### 场景:不创建 Release
- **当** 触发条件是 push main 或 PR（不是 tag）
- **那么** 系统禁止自动创建 GitHub Release —— Releases 列表不被日构建污染

### 需求:tag 推送触发 Release
系统必须配置 GitHub Actions 工作流，使 push 一个以 `v` 开头且符合 semver 形式的 tag（如 `v0.4.0`）时，额外触发一次构建，并把通过测试的 debug APK 作为可下载资产附加到一个新创建的 GitHub Release。

#### 场景:tag 触发构建并发布
- **当** 开发者 push tag `v0.4.0`
- **那么** GitHub Actions 跑 `./gradlew testDebugUnitTest assembleDebug`；测试失败时**不**创建 Release 并使 tag 处于「发布失败」状态；测试成功时自动创建 GitHub Release，标题与 tag 名一致，APK 命名为 `app-debug-v0.4.0.apk` 附加上去

#### 场景:tag 格式不合法
- **当** 开发者 push 一个不匹配 `v*.*.*` 的 tag（如 `release-test`、`1.0.0`）
- **那么** 工作流**不**被触发（GitHub Actions 的 tag 过滤会跳过），不会创建空 Release

### 需求:Gradle 缓存复用
系统必须配置 Gradle 依赖缓存与构建缓存，使跨多次运行能复用已下载的依赖与增量构建产物，避免每次跑 6-8 分钟的完整依赖拉取。

#### 场景:缓存命中加速
- **当** 第二次 PR 构建运行（依赖未变）
- **那么** 缓存命中，Gradle 依赖解析与下载步骤在 30 秒内完成

#### 场景:首次 PR 较慢但合理
- **当** 第一次 PR 触发构建（无任何缓存）
- **那么** 工作流依然成功，依赖下载 + 构建在合理时间（10 分钟内）完成；状态显示**完整时间**作为后续优化基线

### 需求:Java 与 Gradle 版本与本地一致
系统必须在 CI 环境中使用与本地 `ANDROID_SOP.md` 一致的 JDK 17 与 Gradle 8.7，**不**浮动版本，避免「本地能编、CI 编不出」的链路漂移。

#### 场景:CI 使用固定版本
- **当** 工作流执行
- **那么** JDK 17 通过 `actions/setup-java@v4` 安装（distribution=temurin），Gradle 通过 `gradle/actions/setup-gradle@v3` 包装（gradle-version=8.7，gradle-home-directory-cleanup=true）

#### 场景:本地与 CI 行为一致
- **当** 在本地用 `gradlew assembleDebug` 跑过的代码 push 到 GitHub
- **那么** CI 的 build 与本地行为必须一致；任何差异（gradle 插件版本漂移、缓存命中差异）必须能被单一变量归因

### 需求:工作流文件路径与命名
系统必须将工作流文件置于 `.github/workflows/` 目录下，文件名清晰表明用途。系统禁止在仓库根或其他位置放工作流文件（GitHub 不识别）。

#### 场景:文件位置
- **当** 工作流文件存在
- **那么** 路径必须为 `.github/workflows/build.yml`（或 `ci.yml`，二者选一，**不**重复）

### 需求:本地仓库与远程无关
系统**必须不**修改 `.git/config`、**必须不**自动 push。配置远程仓库与推送**必须**由用户单独执行 `git remote add origin <url> && git push -u origin master`。本变更在工作流文件 commit 之后即视为完成，CI 是否真的运行由用户后续 push 决定。

#### 场景:远程推送不在本变更
- **当** 工作流文件 commit 后
- **那么** CI **不**自动运行（因无触发）；用户必须先 `git push` 到 GitHub 之后才能验证工作流

## 修改需求
<!-- 本变更不修改任何已有规范 -->

## 移除需求
<!-- 本变更不移除任何已有规范 -->
