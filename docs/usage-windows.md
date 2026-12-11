# MiniPi Windows 桌面版使用说明

`:ui` 的 Compose Multiplatform UI 可以构建为 Windows 桌面应用，并以免安装便携 zip 分发。
目标平台为 **Windows 10/11 x64**，产物自带 JRE，运行端无需预装 JDK。

## 获取与启动

1. 取得便携包 `MiniPi-windows-x64-2.0.0.zip`（仓库构建产物，放在仓库外的共享 `artifacts` 目录，不入 git）。
2. 解压到任意目录（zip 内是一个 `MiniPi` 目录，`MiniPi.exe` 位于其中）。
3. 双击 `MiniPi\MiniPi.exe` 启动，出现标题为 `MiniPi` 的窗口（初始 1280×820 dp，最小 960×600 dp；150% 缩放下对应物理像素 1920×1230 / 1440×900）。

首次启动会直接进入设置页：填写 **API Key、baseUrl、模型名**（默认 `deepseek-chat`，
baseUrl 指向任意 OpenAI 兼容 `/chat/completions` 端点）。保存后进入聊天页，可新建/切换会话并发起任务。

> 便携包未做代码签名，Windows SmartScreen 可能提示「已保护你的电脑」：
> 选择「更多信息」→「仍要运行」即可。部分杀软可能对自解压 JRE 误报，按需加白名单。

## 数据与设置位置

| 内容 | 位置 |
| --- | --- |
| 工作区（Agent 读写文件的根目录） | `%APPDATA%\MiniPi\workspace` |
| 会话记录（JSONL） | `%APPDATA%\MiniPi\sessions` |
| 设置（API Key、baseUrl、模型、主题、只读模式） | 注册表 `HKCU\Software\JavaSoft\Prefs\com\mini\pi\settings` |

- 首次启动自动创建 `workspace` 与 `sessions` 目录；再次启动沿用已有数据。
- 若 `%APPDATA%` 不可用，数据目录回退到 `%USERPROFILE%\.mini-pi`。
- App 不向解压目录写入数据，因此 zip 解压到任意位置（包括只读目录）都能运行；
  卸载即删除解压目录，并可按需清理上述数据目录与注册表项。

## 关闭行为

关闭窗口即退出应用：代码路径上内核先结束正在运行的 `bash` 子进程（Windows 上以
`taskkill /F /T` 结束整棵进程树），再关闭会话与协程，然后退出。G6 已实测**空闲关窗**
（无运行中任务）后不残留 `MiniPi.exe` / `javaw.exe`；**运行中 bash 任务的关窗 kill 未实机
验证**，属已知残余风险（PRD §11.1，后续 issue 跟踪）。

## 从源码构建（开发机）

打包由 JDK 21 的 `jpackage` 完成：Gradle 构建本身用 JDK 25，desktop 模块工具链编译到 JDK 21，通过 `MINIPI_JDK_HOME` 指定 JDK 21：

```powershell
$env:JAVA_HOME = "E:\android_studio\jbr"   # JDK 25：Gradle 构建（示例路径，按本机调整）
$env:MINIPI_JDK_HOME = "$env:USERPROFILE\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2"  # JDK 21：jpackage
$env:GRADLE_OPTS = "-Dorg.gradle.java.installations.auto-download=false"

.\gradlew.bat :desktop:createDistributable --offline --console=plain   # 生成运行镜像
.\gradlew.bat :desktop:packagePortableZip --offline --console=plain    # 生成便携 zip
```

- 运行镜像：`desktop/build/compose/binaries/main/app/MiniPi/`（内为 `MiniPi.exe`）。
- 便携 zip：默认输出到 `<workspace>/artifacts/MiniPi-windows-x64-2.0.0.zip`；
  可用环境变量 `MINIPI_ARTIFACTS_DIR` 覆盖输出目录。
- 首次打包需要 JDK 21 与 compose 打包插件缓存；离线构建前请确认 `--offline` 缓存完整
  （缓存缺失时按项目规范联网重跑同一任务一次）。

## 已知限制

- 新解压 zip 的**首次冷启动**可能超过 3 秒（实测 5.4–6.6s），主要耗时在杀软扫描自带的解压 JRE；
  同一目录再次启动（warm）约 1.7–2.0s。G6 的 3 秒门槛按 warm 启动判定，冷启动数字如实登记。
- 只提供 Windows x64 便携版（`AppImage`）：没有 MSI/EXE 安装器、没有代码签名、没有自动更新。
- 未提供 Linux / macOS 产物，也未做多窗口与窗口尺寸记忆（每次启动 1280×820 dp）。
- 桌面端主题跟随设置；`system`（跟随系统）在桌面端按深色处理（与移动端一致的兜底策略）。
  主题从设置异步读取，`LIGHT`/`SYSTEM` 冷启动首帧可能先按深色绘制再切换。
