package org.lilyco.webview

import android.content.Context
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object YuzuInstaller {
    private const val source = "https://github.com/lilyco-42/yuzu-engine/releases/download/android-abi1-preview-r2/yuzu-android-arm64-abi1-r2.zip"
    private const val digest = "a206af4233ed20d06a79755f1e142cad8f9ab45f672079e98466737299920e71"
    fun installed(context: Context): Boolean = File(context.filesDir, "yuzu/ready").readTextOrNull() == digest
    private fun File.readTextOrNull() = if (isFile) readText() else null
    @Synchronized fun install(context: Context) {
        require(android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")) { "需要 ARM64 设备" }
        if (installed(context)) return
        val stage = File(context.filesDir, "yuzu-stage")
        stage.deleteRecursively()
        check(stage.mkdirs())
        val archive = File(stage, "package.zip")
        try {
            val conn = URL(source).openConnection().apply { connectTimeout=15000; readTimeout=30000 }
            conn.getInputStream().use { input -> archive.outputStream().use { output ->
                val buffer=ByteArray(65536); var total=0L
                while(true) { val n=input.read(buffer); if(n<0) break; total+=n; require(total<=32L*1024*1024); output.write(buffer,0,n) }
            } }
            val hash=MessageDigest.getInstance("SHA-256").digest(archive.readBytes()).joinToString("") { "%02x".format(it.toInt() and 255) }
            require(hash==digest) { "应用包校验失败" }
            var total=0L
            ZipInputStream(archive.inputStream()).use { zip ->
                while(true) {
                    val entry=zip.nextEntry ?: break
                    require(entry.name=="libyuzu_server.so" || entry.name.startsWith("web/"))
                    val dest=File(stage,entry.name)
                    require(dest.canonicalPath.startsWith(stage.canonicalPath+"/"))
                    if(entry.isDirectory) dest.mkdirs() else {
                        dest.parentFile?.mkdirs()
                        dest.outputStream().use { out ->
                            val buffer=ByteArray(65536)
                            while(true) { val n=zip.read(buffer); if(n<0) break; total+=n; require(total<=128L*1024*1024); out.write(buffer,0,n) }
                        }
                    }
                    zip.closeEntry()
                }
            }
            check(listOf("libyuzu_server.so","web/index.html","web/main.js","web/cache.mjs","web/pkg/yuzu_wasm.js","web/pkg/yuzu_wasm_bg.wasm").all { File(stage,it).isFile }) { "内核资源不完整" }
            check(File(stage,"libyuzu_server.so").setReadOnly())
            archive.delete()
            File(stage,"data").mkdirs()
            File(stage,"ready").writeText(digest)
            val root=File(context.filesDir,"yuzu")
            val backup=File(context.filesDir,"yuzu-backup")
            check(!backup.exists()) { "存在旧内核备份，请先检查" }
            if(root.exists()) check(root.renameTo(backup)) { "无法备份旧内核" }
            if(!stage.renameTo(root)) {
                if(backup.exists()) check(backup.renameTo(root)) { "内核恢复失败" }
                error("无法安装新内核")
            }
            backup.deleteRecursively()
        } finally { stage.deleteRecursively() }
    }
}
