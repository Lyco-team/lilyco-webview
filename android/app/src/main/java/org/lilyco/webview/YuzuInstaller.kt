package org.lilyco.webview

import android.content.Context
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object YuzuInstaller {
    private const val source = "https://github.com/lilyco-42/yuzu-engine/releases/download/android-abi1-preview-r3/yuzu-android-arm64-abi1-r3.zip"
    private const val digest = "5fdf1238fb777b4d6895ef561e8ca940d9700560b34ba38e6b06ebddedc12b82"
    // Discovery is informational: remote metadata alone cannot authorize native code.
    fun checkRelease(): String {
        val conn=URL("https://api.github.com/repos/lilyco-42/yuzu-engine/releases?per_page=30").openConnection().apply {
            connectTimeout=10000; readTimeout=10000
            setRequestProperty("Accept","application/vnd.github+json")
        }
        val releases=org.json.JSONArray(conn.getInputStream().bufferedReader().use { it.readText() })
        for(i in 0 until releases.length()) {
            val release=releases.getJSONObject(i)
            if(release.optBoolean("draft")) continue
            val tag=release.optString("tag_name")
            if(!tag.matches(Regex("android-abi1-preview(-r[0-9]+)?"))) continue
            val assets=release.optJSONArray("assets") ?: continue
            for(j in 0 until assets.length()) {
                val asset=assets.getJSONObject(j)
                if(!asset.optString("name").matches(Regex("yuzu-android-arm64-abi1(-r[0-9]+)?[.]zip"))) continue
                return if(tag=="android-abi1-preview-r3") "当前支持的内核：$tag"
                else "发现内核 $tag；需可信版本清单授权后才能安装"
            }
        }
        return "未发现兼容 ARM64 ABI1 发布包"
    }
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
