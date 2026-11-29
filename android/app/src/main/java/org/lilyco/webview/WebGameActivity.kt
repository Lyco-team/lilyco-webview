package org.lilyco.webview

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.webkit.*
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale

/** Offline RPG Maker HTML runtime. Never executes the APK's native libraries. */
class WebGameActivity : Activity() {
    private var web: WebView? = null
    companion object {
        private var configured=false
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(Build.VERSION.SDK_INT<28) { finish(); return }
        val id=intent.getStringExtra("game") ?: run { finish(); return }
        val game=GameImporter.list(this).firstOrNull { it.id==id && it.engine.web } ?: run { finish(); return }
        if(!configured) {
            WebView.setDataDirectorySuffix("offline-game")
            val workers=ServiceWorkerController.getInstance()
            workers.serviceWorkerWebSettings.apply {
                blockNetworkLoads=true
                allowFileAccess=false
                allowContentAccess=false
            }
            workers.setServiceWorkerClient(object:ServiceWorkerClient() {
                override fun shouldInterceptRequest(request:WebResourceRequest):WebResourceResponse = blocked()
            })
            configured=true
        }
        val root=File(filesDir,"games/${game.id}/data").canonicalFile
        val host="game-${game.id}.invalid"
        fun local(uri:android.net.Uri)=uri.scheme=="https" && uri.host==host && uri.port==-1 && uri.userInfo==null
        web=WebView(this).apply {
            settings.apply {
                javaScriptEnabled=true
                domStorageEnabled=true
                allowFileAccess=false
                allowContentAccess=false
                blockNetworkLoads=true
                mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically=false
            }
            webViewClient=object:WebViewClient() {
                override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=!local(request.url)
                override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest):WebResourceResponse {
                    if(!local(request.url) || request.method!="GET") return blocked()
                    val path=request.url.path?.removePrefix("/") ?: return blocked()
                    if(!GamePackage.safePath(path)) return blocked()
                    return runCatching {
                        val file=File(root,path).canonicalFile
                        if(!file.path.startsWith(root.path+File.separator)||!file.isFile) return@runCatching missing()
                        val mime=mime(file)
                        val headers=mutableMapOf(
                            "Cache-Control" to "no-store",
                            "X-Content-Type-Options" to "nosniff",
                            "Content-Security-Policy" to "default-src 'self' data: blob:; script-src 'self' 'unsafe-inline' 'unsafe-eval'; style-src 'self' 'unsafe-inline'; connect-src 'self'; object-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'self'",
                            "Accept-Ranges" to "bytes"
                        )
                        val length=file.length()
                        val range=request.requestHeaders.entries.firstOrNull { it.key.equals("Range",true) }?.value
                        if(range!=null) {
                            val match=Regex("bytes=([0-9]+)-([0-9]*)").matchEntire(range)
                            val start=match?.groupValues?.get(1)?.toLongOrNull()
                            val end=match?.groupValues?.get(2)?.toLongOrNull()?.coerceAtMost(length-1) ?: (length-1)
                            if(start==null || start>=length || end<start)
                                return@runCatching WebResourceResponse("text/plain","UTF-8",416,"Range Not Satisfiable",mapOf("Content-Range" to "bytes */$length"),ByteArrayInputStream(byteArrayOf()))
                            val count=end-start+1
                            headers["Content-Range"]="bytes $start-$end/$length"
                            headers["Content-Length"]=count.toString()
                            val stream=FileInputStream(file)
                            stream.channel.position(start)
                            return@runCatching WebResourceResponse(mime,null,206,"Partial Content",headers,LimitedStream(stream,count))
                        }
                        headers["Content-Length"]=length.toString()
                        WebResourceResponse(mime,null,200,"OK",headers,FileInputStream(file))
                    }.getOrElse { missing() }
                }
                override fun onReceivedError(view:WebView,request:WebResourceRequest,error:WebResourceError) {
                    Diagnostics.record(this@WebGameActivity,"WebGame","${request.url.path} · ${error.errorCode}")
                }
            }
            webChromeClient=object:WebChromeClient() {
                override fun onConsoleMessage(message:ConsoleMessage):Boolean {
                    if(message.messageLevel()==ConsoleMessage.MessageLevel.ERROR)
                        Diagnostics.record(this@WebGameActivity,"WebGame",message.message())
                    return true
                }
            }
            setDownloadListener { _,_,_,_,_ -> }
            setContentView(this)
            loadUrl("https://$host/index.html")
        }
    }
    override fun onDestroy() {
        web?.let { it.stopLoading(); (it.parent as? android.view.ViewGroup)?.removeView(it); it.destroy() }
        web=null
        super.onDestroy()
    }
    private fun blocked()=WebResourceResponse("text/plain","UTF-8",403,"Forbidden",emptyMap(),ByteArrayInputStream(byteArrayOf()))
    private fun missing()=WebResourceResponse("text/plain","UTF-8",404,"Not Found",emptyMap(),ByteArrayInputStream(byteArrayOf()))
    private fun mime(file:File):String = when(file.extension.lowercase(Locale.ROOT)) {
        "html","htm" -> "text/html"
        "js","mjs" -> "application/javascript"
        "json" -> "application/json"
        "css" -> "text/css"
        "wasm" -> "application/wasm"
        "ogg" -> "audio/ogg"
        "m4a" -> "audio/mp4"
        "woff2" -> "font/woff2"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT)) ?: "application/octet-stream"
    }
    private class LimitedStream(private val input:InputStream,private var left:Long):InputStream() {
        override fun read():Int {
            if(left<=0) return -1
            val value=input.read()
            if(value>=0) left--
            return value
        }
        override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
            if(length==0) return 0
            if(left<=0) return -1
            val count=input.read(buffer,offset,minOf(length.toLong(),left).toInt())
            if(count>0) left-=count
            return count
        }
        override fun close()=input.close()
    }
}
