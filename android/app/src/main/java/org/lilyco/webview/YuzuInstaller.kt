package org.lilyco.webview

import android.content.Context
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object YuzuInstaller {
    private const val source = "https://github.com/lilyco-42/yuzu-engine/releases/download/android-abi1-preview/yuzu-android-arm64-abi1.zip"
    private const val digest = "ff052190a3010ddead325e209bc39b8d8d2c05022b9a534a385832836ddeb157"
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
            check(File(stage,"libyuzu_server.so").isFile && File(stage,"web/index.html").isFile)
            check(File(stage,"libyuzu_server.so").setReadOnly())
            archive.delete()
            File(stage,"data").mkdirs()
            File(stage,"ready").writeText(digest)
            val root=File(context.filesDir,"yuzu")
            check(!root.exists()) { "已有安装，请先备份数据" }
            check(stage.renameTo(root))
        } finally { stage.deleteRecursively() }
    }
}
