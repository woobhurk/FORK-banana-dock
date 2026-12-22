# Banana Dock

## 项目描述

Banana Dock 是运行在 Android 车机上的悬浮 Dock 应用，提供常用车辆控制、音乐信息、快捷应用、歌词悬浮窗、应用隐藏黑名单和诊断日志等入口，帮助用户在车机桌面快速访问常用功能。

- 应用包名：`com.car.dockbar`
- 应用名称：`Banana Dock`

## Dock 显示与隐藏

- 「悬浮 Dock 栏 → 显示与唤出 → 使用原厂 Dock」默认开启。手动关闭时先挂载 Banana Dock，再请求隐藏原厂 Dock；手动开启时请求显示原厂 Dock，收到回执后停用 Banana Dock。接口回执不代表真实显隐，实际状态以屏幕为准。
- 设置页“隐藏 Dock 应用”采用纯黑名单：勾选表示该应用在前台时隐藏 Dock，取消勾选则保持默认显示。
- 前台应用未命中黑名单，或尚未取得前台包名（例如无障碍检测未启用）时，Dock 保持显示。底部手势或弹窗可请求临时显示；计时结束后按当前前台黑名单决定是否收起。

## 开发参考资源

- `resources/apk/` 存放本机 APK 样本，`resources/log/` 存放导出的诊断日志，两者均由 Git 忽略。
- Material Symbols 设计图标按风格下载：[Outlined](resources/material-symbols-from-font/outlined.zip)、[Rounded](resources/material-symbols-from-font/rounded.zip)、[Sharp](resources/material-symbols-from-font/sharp.zip)。将 ZIP 解压到 `resources/material-symbols-from-font/`；解压得到的 `outlined/`、`rounded/` 和 `sharp/` 子目录由 Git 忽略。同目录还保存三份可变字体和 `extract-material-symbols-from-font.py`，提取结果写入 `outlined/`、`rounded/`、`sharp/`。[来源与 Apache 2.0 许可证](resources/material-symbols-from-font/LICENSE)与 ZIP 同目录。这些图标仅供设计参考，不参与 Android 构建或 APK 打包。
- 每个风格包含 100、200、300、400、500、600、700 七档 `wght` 和 `FILL=0`、`FILL=1`，共 14 种组合；`opsz=24`、`GRAD=0`，其他轴使用字体默认值。400 字重的目录为 `default`（未填充）和 `fill1`（填充），其他字重对应 `wghtNNN` 和 `wghtNNNfill1`。

## 项目构建

构建需 JDK 17 或兼容版本，使用 `JAVA_HOME` 指定。Android SDK、NDK 和 Gradle 版本见[构建环境](docs/build-and-release.md#1-本地环境)。

### 常用命令

Windows：

```bat
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
.\gradlew.bat :app:testDebugUnitTest
```

Git Bash、Linux 或 macOS：

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest
```

APK 路径、签名和 GitHub Actions 发布规则见[构建、测试与发布参考](docs/build-and-release.md)。

开发协作与相关资料见 [AGENTS.md](AGENTS.md)。

多进程车控实验的设计与源码索引见[历史实验参考](docs/archive/2026-12-18-vehicle-ipc-experiment.md)。
