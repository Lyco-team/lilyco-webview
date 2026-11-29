package org.lilyco.webview

import java.util.Locale

enum class GameEngine(val label: String) {
    KIRIKIRI("Yuzu / KiriKiri"), ONS("ONScripter"), RENPY("Ren'Py"),
    RPG_MV("RPG Maker MV"), RPG_MZ("RPG Maker MZ");
    val playable get() = this == KIRIKIRI || this == RPG_MV || this == RPG_MZ
    val web get() = this == RPG_MV || this == RPG_MZ
}

object GamePackage {
    data class Layout(val engine: GameEngine, val prefix: String = "", val encoded: Boolean = false)
    private fun String.lower() = lowercase(Locale.ROOT)
    fun safePath(path: String): Boolean = path.length in 1..1024 &&
        !path.startsWith("/") && !path.contains('\\') && !path.contains(':') &&
        path.split('/').all { it.isNotEmpty() && it != "." && it != ".." && it.none { c -> c.code < 32 } }

    fun detect(paths: List<String>): Layout {
        require(paths.size <= 100000) { "压缩包条目过多" }
        val names = paths.filter(::safePath).associateBy { it.lower() }
        val candidates = linkedSetOf<Layout>()
        if(names.keys.any { it.endsWith(".xp3") }) candidates.add(Layout(GameEngine.KIRIKIRI))
        for((lower, original) in names) {
            if(lower.endsWith("/nscript.dat") || lower=="nscript.dat" ||
               lower.endsWith("/0.txt") || lower=="0.txt") {
                val prefix=original.substringBeforeLast('/', "").let { if(it.isEmpty()) "" else "$it/" }
                if(names.keys.any { it.startsWith(prefix.lower()) && it.substringAfterLast('/').matches(Regex("arc[0-9]*[.](nsa|ns2|sar)")) })
                    candidates.add(Layout(GameEngine.ONS,prefix))
            }
            if(lower.endsWith("/index.html") || lower=="index.html") {
                val prefix=original.removeSuffix(original.substringAfterLast('/'))
                if(names.containsKey(prefix.lower()+"data/system.json")) {
                    if(names.containsKey(prefix.lower()+"js/rpg_core.js")) candidates.add(Layout(GameEngine.RPG_MV,prefix))
                    if(names.containsKey(prefix.lower()+"js/rmmz_core.js")) candidates.add(Layout(GameEngine.RPG_MZ,prefix))
                }
            }
            if(lower.endsWith(".rpyc") || lower.endsWith(".rpa") || lower.endsWith(".rpy")) {
                val parts=original.split('/')
                val i=parts.indexOfFirst { it.lower() in setOf("game","x-game") }
                if(i>=0 && i<parts.lastIndex) candidates.add(Layout(GameEngine.RENPY,parts.take(i+1).joinToString("/")+"/",parts[i].lower()=="x-game"))
            }
        }
        val distinct=candidates.toList()
        require(distinct.isNotEmpty()) { "未识别支持的游戏引擎（XP3 / ONS / Ren'Py / RPG Maker）" }
        require(distinct.size==1) { "检测到多个引擎或游戏目录，请分开导入" }
        return distinct.single()
    }

    fun target(layout: Layout, path: String): String? {
        require(safePath(path)) { "不安全的归档路径" }
        if(layout.engine==GameEngine.KIRIKIRI)
            return path.substringAfterLast('/').takeIf { it.endsWith(".xp3",true) && it.matches(Regex("[A-Za-z0-9_.-]+")) }
        if(!path.startsWith(layout.prefix)) return null
        var relative=path.removePrefix(layout.prefix)
        if(layout.encoded) relative=relative.split('/').joinToString("/") { it.removePrefix("x-") }
        require(safePath(relative)) { "不安全的资源路径" }
        if(relative.substringAfterLast('.').lower() in setOf("so","dll","exe","dex","apk","jar","class","dylib","sh","bat","cmd","ps1")) return null
        return relative
    }
}
