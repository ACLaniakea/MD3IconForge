package com.md3iconforge.app.util

import java.util.concurrent.TimeUnit

enum class RootCheckState {
    CHECKING,
    GRANTED,
    DENIED
}

object RootHelper {

    fun isRootIdOutput(output: String): Boolean {
        return output.contains("uid=0")
    }

    fun isUnrecognizedOptionOutput(output: String): Boolean {
        val lower = output.lowercase()
        return lower.contains("unrecognized") ||
            lower.contains("invalid option") ||
            lower.contains("usage")
    }

    fun checkRootGranted(timeoutSeconds: Long = 3L): Boolean {
        return runCatching {
            val first = execSu(timeoutSeconds, "su", "--mount-master", "-c", "id")
            if (first.first == 0 && isRootIdOutput(first.second)) {
                return@runCatching true
            }
            if (isUnrecognizedOptionOutput(first.second)) {
                val fallback = execSu(timeoutSeconds, "su", "-c", "id")
                return@runCatching fallback.first == 0 && isRootIdOutput(fallback.second)
            }
            false
        }.getOrDefault(false)
    }

    fun runRootCommand(cmd: String) {
        val (code, output) = try {
            execSu(null, "su", "--mount-master", "-c", cmd)
        } catch (e: Exception) {
            throw IllegalStateException(
                "未检测到 Root 权限（请在 KernelSU / Magisk 管理器中为本应用授权）: ${e.message}"
            )
        }

        if (code == 0) return

        val finalResult = if (isUnrecognizedOptionOutput(output)) {
            execSu(null, "su", "-c", cmd)
        } else {
            code to output
        }

        val (finalCode, finalOutput) = finalResult
        if (finalCode != 0) {
            val finalLower = finalOutput.lowercase()
            if (finalCode == 13 || finalLower.contains("permission denied") || finalLower.contains("denied")) {
                throw IllegalStateException("Root 权限被拒绝，请在 KernelSU / Magisk 管理器中为 MD3IconForge 授权后重试")
            }
            throw IllegalStateException("Root 执行失败 (code=$finalCode): $finalOutput")
        }
    }

    private fun execSu(timeoutSeconds: Long?, vararg args: String): Pair<Int, String> {
        val proc = ProcessBuilder(*args)
            .redirectErrorStream(true)
            .start()
        if (timeoutSeconds != null) {
            val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return -1 to "timeout"
            }
            val output = proc.inputStream.bufferedReader().use { it.readText().trim() }
            return proc.exitValue() to output
        }
        val output = proc.inputStream.bufferedReader().use { it.readText().trim() }
        val code = proc.waitFor()
        return code to output
    }
}
