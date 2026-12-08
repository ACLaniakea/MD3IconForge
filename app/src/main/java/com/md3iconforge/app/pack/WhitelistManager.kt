package com.md3iconforge.app.pack

import android.content.Context
import com.md3iconforge.app.oem.OemAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

object WhitelistManager {

    fun loadPreset(context: Context, adapter: OemAdapter): Set<String> {
        val result = linkedSetOf<String>()

        adapter.bundledWhitelistAsset?.let { assetName ->
            runCatching {
                context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use {
                    result.addAll(WhitelistCodec.parseAny(it.readText()))
                }
            }
        }

        result.addAll(adapter.loadLiveRomWhitelist())
        return result
    }

    suspend fun exportWhitelist(outputStream: OutputStream, packages: Set<String>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = WhitelistCodec.encodeJson(packages)
                outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                packages.size
            }
        }

    suspend fun importWhitelist(inputStream: InputStream): Result<Set<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val text = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val pkgs = WhitelistCodec.parseAny(text)
                if (pkgs.isEmpty()) {
                    throw IllegalArgumentException("未在文件中解析到有效的应用包名")
                }
                pkgs
            }
        }
}
