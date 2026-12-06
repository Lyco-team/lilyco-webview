package org.lilyco.webview

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Trusted catalog entry: downloaded code is allowed only for host-pinned digests. */
data class ModuleSpec(
    val id: String, val version: String, val source: String, val sha256: String,
    val abi: String, val library: String, val entry: String = "web/index.html"
) {
    init {
        require(id.matches(Regex("[a-z0-9.-]+")) && id != "." && id != "..")
        require(version.matches(Regex("[A-Za-z0-9_-]+")))
        require(sha256.matches(Regex("[a-f0-9]{64}")))
        require(library.matches(Regex("lib[A-Za-z0-9_]+[.]so")))
        require(entry == "web/index.html")
    }
}

object ModuleCatalog {
    val yuzuLegacy = ModuleSpec(
        "yuzu", "android-abi1-preview",
        "https://github.com/lilyco-42/yuzu-engine/releases/download/android-abi1-preview/yuzu-android-arm64-abi1.zip",
        "ff052190a3010ddead325e209bc39b8d8d2c05022b9a534a385832836ddeb157",
        "arm64-v8a", "libyuzu_server.so"
    )
    val yuzu = ModuleSpec(
        "yuzu", "android-abi1-preview-r5",
        "https://github.com/lilyco-42/yuzu-engine/releases/download/android-abi1-preview-r5/yuzu-android-arm64-abi1-r5.zip",
        "344ed3c3a7b386aee97d88fd9ad225186f5e92d6d41cb2a8a7cc2de3082db67f",
        "arm64-v8a", "libyuzu_server.so"
    )
    val all = listOf(yuzu, yuzuLegacy)
}

/** Private, versioned module store. Game files live separately and are never replaced. */
class ModuleStore(private val files: File) {
    fun root(spec: ModuleSpec): File = File(files, "modules/${spec.id}/${spec.version}")
    fun ready(root: File, spec: ModuleSpec): Boolean =
        runCatching {
            File(root, "ready").readText() == spec.sha256 &&
                File(root, spec.library).isFile && File(root, spec.entry).isFile
        }.getOrDefault(false)

    @Synchronized fun install(spec: ModuleSpec, input: InputStream): File {
        val root = root(spec)
        if (ready(root, spec)) return root
        check(!root.exists()) { "Incomplete module exists; remove it before reinstalling" }
        check(root.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val stage = File(root.parentFile, ".stage-" + java.util.UUID.randomUUID())
        check(stage.mkdir())
        try {
            val archive = File(stage, "package.zip")
            val digest = MessageDigest.getInstance("SHA-256")
            archive.outputStream().use { out ->
                val buffer = ByteArray(65536)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= 32L * 1024 * 1024) { "Module download too large" }
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
            }
            require(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == spec.sha256) {
                "Module checksum mismatch"
            }
            var total = 0L
            val seen = HashSet<String>()
            ZipInputStream(archive.inputStream()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val name = e.name.trimEnd('/')
                    require(seen.size < 4096 && seen.add(name)) { "Duplicate or excessive entries" }
                    require(name == spec.library || name == "web" || name.startsWith("web/"))
                    require(name.split('/').all { it.isNotEmpty() && it != "." && it != ".." && !it.contains('\\') })
                    val dest = File(stage, name)
                    require(dest.canonicalPath.startsWith(stage.canonicalPath + File.separator))
                    if (e.isDirectory) check(dest.isDirectory || dest.mkdirs())
                    else {
                        check(!dest.exists())
                        check(dest.parentFile!!.isDirectory || dest.parentFile!!.mkdirs())
                        dest.outputStream().use { out ->
                            val buffer = ByteArray(65536)
                            while (true) {
                                val n = zip.read(buffer)
                                if (n < 0) break
                                total += n
                                require(total <= 128L * 1024 * 1024) { "Expanded module too large" }
                                out.write(buffer, 0, n)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            check(File(stage, spec.library).isFile && File(stage, spec.entry).isFile)
            check(File(stage, spec.library).setReadOnly())
            check(archive.delete())
            File(stage, "ready").writeText(spec.sha256)
            check(stage.renameTo(root))
            return root
        } finally { stage.deleteRecursively() }
    }
}
