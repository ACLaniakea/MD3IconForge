package com.md3iconforge.app.xposed

import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.PackageItemInfo
import android.graphics.drawable.Drawable
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

internal object ColorOsXposedHook {

    private const val TAG = "MD3IconForge"

    fun install(
        classLoader: ClassLoader,
        onResultDrawable: (packageName: String, original: Drawable, hookSite: String) -> Drawable?,
        onMonoDrawable: (packageName: String, hookSite: String) -> Drawable?,
        shouldBypassOemAsset: (packageName: String, hookSite: String) -> Boolean
    ) {
        hookClassMethod(classLoader, "android.app.OplusUXIconLoader", "loadUxIcon", onResultDrawable)
        hookClassMethod(classLoader, "android.app.OplusUXIconLoadHelper", "getDrawable", onResultDrawable)
        hookClassMethod(classLoader, "com.oplus.uxicon.ui.util.UxIconLoaderHelper", "getUxIconDrawable", onResultDrawable)
        hookClassMethod(classLoader, "com.oplus.uxicon.ui.util.UxIconLoaderHelper", "loadMorphUxIcon", onResultDrawable)
        hookClassMethod(classLoader, "com.oplus.uxicon.ui.util.UxIconLoaderUtil", "loadUxIcon", onResultDrawable)
        hookMonoMethod(
            classLoader,
            "com.oplus.uxicon.ui.morphicon.MonoChromeIconLoaderFactory",
            "getAvailableMonoDrawable",
            onMonoDrawable
        )
        hookBypassByPath(
            classLoader,
            "com.oplus.uxicon.ui.util.UxIconLoaderUtil",
            "loadUxIconByPath",
            shouldBypassOemAsset
        )
        hookBypassByPath(
            classLoader,
            "android.app.OplusUXIconLoader",
            "loadUXIconByPath",
            shouldBypassOemAsset
        )
        hookBypassByPackage(
            classLoader,
            "android.app.OplusUXIconLoader",
            "findAppDrawable",
            shouldBypassOemAsset
        )
    }

    private fun hookBypassByPackage(
        classLoader: ClassLoader,
        className: String,
        methodName: String,
        shouldBypassOemAsset: (packageName: String, hookSite: String) -> Boolean
    ) {
        try {
            val clazz = XposedHelpers.findClassIfExists(className, classLoader) ?: return
            val site = "${className.substringAfterLast('.')}.$methodName"
            XposedBridge.hookAllMethods(
                clazz,
                methodName,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val pkg = extractPackageName(param.args) ?: return
                        if (shouldBypassOemAsset(pkg, site)) {
                            param.result = null
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook $className.$methodName: ${t.message}")
        }
    }

    private fun hookBypassByPath(
        classLoader: ClassLoader,
        className: String,
        methodName: String,
        shouldBypassOemAsset: (packageName: String, hookSite: String) -> Boolean
    ) {
        try {
            val clazz = XposedHelpers.findClassIfExists(className, classLoader) ?: return
            val site = "${className.substringAfterLast('.')}.$methodName"
            XposedBridge.hookAllMethods(
                clazz,
                methodName,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val path = param.args?.firstOrNull() as? String ?: return
                        val pkg = extractPackageFromIconPath(path) ?: return
                        if (shouldBypassOemAsset(pkg, site)) {
                            param.result = null
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook $className.$methodName: ${t.message}")
        }
    }

    internal fun extractPackageFromIconPath(path: String): String? {
        val parts = path.split('/').filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val parent = parts[parts.size - 2]
        if (!parent.contains('.') || parent.startsWith("icons-") || parent.contains(' ')) return null
        return parent
    }

    private fun hookMonoMethod(
        classLoader: ClassLoader,
        className: String,
        methodName: String,
        onMonoDrawable: (packageName: String, hookSite: String) -> Drawable?
    ) {
        try {
            val clazz = XposedHelpers.findClassIfExists(className, classLoader) ?: return
            val site = "${className.substringAfterLast('.')}.$methodName"
            XposedBridge.hookAllMethods(
                clazz,
                methodName,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val pkg = extractPackageName(param.args) ?: return
                        val customMono = onMonoDrawable(pkg, site) ?: return
                        param.result = customMono
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook $className.$methodName: ${t.message}")
        }
    }

    private fun hookClassMethod(
        classLoader: ClassLoader,
        className: String,
        methodName: String,
        onResultDrawable: (packageName: String, original: Drawable, hookSite: String) -> Drawable?
    ) {
        try {
            val clazz = XposedHelpers.findClassIfExists(className, classLoader) ?: return
            val site = "${className.substringAfterLast('.')}.$methodName"
            XposedBridge.hookAllMethods(
                clazz,
                methodName,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val original = param.result as? Drawable ?: return
                        val pkg = extractPackageName(param.args) ?: return
                        val replaced = onResultDrawable(pkg, original, site)
                        if (replaced != null) {
                            param.result = replaced
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Failed to hook $className.$methodName: ${t.message}")
        }
    }

    private fun extractPackageName(args: Array<Any?>?): String? {
        if (args == null) return null
        for (arg in args) {
            when (arg) {
                is LauncherActivityInfo -> {
                    val p = arg.applicationInfo?.packageName ?: arg.componentName?.packageName
                    if (!p.isNullOrEmpty()) return p
                }
                is ApplicationInfo -> if (!arg.packageName.isNullOrEmpty()) return arg.packageName
                is PackageItemInfo -> if (!arg.packageName.isNullOrEmpty()) return arg.packageName
                is ComponentName -> if (arg.packageName.isNotEmpty()) return arg.packageName
                is String -> if (arg.contains('.') && !arg.startsWith("/") && !arg.contains(' ')) return arg
            }
        }
        return null
    }
}
