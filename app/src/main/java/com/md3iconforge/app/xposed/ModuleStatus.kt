package com.md3iconforge.app.xposed

object ModuleStatus {
    /**
     * Self-hooked by [XposedEntry] when running inside LSPosed.
     */
    @JvmStatic
    fun isModuleActive(): Boolean = false
}
