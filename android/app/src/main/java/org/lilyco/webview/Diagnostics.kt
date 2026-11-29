package org.lilyco.webview

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.File
import java.io.RandomAccessFile

object Diagnostics {
    private fun <T> locked(context: Context, action: () -> T): T {
        return RandomAccessFile(File(context.filesDir,"diagnostics.lock"),"rw").use { file ->
            file.channel.lock().use { action() }
        }
    }
    @Synchronized fun record(context: Context, area: String, message: String) {
        val line = "${System.currentTimeMillis()} [$area pid=${Process.myPid()}] ${message.take(2048).replace('\n',' ')}"
        Log.i("Lilyco", line)
        runCatching {
            locked(context) {
                val file = File(context.filesDir,"diagnostics.log")
                if (file.length() > 512 * 1024) {
                    val previous=File(context.filesDir,"diagnostics.previous.log")
                    previous.delete()
                    if(!file.renameTo(previous)) file.writeText("")
                }
                file.appendText(line + "\n")
            }
        }
    }
    @Synchronized fun read(context: Context): String = runCatching {
        locked(context) {
            val file=File(context.filesDir,"diagnostics.log")
            val text=if(file.isFile) file.readText() else "暂无日志"
            if(text.length>48000) "[仅显示最近日志，较早记录仍保存在本机]\n"+text.takeLast(48000).substringAfter('\n') else text
        }
    }.getOrDefault("无法读取日志")
    @Synchronized fun collectKernelExits(context: Context) {
        if(Build.VERSION.SDK_INT < 30) return
        runCatching {
            val prefs=context.getSharedPreferences("diagnostic-exits",Context.MODE_PRIVATE)
            val last=prefs.getLong("last",0)
            val manager=context.getSystemService(ActivityManager::class.java)
            val records=manager.getHistoricalProcessExitReasons(context.packageName,0,32)
                .filter { it.processName==context.packageName+":yuzu" && it.timestamp>last }
                .sortedBy { it.timestamp }
            for(info in records) {
                val reason=when(info.reason) {
                    1 -> "主动退出"; 2 -> "信号终止"; 3 -> "低内存回收"; 4 -> "Java崩溃"
                    5 -> "原生崩溃"; 6 -> "ANR"; 9 -> "资源超限"; 10 -> "用户请求停止"
                    else -> "其他"
                }
                record(context,"KernelExit","time=${info.timestamp} pid=${info.pid} reason=$reason(${info.reason}) status=${info.status} pss=${info.pss}KB rss=${info.rss}KB ${info.description.orEmpty()}")
            }
            records.lastOrNull()?.let { prefs.edit().putLong("last",it.timestamp).apply() }
        }.onFailure { record(context,"KernelExit","退出记录读取失败：${it.javaClass.simpleName}") }
    }
}
