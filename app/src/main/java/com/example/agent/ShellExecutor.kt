package com.example.agent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class ShellResult(
    val exitCode: Int,
    val output: String,
    val timedOut: Boolean = false,
)

/**
 * Cleanly abstracted shell executor interface so Termux/PRoot backends can be dropped in later.
 */
interface ShellExecutor {
    suspend fun execute(command: String, timeoutSeconds: Long = 30L): ShellResult
}

/**
 * Default sandboxed local shell using /system/bin/sh with strict 30s timeout.
 */
class LocalShellExecutor : ShellExecutor {
    override suspend fun execute(command: String, timeoutSeconds: Long): ShellResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val process = ProcessBuilder("/system/bin/sh", "-c", command)
                    .redirectErrorStream(true)
                    .start()

                val outputBuffer = ByteArrayOutputStream()
                val readerThread = Thread {
                    runCatching {
                        process.inputStream.use { input ->
                            val buf = ByteArray(1024)
                            var total = 0
                            while (total < 16_384) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                outputBuffer.write(buf, 0, read)
                                total += read
                            }
                        }
                    }
                }.apply { start() }

                val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    readerThread.join(400)
                    ShellResult(
                        exitCode = -1,
                        output = outputBuffer.toString("UTF-8").ifBlank { "Command timed out after ${timeoutSeconds}s." },
                        timedOut = true,
                    )
                } else {
                    readerThread.join(800)
                    ShellResult(
                        exitCode = process.exitValue(),
                        output = outputBuffer.toString("UTF-8").trim().ifBlank { "(no output)" },
                    )
                }
            }.getOrElse { err ->
                ShellResult(exitCode = -1, output = "Shell error: ${err.message}")
            }
        }
}
