package com.md3iconforge.app.sync

import com.md3iconforge.app.data.AppColorStyle
import com.md3iconforge.app.data.AppThemeMode
import com.md3iconforge.app.data.PromptPreset
import com.md3iconforge.app.data.SyncedSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavSyncManagerTest {

    @Test
    fun `buildRemoteFileUrl normalizes slashes`() {
        assertEquals(
            "https://dav.jianguoyun.com/dav/MD3IconForge/icons_sync.zip",
            WebDavSyncManager.buildRemoteFileUrl(
                "https://dav.jianguoyun.com/dav/",
                "/MD3IconForge/icons_sync.zip"
            )
        )
        assertEquals(
            "https://nas.example.com:5006/MD3IconForge/icons_sync.zip",
            WebDavSyncManager.buildRemoteFileUrl(
                "https://nas.example.com:5006",
                ""
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `buildRemoteFileUrl rejects non-http url`() {
        WebDavSyncManager.buildRemoteFileUrl("dav.example.com/dav", "sync.zip")
    }

    @Test
    fun `buildParentDirectoryUrls builds ordered parent directories`() {
        assertEquals(
            listOf(
                "https://dav.jianguoyun.com/dav/MD3IconForge/",
                "https://dav.jianguoyun.com/dav/MD3IconForge/backup/"
            ),
            WebDavSyncManager.buildParentDirectoryUrls(
                "https://dav.jianguoyun.com/dav/",
                "/MD3IconForge/backup/icons_sync.zip"
            )
        )
        assertEquals(
            emptyList<String>(),
            WebDavSyncManager.buildParentDirectoryUrls(
                "https://dav.jianguoyun.com/dav",
                "icons_sync.zip"
            )
        )
    }

    @Test
    fun `parseHttpStatusCode extracts status codes safely`() {
        assertEquals(201, WebDavSyncManager.parseHttpStatusCode("HTTP/1.1 201 Created"))
        assertEquals(405, WebDavSyncManager.parseHttpStatusCode("HTTP/1.0 405 Method Not Allowed"))
        assertEquals(-1, WebDavSyncManager.parseHttpStatusCode(null))
        assertEquals(-1, WebDavSyncManager.parseHttpStatusCode("invalid"))
    }

    @Test
    fun `buildBasicAuthHeader encodes credentials`() {
        assertEquals(
            "Basic dXNlcjpwYXNz",
            WebDavSyncManager.buildBasicAuthHeader("user", "pass")
        )
    }

    @Test
    fun `sanitizes multiline repeated pasted webdav inputs`() {
        val dirtyUrl = "https://dav.example.com\r\nhttps://dav.example.com\r\nhttps://dav.example.com"
        val dirtyPath = "\r\n  MD3IconForge/icons_sync.zip \r\nMD3IconForge/icons_sync.zip"
        assertEquals(
            "https://dav.example.com/MD3IconForge/icons_sync.zip",
            WebDavSyncManager.buildRemoteFileUrl(dirtyUrl, dirtyPath)
        )
        assertEquals(
            listOf("https://dav.example.com/MD3IconForge/"),
            WebDavSyncManager.buildParentDirectoryUrls(dirtyUrl, dirtyPath)
        )
        assertEquals(
            "Basic dXNlcjpwYXNz",
            WebDavSyncManager.buildBasicAuthHeader("user\r\nuser", "pass\r\npass")
        )
    }

    @Test
    fun `built in prompt presets are unique and non-empty`() {
        val presets = PromptPreset.BUILT_IN_PRESETS
        assertTrue(presets.size >= 5)
        assertEquals(presets.size, presets.map { it.id }.distinct().size)
        assertTrue(presets.all { it.isBuiltIn && it.name.isNotBlank() && it.prompt.isNotBlank() })
    }

    @Test
    fun `theme mode and color style resolve defaults safely`() {
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromId("dark"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromId("unknown"))
        assertEquals(AppColorStyle.MONOCHROME, AppColorStyle.fromId("monochrome"))
        assertEquals(AppColorStyle.DYNAMIC, AppColorStyle.fromId(null))
        val settings = SyncedSettings()
        assertEquals(null, settings.hookEnabled)
        assertEquals(null, settings.themeMode)
    }
}
