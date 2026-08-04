// 仓库源策略：
//
//   · plugin 解析 → 优先走官方源（plugins.gradle.org）
//     阿里云的 gradle-plugin 镜像同步滞后（Kotlin 2.0 引入的
//     org.jetbrains.kotlin.plugin.compose 在镜像里找不到），
//     本地靠 ~/.gradle/caches 缓存能编过；CI 缓存空，跑不通。
//     官方源 GitHub runner 美国数据中心可直连，本地 443 慢可考虑挂代理。
//
//   · 运行时依赖（androidx/room/coil/...） → 走阿里云镜像
//     dl.google.com 国内 27KB/s 太慢，阿里云 134KB/s 可完整下载。

pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
        // 阿里云放最后兜底：本地可能在某些网络下用得着
        maven("https://maven.aliyun.com/repository/gradle-plugin")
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
