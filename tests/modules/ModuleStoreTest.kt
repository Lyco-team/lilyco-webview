package org.lilyco.webview

import java.io.File
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

fun main(args: Array<String>) {
    val base = java.nio.file.Files.createTempDirectory("module-test").toFile()
    try {
        val store = ModuleStore(base)
        val real = File(args.single())
        val spec = if(real.name.contains("-r5")) ModuleCatalog.yuzu else ModuleCatalog.yuzuLegacy
        check(runCatching { store.install(spec, byteArrayOf(1,2,3).inputStream()) }.isFailure)
        check(!store.root(spec).exists())
        val installed = real.inputStream().use { store.install(spec, it) }
        check(store.ready(installed, spec))
        check(File(installed, "web/pkg/yuzu_wasm_bg.wasm").isFile)
        check(real.inputStream().use { store.install(spec, it) } == installed)
        val zip = ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use { out ->
                out.putNextEntry(ZipEntry("web/../../escape"))
                out.write(byteArrayOf(1)); out.closeEntry()
            }
        }.toByteArray()
        val digest = MessageDigest.getInstance("SHA-256").digest(zip).joinToString("") { "%02x".format(it.toInt() and 255) }
        val bad = spec.copy(version="malicious-fixture", sha256=digest)
        check(runCatching { store.install(bad, zip.inputStream()) }.isFailure)
        check(!store.root(bad).exists())
        check(!File(base, "escape").exists())
        check(store.root(spec).parentFile!!.listFiles()!!.none { it.name.startsWith(".stage-") })
        println("PASS: official release install, WASM asset, repeat install, bad hash, path traversal, cleanup")
    } finally { base.deleteRecursively() }
}
