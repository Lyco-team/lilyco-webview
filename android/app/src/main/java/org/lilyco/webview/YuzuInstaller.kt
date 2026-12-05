package org.lilyco.webview

import android.content.Context
import java.io.File
import java.io.InputStream
import java.net.URL

/** Compatibility adapter for the ABI1 on-device renderer. */
object YuzuInstaller {
    private val spec = ModuleCatalog.yuzu
    fun root(context: Context): File {
        val store = ModuleStore(context.filesDir)
        val current = store.root(spec)
        val legacy = File(context.filesDir, "yuzu")
        return if (store.ready(current, spec)) current
            else if (store.ready(legacy, spec)) legacy else current
    }
    fun installed(context: Context): Boolean = ModuleStore(context.filesDir).ready(root(context), spec)
    private fun checkAbi() = require(android.os.Build.SUPPORTED_ABIS.contains(spec.abi)) { "需要 ARM64 设备" }
    @Synchronized fun install(context: Context) {
        checkAbi()
        if (installed(context)) return
        val conn = URL(spec.source).openConnection().apply { connectTimeout=15000; readTimeout=30000 }
        conn.getInputStream().use { ModuleStore(context.filesDir).install(spec, it) }
    }
    @Synchronized fun install(context: Context, input: InputStream) {
        checkAbi()
        if (!installed(context)) ModuleStore(context.filesDir).install(spec, input)
    }
}
