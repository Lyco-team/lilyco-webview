package org.lilyco.webview

import android.os.Bundle
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
 data class App(val id: String, val name: String, val url: String, val companion: String = "") {
  private fun quote(value: String) = JSONObject.quote(value).replace("\\/", "/")
  fun manifest() = buildString {
   appendLine("id = ${quote(id)}")
   appendLine("name = ${quote(name)}")
   appendLine("entry = ${quote(url)}")
   appendLine("width = 1280")
   appendLine("height = 800")
   if (companion.isNotEmpty()) appendLine("companion = ${quote(companion)}")
  }
 }
 private var rgssState by mutableStateOf(Rgss3Module.Status.MISSING)
 override fun onResume() {
  super.onResume()
  rgssState=Rgss3Module.status(this)
 }
 private val registry by lazy { getSharedPreferences("apps", MODE_PRIVATE) }
 private fun entries() = registry.all.mapNotNull { (id,v) ->
  runCatching { JSONObject(v as String).let { App(id,it.getString("name"),it.getString("url"),it.optString("companion")) } }.getOrNull()
 }.sortedBy { it.name.lowercase() }
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  enableEdgeToEdge()
  Thread {
   Diagnostics.record(this,"Session","APK ${packageManager.getPackageInfo(packageName,0).versionName} Android ${android.os.Build.VERSION.SDK_INT} ABI ${android.os.Build.SUPPORTED_ABIS.joinToString()}")
   Diagnostics.collectKernelExits(this)
  }.start()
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
  var rgssBusy by remember { mutableStateOf(false) }
  var rgssMessage by remember { mutableStateOf("") }
  val prepareRgss: (android.net.Uri?) -> Unit = { uri ->
   rgssBusy=true; rgssMessage=""
   Thread {
    val result=runCatching {
     if(uri==null) Rgss3Module.prepare(this@MainActivity)
     else requireNotNull(contentResolver.openInputStream(uri)) { "无法读取 APK" }.use {
      Rgss3Module.prepare(this@MainActivity,it)
     }
    }
    runOnUiThread {
     rgssBusy=false
     result.onSuccess { file ->
      runCatching { startActivity(Rgss3Module.installIntent(this@MainActivity,file)) }
       .onFailure { rgssMessage=it.message ?: "安装器启动失败" }
     }.onFailure { rgssMessage=it.message ?: "模块下载失败" }
    }
   }.start()
  }
  val rgssPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri!=null) prepareRgss(uri) }
  val requestRgssPermission: () -> Boolean = {
   if(Rgss3Module.canInstall(this@MainActivity)) true
   else {
    runCatching { startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+packageName))) }
     .onFailure { rgssMessage=it.message ?: "无法打开安装授权" }
    false
   }
  }
  var yuzuInstalled by remember { mutableStateOf(YuzuInstaller.installed(this)) }
  var yuzuBusy by remember { mutableStateOf(false) }
  var showLogs by remember { mutableStateOf(false) }
  var yuzuMessage by remember { mutableStateOf("") }
  var games by remember { mutableStateOf(GameImporter.list(this)) }
  var gameId by rememberSaveable { mutableStateOf<String?>(games.firstOrNull()?.id) }
  val importFiles: (List<android.net.Uri>) -> Unit = { uris ->
   if(uris.isNotEmpty()) {
    uris.filter { it.scheme=="content" }.forEach { uri ->
     val grant=runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
     Diagnostics.record(this,"Import",if(grant.isSuccess) "持久读取授权成功" else "持久授权不可用：${grant.exceptionOrNull()?.javaClass?.simpleName}")
    }
    yuzuBusy=true
    yuzuMessage="正在准备导入…"
    Thread {
     Diagnostics.record(this,"Import","开始导入：${uris.size} 个文件")
     val result=runCatching { GameImporter.import(this,uris) { message -> runOnUiThread { yuzuMessage=message } } }
     Diagnostics.record(this,"Import",result.fold({ "导入成功" },{ "失败：${it.javaClass.simpleName}: ${it.message}" }))
     runOnUiThread {
      yuzuBusy=false
      games=GameImporter.list(this)
      val imported=result.getOrNull()
      gameId=games.firstOrNull { it.id==imported?.id }?.id ?: games.firstOrNull()?.id
      yuzuMessage=when {
       result.isFailure -> "导入失败："+(result.exceptionOrNull()?.message ?: result.exceptionOrNull()?.javaClass?.simpleName)
       imported==null || games.none { it.id==imported.id } -> "导入异常：游戏未登记，请检查存储空间"
       else -> "游戏导入完成："+imported.name+" · "+imported.engine.label
      }
     }
    }.start()
   }
  }
  val importer=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), onResult=importFiles)
  var showLocalFiles by remember { mutableStateOf(false) }
  val storageRoot=android.os.Environment.getExternalStorageDirectory().canonicalFile
  var localDirectory by remember { mutableStateOf(storageRoot) }
  var localFiles by remember { mutableStateOf<List<java.io.File>>(emptyList()) }
  var directoryError by remember { mutableStateOf(false) }
  fun browse(directory:java.io.File) {
   val target=runCatching { directory.canonicalFile }.getOrNull() ?: return
   if(target!=storageRoot && !target.path.startsWith(storageRoot.path+java.io.File.separator)) return
   localDirectory=target
   val entries=runCatching { target.listFiles() }.getOrNull()
   directoryError=entries==null
   localFiles=entries?.filter { it.isDirectory || (it.isFile && (it.extension.equals("apk",true)||it.extension.equals("xp3",true)||it.extension.equals("zip",true))) }
    ?.sortedWith(compareBy<java.io.File> { !it.isDirectory }.thenBy { it.name.lowercase() }) ?: emptyList()
  }
  val storageSettings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
   Diagnostics.record(this,"Storage","全部文件访问："+(android.os.Build.VERSION.SDK_INT>=30 && android.os.Environment.isExternalStorageManager()))
  }

  val yuzu=App("org.lilyco.yuzu","Yuzu Engine","http://127.0.0.1:4302")
  val selected=if(selectedId==yuzu.id) yuzu else apps.find { it.id==selectedId }
  if(selected!=null) { Runtime(selected){if(selected.id==yuzu.id) stopService(android.content.Intent(this@MainActivity,KernelService::class.java)); selectedId=null}; return }
  Scaffold(topBar={ LargeTopAppBar(title={Text("Lilyco WebView")}) },
   floatingActionButton={ ExtendedFloatingActionButton(onClick={add=true}) { Text("+  添加应用") } }) { padding ->
   LazyVerticalGrid(columns=GridCells.Adaptive(LilycoLayout.layout_cardMin),modifier=Modifier.fillMaxSize().padding(padding).padding(horizontal=LilycoLayout.spacing_medium),verticalArrangement=Arrangement.spacedBy(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=100.dp)) {
    item(span={GridItemSpan(maxLineSpan)}) { Column { Text("应用中心",style=MaterialTheme.typography.headlineMedium); Text("${apps.size} 个已注册应用 · 原生 WebView",color=MaterialTheme.colorScheme.onSurfaceVariant) } }
    item(span={GridItemSpan(maxLineSpan)}) { OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("搜索应用")},singleLine=true) }
    if(listOf("RGSS3","RPG Maker","Black Souls","mkxp-z","Lilyco Game").any { it.contains(query,true) }) item {
     ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
      Text("RGSS3 · RPG Maker",style=MaterialTheme.typography.titleLarge)
      Text("Black Souls I / II · mkxp-z 原生 GPU")
      Text("独立本机运行模块 · 不需要电脑或局域网")
      val asset=Rgss3Module.asset()
      Text(if(asset==null) "当前架构不支持" else "v0.5.3 · "+asset.abi+" · "+(asset.size/1000000)+" MB")
      when(rgssState) {
       Rgss3Module.Status.TRUSTED -> {
        Text("已安装 · 签名验证通过")
        Button(onClick={
         runCatching { startActivity(Rgss3Module.launchIntent(this@MainActivity)) }
          .onFailure { rgssMessage=it.message ?: "启动失败" }
        }) { Text("打开本地游戏库") }
       }
       Rgss3Module.Status.SIGNATURE_MISMATCH -> Text("检测到其他签名版本；保留现有应用与存档，不覆盖。")
       else -> {
        if(rgssState==Rgss3Module.Status.UPDATE_REQUIRED) Text("已安装旧版本，可更新")
        Button(enabled=asset!=null && !rgssBusy,onClick={if(requestRgssPermission()) prepareRgss(null)}) {
         Text(if(rgssBusy) "校验 / 下载中…" else "下载运行模块")
        }
        OutlinedButton(enabled=asset!=null && !rgssBusy,onClick={if(requestRgssPermission()) rgssPicker.launch(arrayOf("*/*"))}) {
         Text("导入离线运行模块")
        }
       }
      }
      if(rgssMessage.isNotEmpty()) Text(rgssMessage)
      Text("游戏 ZIP、RTP 和存档由原生模块在设备上管理。",style=MaterialTheme.typography.bodySmall)
     } }
    }
    if("游戏中心 Yuzu Engine RenPy ONScripter RPG Maker".contains(query,true) || games.any { it.name.contains(query,true) }) item {
     ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
      Text("游戏中心",style=MaterialTheme.typography.titleLarge)
      Text("Yuzu · Android ARM64 · 内核 "+YuzuInstaller.version(this@MainActivity))
      if(yuzuMessage.isNotEmpty()) Text(yuzuMessage)
      TextButton(onClick={Diagnostics.collectKernelExits(this@MainActivity); showLogs=true}) { Text("诊断与日志") }
      if(showLogs) {
       val logs=Diagnostics.read(this@MainActivity)
       AlertDialog(onDismissRequest={showLogs=false},title={Text("诊断与日志")},
        text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())) { Text(logs) }},
        confirmButton={TextButton(onClick={
         val clipboard=getSystemService(android.content.ClipboardManager::class.java)
         clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Lilyco diagnostics",logs))
        }) { Text("复制日志") }},
        dismissButton={TextButton(onClick={showLogs=false}) { Text("关闭") }})
      }
      run {
       OutlinedButton(enabled=!yuzuBusy,onClick={importer.launch(arrayOf("*/*"))}) { Text("导入游戏 APK / ZIP / XP3") }
       if(android.os.Build.VERSION.SDK_INT>=30) {
        OutlinedButton(enabled=!yuzuBusy,onClick={
         if(!android.os.Environment.isExternalStorageManager()) {
          storageSettings.launch(android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,android.net.Uri.parse("package:"+packageName)))
         } else {
          browse(localDirectory)
          showLocalFiles=true
         }
        }) { Text("本地文件导入 / 存储授权") }
        if(showLocalFiles) AlertDialog(onDismissRequest={showLocalFiles=false},title={Text("选择游戏文件")},
         text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())) {
          Text(localDirectory.path)
          if(localDirectory!=storageRoot) TextButton(onClick={browse(localDirectory.parentFile ?: storageRoot)}) { Text("↑ 上一级") }
          if(directoryError) Text("无法访问此目录，请通过 QQ 另存到共享存储")
          else if(localFiles.isEmpty()) Text("此目录没有子目录或 APK / XP3 文件。若来自应用分身，请先移动到当前用户共享存储。")
          localFiles.forEach { file -> TextButton(onClick={
           if(file.isDirectory) browse(file)
           else { showLocalFiles=false; importFiles(listOf(android.net.Uri.fromFile(file))) }
          }) { Text(if(file.isDirectory) "📁 "+file.name else file.name+" · "+(file.length()/1048576)+" MB") } }
         }},confirmButton={TextButton(onClick={showLocalFiles=false}) { Text("关闭") }})
       }

       Text("游戏库 · ${games.size} 个游戏")
       if(games.isEmpty()) Text("暂无游戏，请导入 APK / ZIP / XP3。")
       games.forEach { game ->
        Row {
         RadioButton(selected=gameId==game.id,onClick={gameId=game.id})
         Column(Modifier.padding(top=8.dp)) {
          Text(game.name)
          Text(game.engine.label + if(!game.engine.playable) " · 已导入，待接入运行内核" else if(game.engine.web && android.os.Build.VERSION.SDK_INT<28) " · 需要 Android 9+" else " · 运行支持预览",style=MaterialTheme.typography.bodySmall)
         }
        }
       }
      }
      OutlinedButton(enabled=!yuzuBusy,onClick={
       yuzuBusy=true
       Thread {
        val result=runCatching { YuzuInstaller.checkAndUpdate(this@MainActivity) }
        runOnUiThread { yuzuBusy=false; yuzuInstalled=YuzuInstaller.installed(this@MainActivity); yuzuMessage=result.getOrElse { "检查更新失败："+(it.message ?: it.javaClass.simpleName) } }
       }.start()
      }) { Text("检查并更新内核") }
      val currentGame=games.firstOrNull { it.id==gameId }
      val isWebGame=currentGame?.engine?.web==true
      val canStart=currentGame?.engine==GameEngine.KIRIKIRI || (isWebGame && android.os.Build.VERSION.SDK_INT>=28)
      Button(enabled=!yuzuBusy && (canStart || (currentGame==null && !yuzuInstalled)),onClick={
       yuzuBusy=true; yuzuMessage=""
       if(isWebGame) {
        startActivity(android.content.Intent(this@MainActivity,WebGameActivity::class.java).putExtra("game",gameId))
        yuzuBusy=false
       } else if(!yuzuInstalled) Thread {
        Diagnostics.record(this@MainActivity,"Kernel","开始下载内核")
        val result=runCatching { YuzuInstaller.install(this@MainActivity) }
        Diagnostics.record(this@MainActivity,"Kernel",result.fold({"安装成功"},{"安装失败：${it.javaClass.simpleName}: ${it.message}"}))
        runOnUiThread { yuzuBusy=false; yuzuInstalled=YuzuInstaller.installed(this@MainActivity); yuzuMessage=result.exceptionOrNull()?.message ?: "安装完成" }
       }.start()
       else {
        Diagnostics.collectKernelExits(this@MainActivity)
        Diagnostics.record(this@MainActivity,"Session","启动游戏 · 内核 "+YuzuInstaller.version(this@MainActivity))
        startService(android.content.Intent(this@MainActivity,KernelService::class.java).putExtra("game",gameId))
        Thread {
         val ready=runCatching {
          repeat(40) {
           try { val c=java.net.URL(yuzu.url).openConnection() as java.net.HttpURLConnection; c.connectTimeout=300; c.readTimeout=300
            val ok=try { c.responseCode==200 } finally { c.disconnect() }
            if(ok) return@runCatching true
           } catch(_:Exception) {}
           Thread.sleep(250)
          }; false
         }.getOrDefault(false)
         Diagnostics.record(this@MainActivity,"Kernel","HTTP readiness: $ready")
         if(ready) YuzuInstaller.confirmLaunch(this@MainActivity)
         runOnUiThread { yuzuBusy=false; if(ready) selectedId=yuzu.id else {
          stopService(android.content.Intent(this@MainActivity,KernelService::class.java))
          val restored=runCatching { YuzuInstaller.rollback(this@MainActivity) }.getOrDefault(false)
          yuzuInstalled=YuzuInstaller.installed(this@MainActivity)
          yuzuMessage=if(restored) "启动失败，已恢复上一个内核，请重新启动" else "内核启动失败"
         } }
        }.start()
       }
      }) { Text(if(yuzuBusy) "处理中…" else if(isWebGame) "启动 RPG Maker" else if(currentGame?.engine?.playable==false) "待接入内核" else if(yuzuInstalled) "启动 Yuzu" else "下载 Yuzu 内核") }
     } }
    }
    if(apps.isEmpty()) item(span={GridItemSpan(maxLineSpan)}) { ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(24.dp)){Text("你的应用库",style=MaterialTheme.typography.titleLarge);Text("安装本地渲染模块，或添加独立的 HTTPS / 本机 HTTP 应用。")}} }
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
   var companion by rememberSaveable { mutableStateOf("") }
   AlertDialog(onDismissRequest={add=false},title={Text("添加应用")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
    OutlinedTextField(name,{name=it},label={Text("应用名称")},singleLine=true)
    OutlinedTextField(id,{id=it},label={Text("应用 ID")},singleLine=true)
    OutlinedTextField(url,{url=it},label={Text("HTTPS / 本机 HTTP")},singleLine=true)
    OutlinedTextField(companion,{companion=it},label={Text("本机播放器地址（可选）")},singleLine=true)
    if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
   }},confirmButton={TextButton(onClick={
    val app=App(id.trim(),name.trim(),url.trim(),companion.trim())
    if(!validate(app.manifest())) error="配置无效：请检查 ID、名称和地址"
    else if(registry.contains(app.id)) error="应用 ID 已存在"
    else { registry.edit().putString(app.id,JSONObject().put("name",app.name).put("url",app.url).put("companion",app.companion).toString()).apply(); apps=entries(); add=false }
   }){Text("添加")}},dismissButton={TextButton(onClick={add=false}){Text("取消")}})
  }
  apps.find { it.id==detailsId }?.let { app ->
   AlertDialog(onDismissRequest={detailsId=null},title={Text(app.name)},text={Text("ID: ${app.id}\n入口: ${app.url}\n播放器: ${app.companion.ifBlank { "—" }}\n安全策略：只允许已配置的来源，禁止文件访问")},confirmButton={TextButton(onClick={registry.edit().remove(app.id).apply();apps=entries();detailsId=null}){Text("移除应用",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={detailsId=null}){Text("关闭")}})
  }
 }
 @OptIn(ExperimentalMaterial3Api::class)
 @Composable private fun Runtime(app:App,close:()->Unit) {
  val context=LocalContext.current
  val manifest=app.manifest()
  var progress by remember { mutableIntStateOf(0) }
  var error by remember { mutableStateOf(false) }
  var immersive by rememberSaveable { mutableStateOf(false) }
  var rendererGone by remember { mutableStateOf(false) }
  val web=if(rendererGone) null else remember(app.id) { WebView(context).apply {
   settings.javaScriptEnabled=true; settings.domStorageEnabled=true
   settings.allowFileAccess=false; settings.allowContentAccess=false
   settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
   webViewClient=object:WebViewClient(){
    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=!allows(manifest,request.url.toString())
    override fun onPageFinished(view:WebView,url:String) {
     if(app.id=="org.lilyco.yuzu") Diagnostics.record(context,"WebView","页面加载完成 · ${view.width}×${view.height}px")
    }
    @android.annotation.TargetApi(26)
    override fun onRenderProcessGone(view:WebView,detail:RenderProcessGoneDetail):Boolean {
     if(app.id=="org.lilyco.yuzu") Diagnostics.record(context,"WebView","渲染进程退出 · crash=${detail.didCrash()} priority=${detail.rendererPriorityAtExit()}")
     (view.parent as? android.view.ViewGroup)?.removeView(view)
     rendererGone=true
     return true
    }
    override fun onReceivedError(view:WebView,request:WebResourceRequest,e:WebResourceError){
     if(request.isForMainFrame)error=true
     if(app.id=="org.lilyco.yuzu") Diagnostics.record(context,"WebView","资源读取失败：${request.url.path}?${request.url.encodedQuery.orEmpty()} · ${e.errorCode} ${e.description}")
    }
    override fun onReceivedHttpError(view:WebView,request:WebResourceRequest,response:WebResourceResponse){
     if(app.id=="org.lilyco.yuzu") Diagnostics.record(context,"WebView","HTTP ${response.statusCode} · ${request.url.path}?${request.url.encodedQuery.orEmpty()}")
    }
   }
   webChromeClient=object:WebChromeClient(){
    override fun onProgressChanged(view:WebView,p:Int){progress=p}
    override fun onConsoleMessage(message:ConsoleMessage):Boolean {
     if(app.id=="org.lilyco.yuzu") Diagnostics.record(context,"JS","${message.messageLevel()} · line ${message.lineNumber()} · ${message.message()}")
     return true
    }
   }
   if(validate(manifest)) loadUrl(app.url) else error=true
  } }
  DisposableEffect(web){onDispose{web?.let { runCatching { it.destroy() } }}}
  BackHandler { if(immersive) immersive=false else if(web?.canGoBack()==true) web.goBack() else close() }
  Scaffold(topBar={if(!immersive) TopAppBar(title={Text(app.name)},navigationIcon={TextButton(onClick=close){Text("返回")}},actions={TextButton(onClick={immersive=true}){Text("全屏")};TextButton(onClick={error=false;if(rendererGone) rendererGone=false else web?.reload()}){Text("刷新")}})}) { padding ->
   Column(Modifier.fillMaxSize().padding(padding)){
    if(progress<100) LinearProgressIndicator(progress={progress/100f},modifier=Modifier.fillMaxWidth())
    if(error) TextButton(onClick={error=false;if(rendererGone) rendererGone=false else web?.reload()}){Text("页面加载失败，点击重试")}
    if(rendererGone) TextButton(onClick={rendererGone=false;error=false;progress=0}) { Text("渲染进程已退出，点击重新加载") }
    if(web!=null) AndroidView(factory={web},modifier=Modifier.weight(1f).fillMaxWidth())
   }
  }
 }
}
