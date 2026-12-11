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
}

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
            packageVersion = "2.0.0"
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
