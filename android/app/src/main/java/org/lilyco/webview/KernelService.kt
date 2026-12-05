package org.lilyco.webview

import android.app.Service
import android.content.Intent
import android.os.IBinder
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

// Dedicated process: stopping the service terminates the blocking native runtime.
class KernelService : Service() {
    companion object {
        init { System.loadLibrary("lilyco_webview_android") }
        @JvmStatic external fun runKernel(library: String, data: String, web: String, port: Int): Int
        @JvmStatic external fun runRgss3Kernel(library: String, gameDir: String, outJson: String): Int
    }
    private val running = AtomicBoolean(false)
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!running.compareAndSet(false, true)) return START_NOT_STICKY
        val root = YuzuInstaller.root(this)
        val game = intent?.getStringExtra("game") ?: run { stopSelf(startId); return START_NOT_STICKY }
        if (!game.matches(Regex("[a-f0-9-]{36}"))) { stopSelf(startId); return START_NOT_STICKY }
        val gameData = File(filesDir, "games/$game/data")
        if (!gameData.isDirectory) { stopSelf(startId); return START_NOT_STICKY }
        Thread {
            try {
                Diagnostics.record(this,"Kernel","启动原生内核")
                val code = runKernel(File(root, ModuleCatalog.yuzu.library).absolutePath,
                    gameData.absolutePath, File(root, "web").absolutePath, 4302)
                Diagnostics.record(this,"Kernel","原生内核退出码：$code")
            } catch (e: Exception) {
                Diagnostics.record(this,"Kernel","启动异常：${e.javaClass.simpleName}")
            } finally { stopSelf(startId) }
        }.start()
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        super.onDestroy()
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
