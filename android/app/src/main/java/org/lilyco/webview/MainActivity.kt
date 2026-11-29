package org.lilyco.webview

import android.os.Bundle
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

class MainActivity : ComponentActivity() {
 companion object {
  init { System.loadLibrary("lilyco_webview_android") }
  @JvmStatic external fun validate(manifest: String): Boolean
  @JvmStatic external fun allows(manifest: String, target: String): Boolean
 }
 data class App(val id:String,val name:String,val url:String) {
  fun manifest() = "id = ${JSONObject.quote(id)}\nname = ${JSONObject.quote(name).replace("\\/","/")}\nentry = ${JSONObject.quote(url).replace("\\/","/")}\nwidth = 1280\nheight = 800\n"
 }
 private val registry by lazy { getSharedPreferences("apps", MODE_PRIVATE) }
 private fun entries() = registry.all.mapNotNull { (id,v) ->
  runCatching { JSONObject(v as String).let { App(id,it.getString("name"),it.getString("url")) } }.getOrNull()
 }.sortedBy { it.name.lowercase() }
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  enableEdgeToEdge()
  setContent {
   val dark = isSystemInDarkTheme()
   val colors = if(dark) LilycoDark else LilycoLight
   MaterialTheme(colorScheme=colors) { Manager() }
  }
 }
 @OptIn(ExperimentalMaterial3Api::class)
 @Composable private fun Manager() {
  var apps by remember { mutableStateOf(entries()) }
  var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
  var detailsId by rememberSaveable { mutableStateOf<String?>(null) }
  var query by rememberSaveable { mutableStateOf("") }
  var add by rememberSaveable { mutableStateOf(false) }
  val selected=apps.find { it.id==selectedId }
  if(selected!=null) { Runtime(selected){selectedId=null}; return }
  Scaffold(topBar={ LargeTopAppBar(title={Text("Lilyco WebView")}) },
   floatingActionButton={ ExtendedFloatingActionButton(onClick={add=true}) { Text("+  添加应用") } }) { padding ->
   LazyVerticalGrid(columns=GridCells.Adaptive(LilycoLayout.layout_cardMin),modifier=Modifier.fillMaxSize().padding(padding).padding(horizontal=LilycoLayout.spacing_medium),verticalArrangement=Arrangement.spacedBy(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=100.dp)) {
    item(span={GridItemSpan(maxLineSpan)}) { Column { Text("应用中心",style=MaterialTheme.typography.headlineMedium); Text("${apps.size} 个已注册应用 · 原生 WebView",color=MaterialTheme.colorScheme.onSurfaceVariant) } }
    item(span={GridItemSpan(maxLineSpan)}) { OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("搜索应用")},singleLine=true) }
    if(apps.isEmpty()) item(span={GridItemSpan(maxLineSpan)}) { ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(24.dp)){Text("你的应用库",style=MaterialTheme.typography.titleLarge);Text("添加 HTTPS 或本机 HTTP 应用，随时启动。")}} }
    items(apps.filter { it.name.contains(query,true)||it.id.contains(query,true) },key={it.id}) { app ->
     ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
      Text(app.name,style=MaterialTheme.typography.titleLarge)
      Text(app.url,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { Button(onClick={selectedId=app.id}){Text("启动")}; OutlinedButton(onClick={detailsId=app.id}){Text("管理")} }
     } }
    }
   }
  }
  if(add) {
   var id by rememberSaveable { mutableStateOf("") }; var name by rememberSaveable { mutableStateOf("") }; var url by rememberSaveable { mutableStateOf("") }; var error by remember { mutableStateOf("") }
   AlertDialog(onDismissRequest={add=false},title={Text("添加应用")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
    OutlinedTextField(name,{name=it},label={Text("应用名称")},singleLine=true)
    OutlinedTextField(id,{id=it},label={Text("应用 ID")},singleLine=true)
    OutlinedTextField(url,{url=it},label={Text("HTTPS / 本机 HTTP")},singleLine=true)
    if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
   }},confirmButton={TextButton(onClick={
    val app=App(id.trim(),name.trim(),url.trim())
    if(!validate(app.manifest())) error="配置无效：请检查 ID、名称和地址"
    else if(registry.contains(app.id)) error="应用 ID 已存在"
    else { registry.edit().putString(app.id,JSONObject().put("name",app.name).put("url",app.url).toString()).apply(); apps=entries(); add=false }
   }){Text("添加")}},dismissButton={TextButton(onClick={add=false}){Text("取消")}})
  }
  apps.find { it.id==detailsId }?.let { app ->
   AlertDialog(onDismissRequest={detailsId=null},title={Text(app.name)},text={Text("ID: ${app.id}\n入口: ${app.url}\n安全策略：同源导航，禁止文件访问")},confirmButton={TextButton(onClick={registry.edit().remove(app.id).apply();apps=entries();detailsId=null}){Text("移除应用",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={detailsId=null}){Text("关闭")}})
  }
 }
 @OptIn(ExperimentalMaterial3Api::class)
 @Composable private fun Runtime(app:App,close:()->Unit) {
  val context=LocalContext.current
  val manifest=app.manifest()
  var progress by remember { mutableIntStateOf(0) }
  var error by remember { mutableStateOf(false) }
  var immersive by rememberSaveable { mutableStateOf(false) }
  val web=remember(app.id) { WebView(context).apply {
   settings.javaScriptEnabled=true; settings.domStorageEnabled=true
   settings.allowFileAccess=false; settings.allowContentAccess=false
   settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
   webViewClient=object:WebViewClient(){
    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=!allows(manifest,request.url.toString())
    override fun onReceivedError(view:WebView,request:WebResourceRequest,e:WebResourceError){if(request.isForMainFrame)error=true}
   }
   webChromeClient=object:WebChromeClient(){override fun onProgressChanged(view:WebView,p:Int){progress=p}}
   if(validate(manifest)) loadUrl(app.url) else error=true
  } }
  DisposableEffect(web){onDispose{web.stopLoading();web.destroy()}}
  BackHandler { if(immersive) immersive=false else if(web.canGoBack()) web.goBack() else close() }
  Scaffold(topBar={if(!immersive) TopAppBar(title={Text(app.name)},navigationIcon={TextButton(onClick=close){Text("返回")}},actions={TextButton(onClick={immersive=true}){Text("全屏")};TextButton(onClick={error=false;web.reload()}){Text("刷新")}})}) { padding ->
   Column(Modifier.fillMaxSize().padding(padding)){
    if(progress<100) LinearProgressIndicator(progress={progress/100f},modifier=Modifier.fillMaxWidth())
    if(error) TextButton(onClick={error=false;web.reload()}){Text("页面加载失败，点击重试")}
    AndroidView(factory={web},modifier=Modifier.weight(1f).fillMaxWidth())
   }
  }
 }
}
