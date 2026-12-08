package com.md3iconforge.app.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import com.md3iconforge.app.data.IconRepository
import com.md3iconforge.app.data.PrefsStore
import java.io.File
import java.io.FileNotFoundException

class IconContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD_GET_CONFIG) return super.call(method, arg, extras)
        val ctx = context ?: return null
        val prefs = PrefsStore(ctx)
        val hook = prefs.getHookConfig()
        return Bundle().apply {
            putBoolean(PrefsStore.KEY_ENABLED, hook.enabled)
            putString(PrefsStore.KEY_HOOK_MODE, hook.mode.id)
            putLong(PrefsStore.KEY_VERSION_STAMP, hook.versionStamp)
            putStringArrayList(
                PrefsStore.KEY_OVERRIDDEN_PACKAGES,
                ArrayList(prefs.getOverriddenPackages())
            )
            putStringArrayList(
                PrefsStore.KEY_WHITELISTED_PACKAGES,
                ArrayList(prefs.getWhitelistedPackages())
            )
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") {
            throw SecurityException("Read-only provider")
        }
        val ctx = context ?: throw FileNotFoundException("Context unavailable")
        val segments = uri.pathSegments
        if (segments.size != 2 || segments[0] != "icon") {
            throw FileNotFoundException("Invalid icon URI: $uri")
        }
        val pkg = segments[1]
        if (!IconRepository.PACKAGE_NAME_REGEX.matches(pkg)) {
            throw SecurityException("Invalid package name: $pkg")
        }
        val file = File(File(ctx.filesDir, "icons"), "$pkg.png")
        if (!file.exists()) {
            throw FileNotFoundException("Icon not found for $pkg")
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String = "image/png"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        const val AUTHORITY = "com.md3iconforge.app.provider"
        const val METHOD_GET_CONFIG = "getConfig"

        fun iconUri(packageName: String): Uri =
            Uri.parse("content://$AUTHORITY/icon/$packageName")
    }
}
