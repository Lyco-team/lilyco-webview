package org.lilyco.webview

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.util.UUID

object GameImporter {
    data class Game(val id: String, val name: String, val engine: GameEngine = GameEngine.KIRIKIRI)
    fun list(context: Context): List<Game> = File(context.filesDir, "games").listFiles()
        ?.filter { it.isDirectory && it.name.matches(Regex("[a-f0-9-]{36}")) && File(it,"name").isFile && File(it,"data").isDirectory }
        ?.mapNotNull { dir -> runCatching {
            val marker=File(dir,"engine")
            Game(dir.name,File(dir,"name").readText(),if(marker.isFile) GameEngine.valueOf(marker.readText()) else GameEngine.KIRIKIRI)
        }.getOrNull() }?.sortedBy { it.name } ?: emptyList()
    private fun openSource(context: Context, uri: Uri): InputStream {
        if(uri.scheme=="file") {
            check(android.os.Build.VERSION.SDK_INT>=30 && android.os.Environment.isExternalStorageManager()) { "未授予本地文件访问权限" }
            val file=File(requireNotNull(uri.path)).canonicalFile
            val shared=android.os.Environment.getExternalStorageDirectory().canonicalFile
            require(file.path.startsWith(shared.path+File.separator)) { "文件不在当前用户共享存储内" }
            Diagnostics.record(context,"Import","本地文件读取，大小：${file.length()}")
            return file.inputStream()
        }
        val resolver = context.contentResolver
        Diagnostics.record(context, "Import", "文件提供器：${uri.authority ?: uri.scheme}")
        val stream = runCatching { resolver.openInputStream(uri) }
        stream.getOrNull()?.let { return it }
        Diagnostics.record(context, "Import", "输入流不可用：${stream.exceptionOrNull()?.javaClass?.simpleName ?: "null"}")
        val descriptor = runCatching { resolver.openFileDescriptor(uri, "r") }
        descriptor.getOrNull()?.let {
            Diagnostics.record(context, "Import", "备用文件描述符读取，大小：${it.statSize}")
            return android.os.ParcelFileDescriptor.AutoCloseInputStream(it)
        }
        Diagnostics.record(context, "Import", "文件描述符不可用：${descriptor.exceptionOrNull()?.javaClass?.simpleName ?: "null"}")
        throw java.io.IOException("文件提供器无法打开 APK，请检查文件是否已完整下载及读取授权", descriptor.exceptionOrNull() ?: stream.exceptionOrNull())
    }
    fun import(context: Context, uris: List<Uri>, progress: (String) -> Unit = {}): Game {
        require(uris.isNotEmpty()) { "未选择文件" }
        val id=UUID.randomUUID().toString()
        val root=File(context.filesDir,"games").apply { mkdirs() }
        val stage=File(root,".stage-$id")
        val data=File(stage,"data").apply { check(mkdirs()) { "无法创建游戏暂存目录" } }
        var total=0L
        val started=android.os.SystemClock.elapsedRealtime()
        var lastUpdate=started
        fun report(message:String) {
            Diagnostics.record(context,"Import",message)
            progress(message)
        }
        var engine=GameEngine.KIRIKIRI
        val targets=mutableSetOf<String>()
        fun copy(input: InputStream, name: String) {
            require(GamePackage.safePath(name)) { "无效资源路径" }
            require(targets.add(name.lowercase(java.util.Locale.ROOT))) { "重复资源: $name" }
            val dest=File(data,name).canonicalFile
            require(dest.path.startsWith(data.canonicalPath+File.separator))
            dest.parentFile?.mkdirs()
            require(!dest.exists()) { "重复资源: $name" }
            dest.outputStream().use { out ->
                val buf=ByteArray(65536)
                while(true) {
                    val n=input.read(buf); if(n<0) break
                    total+=n; require(total<=32L*1024*1024*1024) { "资源超过限制" }
                    out.write(buf,0,n)
                    val now=android.os.SystemClock.elapsedRealtime()
                    if(now-lastUpdate>=1000) {
                        lastUpdate=now
                        require(data.usableSpace > 16L*1024*1024) { "存储空间不足" }
                        progress("正在提取 $name · 已写入 ${total/1048576} MB · 平均 ${(total/1048576.0/((now-started).coerceAtLeast(1)/1000.0)).toInt()} MB/s")
                    }
                }
            }
            if(engine==GameEngine.KIRIKIRI) dest.inputStream().use {
                require(it.read()==88 && it.read()==80 && it.read()==51 && it.read()==13) { "无效 XP3: $name" }
            }
        }
        fun name(uri:Uri):String = if(uri.scheme=="file") File(requireNotNull(uri.path)).name else context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null } ?: "game"
        try {
            val filenames=uris.map(::name)
            if(filenames.all { it.endsWith(".xp3",true) }) {
                for((index,uri) in uris.withIndex()) openSource(context,uri).use { copy(it,filenames[index]) }
            } else {
                require(uris.size==1) { "APK / ZIP 请单独导入" }
                val uri=uris.single()
                report("正在识别：${filenames.single()}")
                val spool=File(stage,"source.zip")
                val source=if(uri.scheme=="file") {
                    check(android.os.Build.VERSION.SDK_INT>=30 && android.os.Environment.isExternalStorageManager()) { "未授予本地文件访问权限" }
                    val file=File(requireNotNull(uri.path)).canonicalFile
                    val shared=android.os.Environment.getExternalStorageDirectory().canonicalFile
                    require(file.path.startsWith(shared.path+File.separator))
                    file
                } else {
                    openSource(context,uri).use { input -> spool.outputStream().use { out ->
                        val buffer=ByteArray(65536)
                        var size=0L
                        while(true) {
                            val n=input.read(buffer); if(n<0) break
                            size+=n; require(size<=32L*1024*1024*1024) { "安装包超过限制" }
                            out.write(buffer,0,n)
                            val now=android.os.SystemClock.elapsedRealtime()
                            if(now-lastUpdate>=1000) {
                                lastUpdate=now
                                require(stage.usableSpace>16L*1024*1024) { "存储空间不足" }
                                progress("读取安装包 · ${size/1048576} MB")
                            }
                        }
                    } }
                    spool
                }
                java.util.zip.ZipFile(source).use { zip ->
                    require(zip.size()<=100000) { "压缩包条目过多" }
                    val entries=zip.entries().asSequence().filter { !it.isDirectory }.toList()
                    require(entries.all { GamePackage.safePath(it.name) }) { "压缩包包含不安全路径" }
                    val layout=GamePackage.detect(entries.map { it.name })
                    engine=layout.engine
                    report("识别引擎：${engine.label}")
                    for(entry in entries) {
                        val target=GamePackage.target(layout,entry.name) ?: continue
                        require(entry.size>=0 && entry.size<=32L*1024*1024*1024-total) { "资源超过限制" }
                        require(data.usableSpace>entry.size+16L*1024*1024) { "存储空间不足" }
                        zip.getInputStream(entry).use { copy(it,target) }
                    }
                }
                spool.delete()
            }
            report("资源扫描完成，已写入 ${total/1048576} MB")
            require(targets.isNotEmpty()) { "未找到游戏资源" }
            File(stage,"engine").writeText(engine.name)
            val title=name(uris.first()).substringBeforeLast('.')
            File(stage,"name").writeText(title)
            check(stage.renameTo(File(root,id))) { "无法保存游戏目录" }
            return Game(id,title,engine)
        } finally { stage.deleteRecursively() }
    }
}
