package com.md3iconforge.app.oem

object OemRegistry {
    val allAdapters: List<OemAdapter> = listOf(
        ColorOsAdapter,
        HyperOsAdapter,
        OneUiAdapter,
        GenericAospAdapter
    )

    fun detectCurrent(): OemAdapter {
        return allAdapters.firstOrNull { it != GenericAospAdapter && it.isCurrentRom() }
            ?: GenericAospAdapter
    }

    fun adaptersWithWhitelistPreset(): List<OemAdapter> {
        return allAdapters.filter { it.bundledWhitelistAsset != null }
    }

    fun findById(id: String): OemAdapter? {
        return allAdapters.firstOrNull { it.id == id }
    }
}
