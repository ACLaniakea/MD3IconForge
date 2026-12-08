package com.md3iconforge.app.xposed

import android.app.AndroidAppHelper
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.PackageItemInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import android.util.LruCache
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.util.Collections
import java.util.WeakHashMap

class XposedEntry : IXposedHookLoadPackage {

    private data class TrackedRes(
        val packageName: String,
        val iconResId: Int
    )

    private data class HookState(
        val enabled: Boolean,
        val mode: String,
        val versionStamp: Long,
        val overridden: Set<String>,
        val whitelisted: Set<String>,
        val fetchedAtMs: Long
    )

    @Volatile
    private var prefs: XSharedPreferences? = null

    @Volatile
    private var cachedState: HookState? = null

    @Volatile
    private var cachedVersionStamp: Long = -1L

    private val bitmapCache = object : LruCache<String, Bitmap>(64) {}
    private val loggedReplacements = Collections.synchronizedSet(HashSet<String>())
    private val forgedDrawables = Collections.synchronizedMap(WeakHashMap<Drawable, Boolean>())
    private val trackedResources = Collections.synchronizedMap(WeakHashMap<Resources, TrackedRes>())

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName == MODULE_PKG) {
            hookSelfStatus(lpparam.classLoader)
            return
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

        XposedBridge.log("$TAG: Loaded in ${lpparam.packageName} (process=${lpparam.processName})")

        // 1. LauncherActivityInfo.getIcon(int)
        try {
            XposedHelpers.findAndHookMethod(
                LauncherActivityInfo::class.java,
                "getIcon",
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val info = param.thisObject as? LauncherActivityInfo ?: return
                        val pkg = info.applicationInfo?.packageName ?: info.componentName?.packageName ?: return
                        val original = param.result as? Drawable ?: return
                        val replaced = maybeReplaceDrawable(
                            pkg,
                            original,
                            AndroidAppHelper.currentApplication(),
                            "LauncherActivityInfo.getIcon"
                        )
                        if (replaced != null) {
                            param.result = replaced
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook LauncherActivityInfo.getIcon: ${t.message}")
        }

        // 2. LauncherActivityInfo.getBadgedIcon(int)
        try {
            XposedHelpers.findAndHookMethod(
                LauncherActivityInfo::class.java,
                "getBadgedIcon",
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val info = param.thisObject as? LauncherActivityInfo ?: return
                        val pkg = info.applicationInfo?.packageName ?: info.componentName?.packageName ?: return
                        val original = param.result as? Drawable ?: return
                        val replaced = maybeReplaceDrawable(
                            pkg,
                            original,
                            AndroidAppHelper.currentApplication(),
                            "LauncherActivityInfo.getBadgedIcon"
                        )
                        if (replaced != null) {
                            param.result = replaced
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook LauncherActivityInfo.getBadgedIcon: ${t.message}")
        }

        // 3. PackageItemInfo.loadUnbadgedIcon(PackageManager)
        try {
            XposedHelpers.findAndHookMethod(
                PackageItemInfo::class.java,
                "loadUnbadgedIcon",
                PackageManager::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val info = param.thisObject as? PackageItemInfo ?: return
                        val pkg = info.packageName ?: return
                        val original = param.result as? Drawable ?: return
                        val replaced = maybeReplaceDrawable(
                            pkg,
                            original,
                            AndroidAppHelper.currentApplication(),
                            "PackageItemInfo.loadUnbadgedIcon"
                        )
                        if (replaced != null) {
                            param.result = replaced
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook PackageItemInfo.loadUnbadgedIcon: ${t.message}")
        }

        // 4. ApplicationPackageManager.loadUnbadgedItemIcon(PackageItemInfo, ApplicationInfo)
        try {
            val apmClass = XposedHelpers.findClass(
                "android.app.ApplicationPackageManager",
                lpparam.classLoader
            )
            XposedHelpers.findAndHookMethod(
                apmClass,
                "loadUnbadgedItemIcon",
                PackageItemInfo::class.java,
                ApplicationInfo::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val info = param.args[0] as? PackageItemInfo ?: return
                        val pkg = info.packageName ?: return
                        val original = param.result as? Drawable ?: return
                        val ctx = runCatching {
                            XposedHelpers.getObjectField(param.thisObject, "mContext") as? Context
                        }.getOrNull() ?: AndroidAppHelper.currentApplication()
                        val replaced = maybeReplaceDrawable(
                            pkg,
                            original,
                            ctx,
                            "APM.loadUnbadgedItemIcon"
                        )
                        if (replaced != null) {
                            param.result = replaced
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook ApplicationPackageManager.loadUnbadgedItemIcon: ${t.message}")
        }

        // 5. ApplicationPackageManager.getApplicationIcon(ApplicationInfo)
        try {
            val apmClass = XposedHelpers.findClass(
                "android.app.ApplicationPackageManager",
                lpparam.classLoader
            )
            XposedHelpers.findAndHookMethod(
                apmClass,
                "getApplicationIcon",
                ApplicationInfo::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val appInfo = param.args[0] as? ApplicationInfo ?: return
                        val pkg = appInfo.packageName ?: return
                        val original = param.result as? Drawable ?: return
                        val ctx = runCatching {
                            XposedHelpers.getObjectField(param.thisObject, "mContext") as? Context
                        }.getOrNull() ?: AndroidAppHelper.currentApplication()
                        val replaced = maybeReplaceDrawable(
                            pkg,
                            original,
                            ctx,
                            "APM.getApplicationIcon"
                        )
                        if (replaced != null) {
                            param.result = replaced
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook ApplicationPackageManager.getApplicationIcon: ${t.message}")
        }

        // 6. ApplicationPackageManager.getDrawable(String, int, ApplicationInfo)
        try {
            val apmClass = XposedHelpers.findClass(
                "android.app.ApplicationPackageManager",
                lpparam.classLoader
            )
            XposedHelpers.findAndHookMethod(
                apmClass,
                "getDrawable",
                String::class.java,
                Int::class.javaPrimitiveType,
                ApplicationInfo::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val pkg = param.args[0] as? String ?: return
                        val resId = param.args[1] as? Int ?: 0
                        if (resId == 0) return
                        val appInfo = param.args[2] as? ApplicationInfo
                        val original = param.result as? Drawable ?: return
                        if (appInfo?.icon == resId || original is AdaptiveIconDrawable) {
                            val ctx = runCatching {
                                XposedHelpers.getObjectField(param.thisObject, "mContext") as? Context
                            }.getOrNull() ?: AndroidAppHelper.currentApplication()
                            val replaced = maybeReplaceDrawable(pkg, original, ctx, "APM.getDrawable")
                            if (replaced != null) {
                                param.result = replaced
                            }
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook ApplicationPackageManager.getDrawable: ${t.message}")
        }

        // 7. ApplicationPackageManager.getResourcesForApplication(ApplicationInfo)
        try {
            val apmClass = XposedHelpers.findClass(
                "android.app.ApplicationPackageManager",
                lpparam.classLoader
            )
            XposedHelpers.findAndHookMethod(
                apmClass,
                "getResourcesForApplication",
                ApplicationInfo::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val appInfo = param.args[0] as? ApplicationInfo ?: return
                        val pkg = appInfo.packageName ?: return
                        val res = param.result as? Resources ?: return
                        val ctx = runCatching {
                            XposedHelpers.getObjectField(param.thisObject, "mContext") as? Context
                        }.getOrNull() ?: AndroidAppHelper.currentApplication() ?: return
                        val state = loadConfig(ctx)
                        if (state.enabled && state.overridden.contains(pkg) && !state.whitelisted.contains(pkg)) {
                            trackedResources[res] = TrackedRes(pkg, appInfo.icon)
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook APM.getResourcesForApplication: ${t.message}")
        }

        // 8. Resources.getDrawableForDensity(int, int, Resources.Theme)
        try {
            XposedHelpers.findAndHookMethod(
                Resources::class.java,
                "getDrawableForDensity",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Resources.Theme::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val res = param.thisObject as? Resources ?: return
                        val tracked = trackedResources[res] ?: return
                        val resId = param.args[0] as? Int ?: 0
                        if (resId == 0) return
                        val original = param.result as? Drawable ?: return
                        if (resId == tracked.iconResId || original is AdaptiveIconDrawable) {
                            val replaced = maybeReplaceDrawable(
                                tracked.packageName,
                                original,
                                AndroidAppHelper.currentApplication(),
                                "Resources.getDrawableForDensity"
                            )
                            if (replaced != null) {
                                param.result = replaced
                            }
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook Resources.getDrawableForDensity: ${t.message}")
        }

        // 9. com.android.launcher3.icons.IconProvider & LauncherIconProvider .getIcon
        for (providerClassName in listOf(
            "com.android.launcher3.icons.IconProvider",
            "com.android.launcher3.icons.LauncherIconProvider"
        )) {
            try {
                val iconProviderClass = XposedHelpers.findClassIfExists(
                    providerClassName,
                    lpparam.classLoader
                )
                if (iconProviderClass != null) {
                    val siteName = "${providerClassName.substringAfterLast('.')}.getIcon"
                    XposedBridge.hookAllMethods(
                        iconProviderClass,
                        "getIcon",
                        object : XC_MethodHook() {
                            override fun afterHookedMethod(param: MethodHookParam) {
                                val original = param.result as? Drawable ?: return
                                val arg0 = param.args.firstOrNull() ?: return
                                val pkg = when (arg0) {
                                    is LauncherActivityInfo -> arg0.applicationInfo?.packageName ?: arg0.componentName?.packageName
                                    is PackageItemInfo -> arg0.packageName
                                    is ComponentName -> arg0.packageName
                                    is String -> arg0
                                    else -> null
                                } ?: return
                                val replaced = maybeReplaceDrawable(
                                    pkg,
                                    original,
                                    AndroidAppHelper.currentApplication(),
                                    siteName
                                )
                                if (replaced != null) {
                                    param.result = replaced
                                }
                            }
                        }
                    )
                }
            } catch (t: Throwable) {
                XposedBridge.log("$TAG: Failed to hook $providerClassName.getIcon: ${t.message}")
            }
        }

        // 10. Decoupled OEM hooks (no-op on non-matching ROMs)
        ColorOsXposedHook.install(
            lpparam.classLoader,
            onResultDrawable = { pkg, original, site ->
                maybeReplaceDrawable(pkg, original, AndroidAppHelper.currentApplication(), site)
            },
            onMonoDrawable = { pkg, site ->
                maybeGetMonochromeDrawable(pkg, AndroidAppHelper.currentApplication(), site)
            },
            shouldBypassOemAsset = { pkg, site ->
                shouldBypassOemAsset(pkg, AndroidAppHelper.currentApplication(), site)
            }
        )
    }

    private fun hookSelfStatus(classLoader: ClassLoader) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.md3iconforge.app.xposed.ModuleStatus",
                classLoader,
                "isModuleActive",
                XC_MethodReplacement.returnConstant(true)
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook ModuleStatus: ${t.message}")
        }
    }

    private fun loadConfig(context: Context): HookState {
        val now = SystemClock.elapsedRealtime()
        val existing = cachedState
        if (existing != null && now - existing.fetchedAtMs < 2_000L) {
            return existing
        }

        val p = getPrefs()
        val fromPrefs = if (p.file.canRead() && p.all.isNotEmpty()) {
            HookState(
                enabled = p.getBoolean("enabled", true),
                mode = p.getString("hook_mode", "monochrome_layer") ?: "monochrome_layer",
                versionStamp = p.getLong("version_stamp", 1L),
                overridden = p.getStringSet("overridden_packages", emptySet()) ?: emptySet(),
                whitelisted = p.getStringSet("whitelisted_packages", emptySet()) ?: emptySet(),
                fetchedAtMs = now
            )
        } else {
            null
        }

        val resolved = fromPrefs ?: runCatching {
            val bundle = context.contentResolver.call(
                Uri.parse("content://$AUTHORITY"),
                "getConfig",
                null,
                null
            ) ?: return@runCatching null
            HookState(
                enabled = bundle.getBoolean("enabled", true),
                mode = bundle.getString("hook_mode", "monochrome_layer") ?: "monochrome_layer",
                versionStamp = bundle.getLong("version_stamp", 1L),
                overridden = bundle.getStringArrayList("overridden_packages")?.toSet() ?: emptySet(),
                whitelisted = bundle.getStringArrayList("whitelisted_packages")?.toSet() ?: emptySet(),
                fetchedAtMs = now
            )
        }.getOrNull() ?: HookState(
            enabled = p.getBoolean("enabled", true),
            mode = p.getString("hook_mode", "monochrome_layer") ?: "monochrome_layer",
            versionStamp = p.getLong("version_stamp", 1L),
            overridden = p.getStringSet("overridden_packages", emptySet()) ?: emptySet(),
            whitelisted = p.getStringSet("whitelisted_packages", emptySet()) ?: emptySet(),
            fetchedAtMs = now
        )

        cachedState = resolved
        return resolved
    }

    private fun getPrefs(): XSharedPreferences {
        val current = prefs ?: XSharedPreferences(MODULE_PKG, PREFS_NAME).also {
            it.makeWorldReadable()
            prefs = it
        }
        if (current.hasFileChanged()) {
            current.reload()
        }
        return current
    }

    private fun maybeReplaceDrawable(
        packageName: String,
        original: Drawable,
        context: Context?,
        hookSite: String
    ): Drawable? {
        if (packageName == MODULE_PKG) return null
        if (forgedDrawables.containsKey(original)) return null

        val ctx = context ?: return null
        val state = loadConfig(ctx)
        if (!state.enabled) return null
        if (state.whitelisted.contains(packageName)) return null
        if (!state.overridden.contains(packageName)) return null

        if (state.versionStamp != cachedVersionStamp) {
            synchronized(bitmapCache) {
                if (state.versionStamp != cachedVersionStamp) {
                    bitmapCache.evictAll()
                    loggedReplacements.clear()
                    cachedVersionStamp = state.versionStamp
                }
            }
        }

        val isLauncherSite = hookSite.startsWith("LauncherActivityInfo.")
        if (isLauncherSite && original is AdaptiveIconDrawable && original.monochrome != null) {
            if (loggedReplacements.add("$packageName:$hookSite:skip:${state.versionStamp}")) {
                XposedBridge.log("$TAG: [$hookSite] pkg=$packageName already has monochrome, skipping to preserve launcher shape")
            }
            return null
        }

        val monoBitmap = loadMonochromeBitmap(ctx, packageName) ?: return null
        val res = ctx.resources
        val monoDrawable = BitmapDrawable(res, monoBitmap)

        val (result, inPlace) = if (state.mode == "force_monet") {
            buildForceMonetAdaptiveIcon(ctx, original, monoBitmap)
        } else {
            buildMonochromeLayerAdaptiveIcon(original, monoDrawable)
        }

        if (loggedReplacements.add("$packageName:$hookSite:${state.versionStamp}")) {
            XposedBridge.log(
                "$TAG: [$hookSite] pkg=$packageName orig=${original.javaClass.name} isAdaptive=${original is AdaptiveIconDrawable} mode=${state.mode} inPlace=$inPlace"
            )
        }
        forgedDrawables[result] = true
        return result
    }

    private fun maybeGetMonochromeDrawable(
        packageName: String,
        context: Context?,
        hookSite: String
    ): Drawable? {
        if (packageName == MODULE_PKG) return null
        val ctx = context ?: return null
        val state = loadConfig(ctx)
        if (!state.enabled) return null
        if (state.whitelisted.contains(packageName)) return null
        if (!state.overridden.contains(packageName)) return null

        if (state.versionStamp != cachedVersionStamp) {
            synchronized(bitmapCache) {
                if (state.versionStamp != cachedVersionStamp) {
                    bitmapCache.evictAll()
                    loggedReplacements.clear()
                    cachedVersionStamp = state.versionStamp
                }
            }
        }

        val monoBitmap = loadMonochromeBitmap(ctx, packageName) ?: return null
        if (loggedReplacements.add("$packageName:$hookSite:${state.versionStamp}")) {
            XposedBridge.log("$TAG: [$hookSite] pkg=$packageName mode=${state.mode} directMono=true")
        }
        return BitmapDrawable(ctx.resources, monoBitmap)
    }

    private fun shouldBypassOemAsset(
        packageName: String,
        context: Context?,
        hookSite: String
    ): Boolean {
        if (packageName == MODULE_PKG) return false
        val ctx = context ?: return false
        val state = loadConfig(ctx)
        if (!state.enabled) return false
        if (state.whitelisted.contains(packageName)) return false
        if (!state.overridden.contains(packageName)) return false
        if (loggedReplacements.add("$packageName:$hookSite:${state.versionStamp}")) {
            XposedBridge.log("$TAG: [$hookSite] pkg=$packageName bypassOemAsset=true")
        }
        return true
    }

    private fun loadMonochromeBitmap(context: Context, packageName: String): Bitmap? {
        synchronized(bitmapCache) {
            bitmapCache.get(packageName)?.let { return it }
        }
        val fromPrefs = runCatching {
            val b64 = getPrefs().getString("icon_b64_$packageName", null) ?: return@runCatching null
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()

        val bmp = fromPrefs ?: try {
            val uri = Uri.parse("content://$AUTHORITY/icon/$packageName")
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor)
            }
        } catch (_: Throwable) {
            null
        }
        if (bmp != null) {
            synchronized(bitmapCache) {
                bitmapCache.put(packageName, bmp)
            }
        }
        return bmp
    }

    private fun injectLayerInPlace(
        adaptive: AdaptiveIconDrawable,
        index: Int,
        drawable: Drawable
    ): Boolean {
        return try {
            val layerState = XposedHelpers.getObjectField(adaptive, "mLayerState") ?: return false
            val children = XposedHelpers.getObjectField(layerState, "mChildren") as? Array<*> ?: return false
            if (index !in children.indices) return false
            val child = children[index] ?: return false
            val oldDrawable = XposedHelpers.getObjectField(child, "mDrawable") as? Drawable
            val targetBounds = when {
                oldDrawable != null && !oldDrawable.bounds.isEmpty -> oldDrawable.bounds
                !adaptive.bounds.isEmpty -> adaptive.bounds
                else -> null
            }
            if (targetBounds != null) {
                drawable.bounds = targetBounds
            }
            XposedHelpers.setObjectField(child, "mDrawable", drawable)
            drawable.callback = adaptive
            runCatching { XposedHelpers.setObjectField(adaptive, "mLayersBitmap", null) }
            adaptive.invalidateSelf()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun buildMonochromeLayerAdaptiveIcon(
        original: Drawable,
        monoDrawable: Drawable
    ): Pair<Drawable, Boolean> {
        if (original is AdaptiveIconDrawable) {
            val mutated = (original.mutate() as? AdaptiveIconDrawable) ?: original
            if (injectLayerInPlace(mutated, 2, monoDrawable)) {
                return mutated to true
            }
            return AdaptiveIconDrawable(
                original.background ?: ColorDrawable(Color.WHITE),
                original.foreground,
                monoDrawable
            ) to false
        }
        return AdaptiveIconDrawable(
            ColorDrawable(Color.WHITE),
            InsetDrawable(original, 0.16f),
            monoDrawable
        ) to false
    }

    private fun buildForceMonetAdaptiveIcon(
        context: Context,
        original: Drawable,
        monoBitmap: Bitmap
    ): Pair<Drawable, Boolean> {
        val res = context.resources
        val isDark = (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val bgColor = if (isDark) {
            Color.parseColor("#1F1F1F")
        } else {
            runCatching { context.getColor(android.R.color.system_accent1_100) }
                .getOrElse { Color.parseColor("#D3E3FD") }
        }

        val fgColor = if (isDark) {
            Color.parseColor("#F2F2F2")
        } else {
            runCatching { context.getColor(android.R.color.system_accent1_700) }
                .getOrElse { Color.parseColor("#0B57D0") }
        }

        val bgDrawable = ColorDrawable(bgColor)
        val fgDrawable = BitmapDrawable(res, monoBitmap).apply {
            colorFilter = PorterDuffColorFilter(fgColor, PorterDuff.Mode.SRC_IN)
        }
        val monoDrawable = BitmapDrawable(res, monoBitmap)

        if (original is AdaptiveIconDrawable) {
            val mutated = (original.mutate() as? AdaptiveIconDrawable) ?: original
            val okBg = injectLayerInPlace(mutated, 0, bgDrawable)
            val okFg = injectLayerInPlace(mutated, 1, fgDrawable)
            val okMono = injectLayerInPlace(mutated, 2, monoDrawable)
            if (okBg && okFg && okMono) {
                return mutated to true
            }
        }
        if (original is BitmapDrawable) {
            val size = original.intrinsicWidth.coerceAtLeast(192)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
            val radius = size / 2f
            canvas.drawCircle(radius, radius, radius, bgPaint)
            val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(fgColor, PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(monoBitmap, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), fgPaint)
            return BitmapDrawable(res, out) to true
        }
        return AdaptiveIconDrawable(bgDrawable, fgDrawable, monoDrawable) to false
    }

    companion object {
        private const val TAG = "MD3IconForge"
        private const val MODULE_PKG = "com.md3iconforge.app"
        private const val PREFS_NAME = "md3_icon_forge_prefs"
        private const val AUTHORITY = "com.md3iconforge.app.provider"
    }
}
