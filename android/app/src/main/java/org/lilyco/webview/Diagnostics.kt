package org.lilyco.webview

import android.content.Context
import android.util.Log
import java.io.File

object Diagnostics {
    @Synchronized fun record(context: Context, area: String, message: String) {
        val line = "${System.currentTimeMillis()} [$area] ${message.take(2048).replace('\n',' ')}"
        Log.i("Lilyco", line)
        runCatching {
            val file = File(context.filesDir, "diagnostics.log")
            if (file.length() > 256 * 1024) file.delete()
            file.appendText(line + "\n")
        }
    }
    fun read(context: Context): String = runCatching {
        File(context.filesDir, "diagnostics.log").takeIf { it.isFile }?.readText() ?: "暂无日志"
    }.getOrDefault("无法读取日志")
}
