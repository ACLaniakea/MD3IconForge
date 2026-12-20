# MD3IconForge

基于 LSPosed 与 Material You (Android 13+) 的桌面图标单色化重绘与适配模块。通过多种方式为未适配原生单色图标的应用补全高质量单色层，让系统桌面在开启「主题图标 / Material You 取色」后保持统一视觉风格。

> 当前最新版本为 **`v1.0.1` 正式版**，欢迎反馈兼容问题与改进建议。
>
> **兼容提示**：目前仅在 **ColorOS 系统桌面「灵感」图标风格** 下实测生效，其它图标风格、系统 ROM 与第三方桌面均为实验性支持（未实测）。

## 核心功能

- **LSPosed 系统级图标接管**
  - 支持 **原生单色层**（注入 `AdaptiveIconDrawable` 单色层，跟随系统壁纸取色）与 **强制 Monet 取色** 两种工作模式。
  - 针对 ColorOS 等系统桌面自带云端/内置重绘图标（`OplusUXIconLoader`、`MonoChromeIconLoaderFactory`）做绕过处理，避免原生重绘图标覆盖或泛白。
- **多来源单色图标生成**
  - **AI 视觉重绘**：接入支持视觉输入的多模态大模型，将彩色应用图标重绘为纯白透明背景 SVG 矢量单色图标。
  - **本地单色转换**：无需联网，通过本地算法快速提取图标前景轮廓生成单色层。
  - **手绘矢量编辑**：内置简易画板，支持针对单个应用手绘或微调路径。
  - **图标包导入**：支持从已安装的第三方 APK 图标包（解析 `appfilter.xml`）或自定义 ZIP 图标包匹配导入。
- **批量管理与提示词库**
  - 应用列表支持长按进入多选模式，底部快捷栏与右键样式菜单支持批量 AI 重绘、批量本地转换、批量导入图标包、批量导出选中图标与白名单管理。
  - 内置 5 套 Material Design 3 风格提示词预设，支持自定义保存与快速切换。
- **WebDAV 多设备同步**
  - 支持将本地重绘图标、白名单、自定义提示词打包为 `md3iconforge-pack-v2` 格式同步到 WebDAV 云端，自动创建远端父目录，支持跨手机与平板同步。
- **系统白名单与缓存刷新**
  - 区分适配状态与白名单状态，支持内置 OEM 白名单预设与自动检测 Root 权限执行桌面重启/清缓存。

## 环境要求

| 项目 | 要求 |
| :--- | :--- |
| 系统版本 | Android 13 (API 33) 及以上 |
| Hook 框架 | LSPosed（推荐 Zygisk / NeoLSPosed / JingMatrix 分支） |
| Root 权限 | 可选，用于应用内一键清理桌面图标缓存并重启桌面 |

## 快速开始

1. 从 [Releases](https://github.com/ACLaniakea/MD3IconForge/releases) 下载最新 `APK` 并安装。
2. 打开 **LSPosed 管理器**，启用 **MD3IconForge** 模块。
3. 勾选模块作用域（推荐勾选 **系统桌面**、`com.android.launcher` / `com.oppo.launcher`、`系统界面` 及需要接管的应用所在宿主进程），重启桌面或设备。
4. 打开系统桌面设置，开启 **主题图标 / 图标跟随壁纸取色**（ColorOS 设备需将桌面图标风格设置为 **「灵感」**，MD3 莫奈配色才会生效）。
5. 进入 MD3IconForge：
   - 在 **应用** 页筛选「未适配」应用，点击应用即可选择「AI 重绘」「本地转换」「手绘」或「图标包导入」。
   - 长按任意应用可进入多选批量操作模式。
   - 在 **设置** 页右上角点击重启桌面按钮（需 Root），使新替换的图标立即生效。

## 系统适配说明

| 桌面 / ROM | 适配状态 | 说明 |
| :--- | :--- | :--- |
| OPPO / OnePlus ColorOS（系统桌面 + 灵感图标） | 已实测生效 | 需将桌面图标风格设为 **「灵感」**；拦截 `OplusUXIconLoader` 与桌面数据库缓存，支持清理 `app_icons.db` 并重启桌面 |
| ColorOS 非灵感风格 / 其它第三方桌面 | 实验性（未实测） | 尚未验证实际替换与取色效果 |
| 小米 HyperOS / MIUI | 实验性（未实测） | 仅内置基础适配器框架，待实机验证 |
| 三星 One UI | 实验性（未实测） | 仅内置基础适配器框架，待实机验证 |
| 类原生 AOSP / Pixel Launcher | 实验性（未实测） | 理论支持标准 `AdaptiveIconDrawable` 单色层注入，待实机验证 |

## 文档索引

- [使用手册 (USER_GUIDE.md)](docs/USER_GUIDE.md)：界面导航、单选与多选操作、图标包管理、常见排查
- [AI 与提示词指南 (AI_PROMPTS.md)](docs/AI_PROMPTS.md)：AI 服务商配置、Token 统计、内置风格与自定义提示词
- [WebDAV 多设备同步指南 (WEBDAV_SYNC.md)](docs/WEBDAV_SYNC.md)：服务器配置、自动建目录、合并策略与常见错误排查
- [技术架构说明 (ARCHITECTURE.md)](docs/ARCHITECTURE.md)：Xposed Hook 原理、跨进程共享、ZIP 包规范与同步实现
- [更新日志 (CHANGELOG.md)](CHANGELOG.md)

## 本地构建

本项目使用 Gradle 8.13 与 JDK 17 构建（`compileSdk 35`, `minSdk 33`）：

```bash
# 运行单元测试
./gradlew testDebugUnitTest

# 构建 Debug APK
./gradlew assembleDebug
```

输出文件位于 `app/build/outputs/apk/debug/app-debug.apk`。

## 开源协议与免责声明

本项目基于 [MIT License](LICENSE) 开源。涉及系统框架 Hook 与 Root 操作，请确认了解风险后在测试或个人设备上使用。
