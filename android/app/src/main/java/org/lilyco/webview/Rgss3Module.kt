package org.lilyco.webview

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest

/** The OS installs this native companion in its own sandbox; no remote renderer. */
object Rgss3Module {
    const val packageId = "com.hatkid.mkxpz"
    const val release = "v0.5.3"
    private const val signer = "c6db7c673a582d177ec762a194c9dd213bb980c66dd9a500b65257239d056249"
    private const val versionCode = 30L
    data class Asset(val abi: String, val size: Long, val sha: String) {
        val filename get() = "mkxp-z-0.3.0-$abi-release.apk"
        val url get() = "https://github.com/Lyco-team/lilyco-game-android/releases/download/$release/$filename"
    }
    private val assets = listOf(
        Asset("arm64-v8a",15390592,"54df91e6024bc32de69b39e09b513baac6aa1e5f334fbf31f266a027ce2f757e"),
        Asset("x86_64",15648613,"e2e7459ca073bd94f011a59fa79f49b10c06b08f36339887e194d6e5675e3c16"),
        Asset("armeabi-v7a",13305667,"c91e5b11b65b698fd1a68cda2023787d4d79e22d7a5be7e4f4a39d6bed1a87c7"),
        Asset("x86",14997251,"5cdf1135e2282528c77384da000fd1ac30d0dd0405373ec58705bc97e84b25d3")
    )
    fun asset(): Asset? = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { abi -> assets.find { it.abi == abi } }
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    @Suppress("DEPRECATION")
    private fun flags() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    @Suppress("DEPRECATION")
    private fun trusted(info: android.content.pm.PackageInfo): Boolean {
        val certs = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return info.packageName == packageId && certs?.size == 1 && hash(certs[0].toByteArray()) == signer
    }
    @Suppress("DEPRECATION")
    private fun version(info: android.content.pm.PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    enum class Status { MISSING, TRUSTED, UPDATE_REQUIRED, SIGNATURE_MISMATCH }
    fun status(context: Context): Status {
        val info = try { context.packageManager.getPackageInfo(packageId, flags()) }
            catch (_: PackageManager.NameNotFoundException) { return Status.MISSING }
        return when {
            !trusted(info) -> Status.SIGNATURE_MISMATCH
            version(info) < versionCode -> Status.UPDATE_REQUIRED
            else -> Status.TRUSTED
        }
    }
    fun canInstall(context: Context) = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()
    @Synchronized fun prepare(context: Context, source: InputStream? = null): File {
        val asset = requireNotNull(asset()) { "不支持此设备架构" }
        check(status(context) != Status.SIGNATURE_MISMATCH) { "已安装应用签名不匹配，不覆盖原数据" }
        val dir = File(context.cacheDir,"rgss3-install").apply { mkdirs() }
        val file = File(dir,asset.filename)
        val tmp = File.createTempFile("rgss3-", ".part",dir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val conn = if(source == null) URL(asset.url).openConnection().apply { connectTimeout=15000; readTimeout=30000 } else null
            val input = source ?: requireNotNull(conn).getInputStream()
            input.use { stream -> tmp.outputStream().use { out ->
                val buf = ByteArray(65536)
                var length = 0L
                while(true) {
                    val n = stream.read(buf)
                    if(n < 0) break
                    length += n
                    require(length <= asset.size) { "APK 大小超出发行清单" }
                    digest.update(buf,0,n)
                    out.write(buf,0,n)
                }
                require(length == asset.size) { "APK 不完整" }
            }}
            require(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == asset.sha) { "APK SHA-256 校验失败" }
            val info = requireNotNull(context.packageManager.getPackageArchiveInfo(tmp.path, flags())) { "APK 无法解析" }
            require(trusted(info) && version(info) == versionCode) { "APK 签名或版本不匹配" }
            check(tmp.renameTo(file)) { "无法保存安装包" }
            return file
        } finally { tmp.delete() }
    }
    fun installIntent(context: Context, file: File): Intent {
        check(canInstall(context)) { "请先允许安装未知来源应用" }
        val uri = FileProvider.getUriForFile(context,context.packageName+".modulefiles",file)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    fun launchIntent(context: Context): Intent {
        check(status(context) == Status.TRUSTED) { "运行模块未安装或签名不匹配" }
        return requireNotNull(context.packageManager.getLaunchIntentForPackage(packageId)) { "未找到原生运行入口" }
    }
}
