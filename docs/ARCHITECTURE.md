# 技术架构说明

## 1. 模块分层总览

```text
app/src/main/java/com/md3iconforge/app/
├── ai/        # 多模态 AI 请求构造与响应清洗 (AiIconGenerator, AiPayloadHelper)
├── data/      # 数据模型、仓库与持久化 (AppModels, IconRepository, PrefsStore)
├── icon/      # SVG 清洗渲染、本地单色算法、手绘矢量构建
├── oem/       # 不同 ROM 桌面缓存清理与适配器 (ColorOs, HyperOs, OneUi, GenericAosp)
├── pack/      # APK appfilter.xml 解析、ZIP 包导入导出、白名单编解码
├── provider/  # 跨进程 IconContentProvider
├── sync/      # 零第三方依赖 WebDAV 同步客户端 (WebDavSyncManager)
├── ui/        # Jetpack Compose 4 标签页界面与 ViewModel
├── util/      # Root 命令执行器 (RootHelper)
└── xposed/    # LSPosed 入口与系统/ColorOS 专有 Hook
```

---

## 2. Xposed 图标注入机制

### 2.1 通用 Hook 流程 (`XposedEntry`)
- 通过 `XSharedPreferences`（配合 `MODE_WORLD_READABLE`）读取启用状态、工作模式、缩放比例、白名单与已替换包名集合；当跨进程读取受限时，回退查询 `IconContentProvider`。
- 拦截 `LauncherActivityInfo.getIcon`、`PackageManager.getApplicationIcon`、`PackageManager.getActivityIcon` 等图标获取路径。
- 根据配置的 `HookMode`：
  - `MONOCHROME_LAYER`：将生成的纯白 SVG 位图以设定 `iconScale` 缩放后，作为单色层注入 `AdaptiveIconDrawable`。
  - `FORCE_MONET`：动态提取系统 Monet 调色板前景色与容器背景色进行重绘。

### 2.2 ColorOS 专有绕过 (`ColorOsXposedHook`)
ColorOS 桌面和框架会优先加载内置或云端下发的重绘图标（`/data/oplus/uxicons/`、`/my_product/media/theme/uxicons/`），导致标准入口注入后仍被系统原图覆盖或发白。模块额外对以下类做了 Hook 绕过：
- `android.app.OplusUXIconLoader`（`findAppDrawable`、`loadUXIconByPath`）
- `UxIconLoaderUtil.loadUxIconByPath`
- `MonoChromeIconLoaderFactory.getAvailableMonoDrawable`

当应用已被 MD3IconForge 替换且不在白名单中时，绕过 OEM 内置/云端资源加载，使自定义单色图标稳定生效。

---

## 3. Root 与桌面缓存刷新 (`RootHelper` & `ColorOsAdapter`)

Android 11+ 对每个应用启用了独立的 Mount Namespace，直接执行普通 `su -c` 在部分设备上无法跨命名空间直接作用于系统桌面数据目录。`RootHelper` 优先尝试 `su --mount-master -c <cmd>`（失败时回退 `su -c`），在 ColorOS 上停止桌面后等待缓存句柄释放，删除 `app_icons.db*` 再拉起桌面。

---

## 4. `md3iconforge-pack-v2` ZIP 包规范

本地导入导出与 WebDAV 云端同步共用统一的 ZIP 包格式：

- `manifest.json`：包含格式版本（`format: "md3iconforge-pack-v2"`）、图标清单、每项的来源类型 `IconSource` 与修改时间戳 `updatedAt`，以及可选的 `whitelist` 和 `customPrompts`。
- `icons/<packageName>.svg` 或 `icons/<packageName>.png`：对应应用的前景单色资源。

---

## 5. WebDAV 同步实现 (`WebDavSyncManager`)

为了保持 APK 体积精简与零外部网络库依赖，同步模块基于标准 `HttpURLConnection` 实现 `OPTIONS`、`HEAD`、`GET`、`PUT`。由于 Android 底层 `HttpURLConnection` 对 WebDAV 扩展方法 `MKCOL` 支持受限，父目录自动创建直接通过 `Socket` / `SSLSocketFactory` 发送原始 HTTP/1.1 `MKCOL` 请求完成。
