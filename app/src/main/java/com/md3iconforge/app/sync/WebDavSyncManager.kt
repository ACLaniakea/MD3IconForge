package com.md3iconforge.app.sync

import com.md3iconforge.app.data.PromptPreset
import com.md3iconforge.app.data.SyncedSettings
import com.md3iconforge.app.data.WebDavConfig
import com.md3iconforge.app.pack.ZipIconPackManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Base64
import javax.net.ssl.SSLSocketFactory

class WebDavSyncManager(
    private val zipManager: ZipIconPackManager
) {
    suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = buildRemoteFileUrl(config.serverUrl, config.remotePath)
            val parentUrl = targetUrl.substringBeforeLast('/') + "/"
            val auth = buildBasicAuthHeader(config.username, config.password)

            val code = requestStatus(parentUrl, "OPTIONS", auth)
            when {
                code in 200..299 || code == 207 -> {
                    val fileCode = requestStatus(targetUrl, "HEAD", auth)
                    if (fileCode in 200..299) {
                        "连接成功，云端已存在同步文件"
                    } else {
                        "连接成功，目录可访问（云端尚无同步文件）"
                    }
                }
                code == 405 -> {
                    val fileCode = requestStatus(targetUrl, "HEAD", auth)
                    if (fileCode in 200..299 || fileCode == 404) {
                        "连接成功"
                    } else {
                        throw IllegalStateException("服务器返回 HTTP $code")
                    }
                }
                code == 401 || code == 403 -> {
                    throw IllegalStateException("认证失败 (HTTP $code)，请检查账号或应用密码")
                }
                code == 404 -> {
                    ensureParentDirectories(config.serverUrl, config.remotePath, auth)
                    "连接成功，已自动创建远端目录"
                }
                else -> {
                    throw IllegalStateException("连接失败 (HTTP $code)")
                }
            }
        }
    }

    suspend fun uploadSyncBundle(
        config: WebDavConfig,
        whitelist: Set<String>?,
        customPrompts: List<PromptPreset>?,
        syncedSettings: SyncedSettings? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = buildRemoteFileUrl(config.serverUrl, config.remotePath)
            val auth = buildBasicAuthHeader(config.username, config.password)
            ensureParentDirectories(config.serverUrl, config.remotePath, auth)

            val baos = ByteArrayOutputStream()
            val count = zipManager.exportPack(
                outputStream = baos,
                whitelist = whitelist,
                customPrompts = customPrompts,
                syncedSettings = syncedSettings
            ).getOrThrow()
            val payload = baos.toByteArray()

            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Authorization", auth)
                setRequestProperty("Content-Type", "application/zip")
                setFixedLengthStreamingMode(payload.size)
            }
            try {
                conn.outputStream.use { it.write(payload) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val errText = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val hint = when (code) {
                        401, 403 -> "认证失败，请检查 WebDAV 账号或应用专用密码"
                        409 -> "父目录创建或访问冲突，请检查远端路径配置"
                        else -> errText.take(180)
                    }
                    throw IllegalStateException("上传失败 (HTTP $code): $hint")
                }
            } finally {
                conn.disconnect()
            }
            count
        }
    }

    suspend fun downloadAndMergeSyncBundle(
        config: WebDavConfig,
        iconScale: Float,
        onWhitelistLoaded: ((Set<String>) -> Int)? = null,
        onPromptsLoaded: ((List<PromptPreset>) -> Int)? = null,
        onSettingsLoaded: ((SyncedSettings) -> Boolean)? = null
    ): Result<ZipIconPackManager.ImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = buildRemoteFileUrl(config.serverUrl, config.remotePath)
            val auth = buildBasicAuthHeader(config.username, config.password)

            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("Authorization", auth)
            }
            val bytes = try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    val hint = when (code) {
                        401, 403 -> "认证失败，请检查 WebDAV 账号或密码"
                        404 -> "云端尚无同步文件，请先在一台设备上传"
                        else -> conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty().take(180)
                    }
                    throw IllegalStateException("下载失败 (HTTP $code): $hint")
                }
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }

            zipManager.importPack(
                inputStream = ByteArrayInputStream(bytes),
                iconScale = iconScale,
                mergePolicy = config.mergePolicy,
                onWhitelistLoaded = onWhitelistLoaded,
                onPromptsLoaded = onPromptsLoaded,
                onSettingsLoaded = onSettingsLoaded
            ).getOrThrow()
        }
    }

    private fun ensureParentDirectories(serverUrl: String, remotePath: String, auth: String) {
        for (dirUrl in buildParentDirectoryUrls(serverUrl, remotePath)) {
            val code = sendMkcol(dirUrl, auth)
            when (code) {
                200, 201, 204, 301, 302, 405 -> Unit // created or already exists
                401, 403 -> throw IllegalStateException("认证失败 (HTTP $code)，请检查 WebDAV 账号或应用密码")
                else -> throw IllegalStateException("自动创建远端目录失败 (HTTP $code): $dirUrl")
            }
        }
    }

    private fun sendMkcol(dirUrl: String, auth: String): Int {
        val url = URL(dirUrl)
        val isHttps = url.protocol.equals("https", ignoreCase = true)
        val port = if (url.port != -1) url.port else if (isHttps) 443 else 80
        val hostHeader = if (url.port != -1) "${url.host}:$port" else url.host
        val path = (url.toURI().rawPath ?: url.path).ifEmpty { "/" }

        val rawSocket = Socket()
        rawSocket.connect(InetSocketAddress(url.host, port), 12_000)
        val socket = if (isHttps) {
            (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(rawSocket, url.host, port, true)
        } else {
            rawSocket
        }
        socket.soTimeout = 15_000

        return socket.use { sock ->
            val request = buildString {
                append("MKCOL ").append(path).append(" HTTP/1.1\r\n")
                append("Host: ").append(hostHeader).append("\r\n")
                append("Authorization: ").append(auth).append("\r\n")
                append("User-Agent: MD3IconForge\r\n")
                append("Content-Length: 0\r\n")
                append("Connection: close\r\n\r\n")
            }
            val out = sock.getOutputStream()
            out.write(request.toByteArray(Charsets.US_ASCII))
            out.flush()

            val statusLine = sock.getInputStream().bufferedReader(Charsets.US_ASCII).readLine()
            parseHttpStatusCode(statusLine)
        }
    }

    private fun requestStatus(url: String, method: String, auth: String): Int {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Authorization", auth)
        }
        return try {
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun sanitizeSingleLine(raw: String): String {
            return raw.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
        }

        fun sanitizePassword(raw: String): String {
            return raw.lineSequence()
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
                .replace("\r", "")
                .replace("\n", "")
        }

        fun buildRemoteFileUrl(serverUrl: String, remotePath: String): String {
            val base = sanitizeSingleLine(serverUrl).trimEnd('/')
            require(base.startsWith("http://", ignoreCase = true) || base.startsWith("https://", ignoreCase = true)) {
                "WebDAV 地址必须以 http:// 或 https:// 开头"
            }
            val cleanPath = sanitizeSingleLine(remotePath).trimStart('/').ifEmpty { "MD3IconForge/icons_sync.zip" }
            return "$base/$cleanPath"
        }

        fun buildParentDirectoryUrls(serverUrl: String, remotePath: String): List<String> {
            val base = sanitizeSingleLine(serverUrl).trimEnd('/')
            require(base.startsWith("http://", ignoreCase = true) || base.startsWith("https://", ignoreCase = true)) {
                "WebDAV 地址必须以 http:// 或 https:// 开头"
            }
            val cleanPath = sanitizeSingleLine(remotePath).trim('/').ifEmpty { "MD3IconForge/icons_sync.zip" }
            val segments = cleanPath.split('/').filter { it.isNotEmpty() }
            if (segments.size <= 1) return emptyList()

            val result = mutableListOf<String>()
            var acc = base
            for (i in 0 until segments.size - 1) {
                acc = "$acc/${segments[i]}"
                result.add("$acc/")
            }
            return result
        }

        fun parseHttpStatusCode(statusLine: String?): Int {
            if (statusLine.isNullOrBlank()) return -1
            val parts = statusLine.trim().split(' ')
            if (parts.size < 2 || !parts[0].startsWith("HTTP/", ignoreCase = true)) return -1
            return parts[1].toIntOrNull() ?: -1
        }

        fun buildBasicAuthHeader(username: String, password: String): String {
            val raw = "${sanitizeSingleLine(username)}:${sanitizePassword(password)}".toByteArray(Charsets.UTF_8)
            val encoded = Base64.getEncoder().encodeToString(raw)
            return "Basic $encoded"
        }
    }
}
