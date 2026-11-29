package org.lilyco.webview

import android.content.Context
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object YuzuInstaller {
    private const val repository = "https://github.com/lilyco-42/yuzu-engine/releases/download/"
    private const val channel = repository + "android-abi1-channel/yuzu-abi1-channel.json"
    private const val publicKey = "MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEA2IjCDDz/iuGglThIM7CsG8DZCJInxw1NdMLji/8eHkBBHf4QTcU69NGpxkugX+ZKHKoTO3bksROLu84U50UcPyc4S7q+GE0h9QB1GD4DggFw1jCHjU+b3wfzZmRXSzfE1cKJ+DMNmI256EcMkVBsSYIteeNPzAUQzXTWp6z2PFRuQNtTVk2Q8FMJoZ669kQ8qkT2kq8oowkZcjDDHosOEsgLkmxNLv80XFoCcyqEYMJ9S4bPhJAHCTdfglUZFOhe/Gt1Aocmau/rxa1vhDTbXqvQE7MlwpH3yKYga7+c5drunHlG7iGg05Etgiy/1TeBm6TtpJ9qk8X+5CdVvvsH2+3pkpK7A9Z+6W5VfpQ/ZP39qZ7DHJa8ypTvJRzCpYjLzJkirT2RKVHhh5uowjvSQ/Bs0anu90XJYsYNeWd7P4ZgX3eU57rNC4eJ17NqXu59gc9LFKrRL9vhr+ecDBxV+MsMpjfkAO9rc6iI+VN+DN+n7Qc2iUZNrJ/OXf7+5heXAgMBAAE="
    private const val r2Digest = "a206af4233ed20d06a79755f1e142cad8f9ab45f672079e98466737299920e71"
    private const val r3Digest = "5fdf1238fb777b4d6895ef561e8ca940d9700560b34ba38e6b06ebddedc12b82"
    private data class Release(val version: Int, val digest: String, val envelope: String? = null) {
        val url get() = repository + "android-abi1-preview-r$version/yuzu-android-arm64-abi1-r$version.zip"
    }
    private val baseline = Release(3, r3Digest)
    private fun decode(value: String) = android.util.Base64.decode(value, android.util.Base64.DEFAULT)
    private fun verify(envelope: String): Release {
        require(envelope.length <= 16384) { "版本清单过大" }
        val outer = org.json.JSONObject(envelope)
        val payload = decode(outer.getString("payload"))
        val signature = decode(outer.getString("signature"))
        val key = java.security.KeyFactory.getInstance("RSA").generatePublic(
            java.security.spec.X509EncodedKeySpec(decode(publicKey)))
        val verifier = java.security.Signature.getInstance("SHA256withRSA")
        verifier.initVerify(key)
        verifier.update(payload)
        require(verifier.verify(signature)) { "内核清单签名无效" }
        val manifest = org.json.JSONObject(payload.toString(Charsets.UTF_8))
        require(manifest.getInt("schema")==1 && manifest.getInt("abi")==1 &&
            manifest.getString("arch")=="arm64-v8a") { "不兼容的内核版本" }
        val version = manifest.getInt("version")
        val hash = manifest.getString("sha256")
        require(version >= 3 && hash.matches(Regex("[0-9a-f]{64}"))) { "无效版本清单" }
        require(manifest.getString("tag")=="android-abi1-preview-r$version") { "发布标签不匹配" }
        return Release(version, hash, envelope)
    }
    // Follow only HTTPS redirects to GitHub release infrastructure.
    private fun download(url: String, limit: Long, output: java.io.OutputStream) {
        var target = URL(url)
        repeat(6) {
            require(target.protocol=="https" && target.userInfo==null &&
                (target.port==-1 || target.port==443) &&
                target.host in setOf("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com")) {
                "不可信下载地址"
            }
            val conn = target.openConnection() as java.net.HttpURLConnection
            conn.instanceFollowRedirects=false
            conn.connectTimeout=15000; conn.readTimeout=30000
            try {
                val status=conn.responseCode
                if(status in setOf(301,302,303,307,308)) {
                    target=URL(target, requireNotNull(conn.getHeaderField("Location")))
                } else {
                    require(status==200) { "下载失败 HTTP $status" }
                    conn.inputStream.use { input ->
                        val buffer=ByteArray(65536); var total=0L
                        while(true) { val n=input.read(buffer); if(n<0) break; total+=n
                            require(total<=limit) { "下载超过大小限制" }; output.write(buffer,0,n)
                        }
                    }
                    return
                }
            } finally { conn.disconnect() }
        }
        error("下载重定向过多")
    }
    private fun remoteRelease(): Release {
        val out=java.io.ByteArrayOutputStream()
        download(channel,16384,out)
        return verify(out.toString("UTF-8"))
    }
    private fun current(root: File): Release? = runCatching {
        check(listOf("libyuzu_server.so","web/index.html","web/style.css","web/main.js","web/cache.mjs",
            "web/pkg/yuzu_wasm.js","web/pkg/yuzu_wasm_bg.wasm").all { File(root,it).isFile })
        val hash=File(root,"ready").readText()
        val manifest=File(root,"release.json")
        val release=if(manifest.isFile) verify(manifest.readText()) else when(hash) {
            r2Digest -> Release(2,r2Digest)
            r3Digest -> baseline
            else -> error("未知内核")
        }
        check(release.digest==hash)
        release
    }.getOrNull()
    private fun recover(context: Context) {
        val root=File(context.filesDir,"yuzu")
        val backup=File(context.filesDir,"yuzu-backup")
        if(current(root)==null && current(backup)!=null) {
            check(root.deleteRecursively())
            check(backup.renameTo(root)) { "无法恢复旧内核" }
        }
    }
    @Synchronized fun installed(context: Context): Boolean {
        recover(context)
        return current(File(context.filesDir,"yuzu"))!=null
    }
    @Synchronized fun version(context: Context): String =
        current(File(context.filesDir,"yuzu"))?.let { "r"+it.version } ?: "未安装"
    @Synchronized fun checkAndUpdate(context: Context): String {
        recover(context)
        val release=remoteRelease()
        val old=current(File(context.filesDir,"yuzu"))
        val prefs=context.getSharedPreferences("yuzu-updates",Context.MODE_PRIVATE)
        val highest=maxOf(3,old?.version ?: 0,prefs.getInt("highest",3))
        require(release.version>=highest) { "拒绝降级：r${release.version} < r$highest" }
        if(old!=null && old.version==release.version) {
            require(old.digest==release.digest) { "同版本校验值变化，拒绝安装" }
            return "已是最新内核 r${release.version}"
        }
        if(prefs.getInt("highest",3)==release.version && prefs.contains("digest"))
            require(prefs.getString("digest",null)==release.digest) { "同版本校验值变化" }
        installRelease(context,release)
        check(prefs.edit().putInt("highest",release.version).putString("digest",release.digest).commit())
        return "内核 r${release.version} 安装完成，首次启动验证后清除备份"
    }
    @Synchronized fun install(context: Context) {
        recover(context)
        if(installed(context)) return
        val release=runCatching { remoteRelease() }.getOrElse { baseline }
        val prefs=context.getSharedPreferences("yuzu-updates",Context.MODE_PRIVATE)
        require(release.version>=prefs.getInt("highest",3)) { "拒绝降级" }
        if(prefs.getInt("highest",3)==release.version && prefs.contains("digest"))
            require(prefs.getString("digest",null)==release.digest) { "同版本校验值变化" }
        installRelease(context,release)
        check(prefs.edit().putInt("highest",release.version).putString("digest",release.digest).commit())
    }
    @Synchronized fun confirmLaunch(context: Context) {
        File(context.filesDir,"yuzu-backup").deleteRecursively()
    }
    @Synchronized fun rollback(context: Context): Boolean {
        val root=File(context.filesDir,"yuzu")
        val backup=File(context.filesDir,"yuzu-backup")
        if(current(backup)==null) return false
        check(root.deleteRecursively())
        check(backup.renameTo(root)) { "无法恢复旧内核" }
        return true
    }
    private fun installRelease(context: Context, release: Release) {
        require(android.os.Build.SUPPORTED_ABIS.contains("arm64-v8a")) { "需要 ARM64 设备" }
        val digest=release.digest
        val stage = File(context.filesDir, "yuzu-stage")
        stage.deleteRecursively()
        check(stage.mkdirs())
        val archive = File(stage, "package.zip")
        try {
            archive.outputStream().use { download(release.url,32L*1024*1024,it) }
            val hash=MessageDigest.getInstance("SHA-256").digest(archive.readBytes()).joinToString("") { "%02x".format(it.toInt() and 255) }
            require(hash==digest) { "应用包校验失败" }
            var total=0L
            val seen=mutableSetOf<String>()
            ZipInputStream(archive.inputStream()).use { zip ->
                while(true) {
                    val entry=zip.nextEntry ?: break
                    require(entry.name=="libyuzu_server.so" || entry.name.startsWith("web/"))
                    require(seen.add(entry.name)) { "重复压缩包条目" }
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
            check(listOf("libyuzu_server.so","web/index.html","web/style.css","web/main.js","web/cache.mjs","web/pkg/yuzu_wasm.js","web/pkg/yuzu_wasm_bg.wasm").all { File(stage,it).isFile }) { "内核资源不完整" }
            check(File(stage,"libyuzu_server.so").setReadOnly())
            archive.delete()
            File(stage,"data").mkdirs()
            release.envelope?.let { File(stage,"release.json").writeText(it) }
            File(stage,"ready").writeText(digest)
            val root=File(context.filesDir,"yuzu")
            val backup=File(context.filesDir,"yuzu-backup")
            check(!backup.exists()) { "存在旧内核备份，请先检查" }
            if(root.exists()) check(root.renameTo(backup)) { "无法备份旧内核" }
            if(!stage.renameTo(root)) {
                if(backup.exists()) check(backup.renameTo(root)) { "内核恢复失败" }
                error("无法安装新内核")
            }
        } finally { stage.deleteRecursively() }
    }
}
