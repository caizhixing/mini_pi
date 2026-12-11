import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":shared"))
    implementation(project(":ui"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    // :ui 的 ChatViewModel 通过 viewModelScope（Main.immediate）创建 StateFlow；桌面 JVM 没有
    // Main dispatcher 的默认实现，需 kotlinx-coroutines-swing 提供（runtimeOnly：仅 ServiceLoader 用）。
    runtimeOnly("org.jetbrains.kotlinx:kotlinx-coroutines-swing:${libs.versions.coroutines.get()}")
}

val appVersion = "2.0.0"

compose.desktop {
    application {
        mainClass = "com.mini.pi.desktop.MainKt"
        val minipiJdkHome = System.getenv("MINIPI_JDK_HOME")
        if (!minipiJdkHome.isNullOrBlank()) {
            javaHome = minipiJdkHome
        }
        nativeDistributions {
            targetFormats(TargetFormat.AppImage)
            packageName = "MiniPi"
            packageVersion = appVersion
            modules("java.sql", "java.naming", "jdk.crypto.ec")
        }
    }
}

// compose 插件在 Windows 上无条件在 rootProject 注册 WiX 下载任务（仅 MSI/EXE 需要），
// 其 Download task 与配置缓存不兼容；AppImage 打包不需要 WiX，故关掉下载并给打包任务一个空目录。
// 若日后要打 MSI/EXE，需移除 gradle.properties 中的 downloadWix=false 并恢复 WiX 安装目录。
val wixToolset = layout.buildDirectory.dir("wix-toolset")
val prepareWixToolsetDir = tasks.register("prepareWixToolsetDir") {
    val dir = layout.buildDirectory.dir("wix-toolset")
    outputs.dir(dir)
    doLast { dir.get().asFile.mkdirs() }
}
tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>().configureEach {
    dependsOn(prepareWixToolsetDir)
    wixToolsetDir.set(wixToolset)
}

// 便携产物落在仓库外的共享 artifacts 目录；worktree 场景下 rootDir 是 <workspace>/.worktrees/<name>，
// 需要再上一级。允许 MINIPI_ARTIFACTS_DIR 覆盖（CI / 本地自定义输出位置）。
val artifactsRoot: File = System.getenv("MINIPI_ARTIFACTS_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
    ?: run {
        val repoRoot = rootDir
        val workspaceRoot = repoRoot.parentFile?.takeIf { it.name == ".worktrees" }?.parentFile
        (workspaceRoot ?: repoRoot.parentFile ?: repoRoot).resolve("artifacts")
    }

tasks.register<Zip>("packagePortableZip") {
    group = "distribution"
    description = "Package the MiniPi app-image into MiniPi-windows-x64-<version>.zip."
    dependsOn(tasks.named("createDistributable"))
    from(layout.buildDirectory.dir("compose/binaries/main/app"))
    destinationDirectory.set(artifactsRoot)
    archiveFileName.set("MiniPi-windows-x64-$appVersion.zip")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
