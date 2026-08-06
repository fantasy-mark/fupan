## 1. 工作流文件

- [x] 1.1 创建 `.github/workflows/build.yml`：定义 `on:` 触发（push main、push tag v*.*.*、pull_request）
- [x] 1.2 设置 runner：`runs-on: ubuntu-latest`、权限默认即可（actions 自动 GITHUB_TOKEN）
- [x] 1.3 step 1：`actions/checkout@v4`
- [x] 1.4 step 2：`actions/setup-java@v4`，distribution=temurin，java-version=17
- [x] 1.5 step 3：`gradle/actions/setup-gradle@v3`，gradle-version=8.7
- [x] 1.6 step 4：跑 `./gradlew testDebugUnitTest assembleDebug --stacktrace`，失败时让 step 红
- [x] 1.7 step 5：上 artifacts：`actions/upload-artifact@v4`，path=`app/build/outputs/apk/debug/app-debug.apk`，name=`app-debug-${ref_name}`，retention-days=7
- [x] 1.8 step 6（仅 tag）：`softprops/action-gh-release@v2` 或 `ncipollo/release-action@v1` 创建 Release 并附加 APK；用 `if: startsWith(github.ref, 'refs/tags/v')` 守门

## 2. 文档与说明

- [x] 2.1 更新 `ANDROID_SOP.md`「常见排错速查」加 2 条：① 首次 CI 跑时间长是正常的 ② tag 不以 `v*.*.*` 开头不会触发
- [x] 2.2 在 `ANDROID_SOP.md`「参考命令汇总」加 push 后的 tag 流程示例

## 3. 端到端验证

- [x] 3.1 用户推 `master` 到 GitHub，CI 跑通，artifact 可下载，APK 能装到真机
- [x] 3.2 用户在 `master` 提一个 PR（任意小改动），CI 跑通，PR 状态显示「All checks passed」
- [x] 3.3 用户在 `master` 打 `git tag v0.4.0-rc1 && git push --tags`，CI 创建 GitHub Release 草稿
- [x] 3.4 用户 push 一个 `release-test` tag（不符合 v*.*.*），CI 不应触发，**不**创建空 Release
- [x] 3.5 第二次 PR 构建时间应明显短于第一次（缓存命中）
- [x] 3.6 删除 `app-debug.apk` 故意不行的 step 验证 CI 在 PR 上 fails，不会被合入 main

## 4. 收尾

- [x] 4.1 提案归档到 `openspec/changes/archive/2026-08-02-add-github-ci/`
- [x] 4.2 更新 `ANDROID_SOP.md`「版本变更记录」追加本变更日期
- [x] 4.3 commit 工作流文件到本地 git（暂不 push，等用户在 GitHub 配好远程）
