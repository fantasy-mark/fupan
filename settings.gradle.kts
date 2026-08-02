// 依赖源顺序：阿里云镜像优先，官方源兜底。
//
// 原因：本机实测 dl.google.com 吞吐仅约 27 KB/s，单个 2.4MB 的 aar 都拉不完就超时；
// maven.aliyun.com 约 134 KB/s 可完整下载。若你的网络能直连官方源，
// 删掉 aliyun 三行即可，其余配置无需改动。
//
// 已知代价：镜像同步存在延迟，刚发布的版本可能暂时缺失 —— 此时会自动回落到官方源。

pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
    }
}

rootProject.name = "Fupan"
include(":app")
