package org.lilyco.webview

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

object GameImporter {
    data class Game(val id: String, val name: String)
    fun list(context: Context): List<Game> = File(context.filesDir, "games").listFiles()
        ?.filter { it.isDirectory && File(it,"name").isFile && File(it,"data").isDirectory }
        ?.map { Game(it.name, File(it,"name").readText()) }?.sortedBy { it.name } ?: emptyList()
    private fun openSource(context: Context, uri: Uri): InputStream {
        if(uri.scheme=="file") {
            check(android.os.Build.VERSION.SDK_INT>=30 && android.os.Environment.isExternalStorageManager()) { "未授予本地文件访问权限" }
            val file=File(requireNotNull(uri.path))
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
        fun copy(input: InputStream, name: String) {
            require(name.matches(Regex("[A-Za-z0-9_.-]+")) && name.endsWith(".xp3",true)) { "不支持的 XP3 文件名: $name" }
            report("正在提取：$name")
            val dest=File(data,name)
            require(!dest.exists()) { "重复资源: $name" }
            dest.outputStream().use { out ->
                val buf=ByteArray(65536)
                while(true) { val n=input.read(buf); if(n<0) break; total+=n; require(total<=32L*1024*1024*1024) { "资源超过限制" }; require(data.usableSpace > n.toLong()+16L*1024*1024) { "存储空间不足" }; out.write(buf,0,n)
                    val now=android.os.SystemClock.elapsedRealtime()
                    if(now-lastUpdate>=1000) {
                        lastUpdate=now
                        progress("正在提取 $name · 已写入 ${total/1048576} MB · 平均 ${(total/1048576.0/((now-started).coerceAtLeast(1)/1000.0)).toInt()} MB/s")
                    }
                }
            }
            dest.inputStream().use { require(it.read()==88 && it.read()==80 && it.read()==51 && it.read()==13) { "无效 XP3: $name" } }
        }
        fun name(uri:Uri):String = if(uri.scheme=="file") File(requireNotNull(uri.path)).name else context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null } ?: "game"
        try {
            for(uri in uris) {
                report("正在查询文件信息")
                val filename=name(uri)
                report("正在打开：$filename")
                if(uri.scheme=="file" && filename.endsWith(".apk",true)) {
                    check(android.os.Build.VERSION.SDK_INT>=30 && android.os.Environment.isExternalStorageManager()) { "未授予本地文件访问权限" }
                    val file=File(requireNotNull(uri.path)).canonicalFile
                    val shared=android.os.Environment.getExternalStorageDirectory().canonicalFile
                    require(file.path.startsWith(shared.path+File.separator)) { "文件不在当前用户共享存储内" }
                    java.util.zip.ZipFile(file).use { zip ->
                        val entries=zip.entries()
                        while(entries.hasMoreElements()) {
                            val entry=entries.nextElement()
                            if(!entry.isDirectory && entry.name.endsWith(".xp3",true))
                                zip.getInputStream(entry).use { copy(it,entry.name.substringAfterLast('/')) }
                        }
                    }
                    continue
                }
                openSource(context, uri).use { input ->
                    report("文件已打开，正在扫描资源")
                    if(filename.endsWith(".xp3",true)) copy(input,filename)
                    else ZipInputStream(input.buffered()).use { zip ->
                        while(true) {
                            val entry=zip.nextEntry ?: break
                            if(!entry.isDirectory && entry.name.endsWith(".xp3",true)) copy(zip,entry.name.substringAfterLast('/'))
                            zip.closeEntry()
                        }
                    }
                }
            }
            report("资源扫描完成，已写入 ${total/1048576} MB")
            require(data.listFiles()?.isNotEmpty()==true) { "未找到 XP3 游戏资源" }
            val title=name(uris.first()).substringBeforeLast('.')
            File(stage,"name").writeText(title)
            check(stage.renameTo(File(root,id))) { "无法保存游戏目录" }
            return Game(id,title)
        } finally { stage.deleteRecursively() }
    }
}
