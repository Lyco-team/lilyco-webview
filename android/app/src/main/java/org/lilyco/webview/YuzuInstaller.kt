package org.lilyco.webview

import android.content.Context
import java.io.File
import java.io.InputStream
import java.net.URL

/** ABI1 renderer; upgrades retain the previous version and separate game data. */
object YuzuInstaller {
    private val spec = ModuleCatalog.yuzu
    private val old = ModuleCatalog.yuzuLegacy
    private fun store(context: Context) = ModuleStore(context.filesDir)
    private fun legacyRoot(context: Context): File {
        val store = store(context)
        val previous = store.root(old)
        return if (store.ready(previous, old)) previous else File(context.filesDir, "yuzu")
    }
    private fun preferences(context: Context) = context.getSharedPreferences("module_versions", Context.MODE_PRIVATE)
    fun latestInstalled(context: Context): Boolean = store(context).ready(store(context).root(spec), spec)
    fun previousInstalled(context: Context): Boolean = store(context).ready(legacyRoot(context), old)
    fun installed(context: Context): Boolean = latestInstalled(context) || previousInstalled(context)
    fun activeVersion(context: Context): String? {
        val previous = previousInstalled(context)
        if (previous && preferences(context).getString("yuzu", null) == old.version) return old.version
        return when {
            latestInstalled(context) -> spec.version
            previous -> old.version
            else -> null
        }
    }
    fun root(context: Context): File = if (activeVersion(context) == old.version) legacyRoot(context)
        else store(context).root(spec)
    fun usePrevious(context: Context) {
        check(previousInstalled(context))
        check(preferences(context).edit().putString("yuzu",old.version).commit())
    }
    fun useLatest(context: Context) {
        check(latestInstalled(context))
        check(preferences(context).edit().putString("yuzu",spec.version).commit())
    }
    // The JNI host must have the same architecture as the downloaded shared object.
    // An x86 host advertising ARM translation is not sufficient for dlopen.
    fun supported(): Boolean = android.os.Build.SUPPORTED_ABIS.firstOrNull() == spec.abi &&
        System.getProperty("os.arch").orEmpty() in setOf("aarch64", "arm64")
    private fun checkAbi() = require(supported()) { "Yuzu 当前仅支持原生 ARM64 宿主" }
    @Synchronized fun install(context: Context) {
        checkAbi()
        if (!latestInstalled(context)) {
            val conn = URL(spec.source).openConnection().apply { connectTimeout=15000; readTimeout=30000 }
            conn.getInputStream().use { store(context).install(spec, it) }
        }
        useLatest(context)
    }
    @Synchronized fun install(context: Context, input: InputStream) {
        checkAbi()
        store(context).install(spec, input)
        useLatest(context)
    }
}
