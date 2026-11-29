package org.lilyco.webview;
import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import android.webkit.*;
import org.json.JSONObject;
import java.util.Iterator;

public class MainActivity extends Activity {
 static { System.loadLibrary("lilyco_webview_android"); }
 static native boolean validate(String manifest);
 static native boolean allows(String manifest,String target);
 LinearLayout layout;
 WebView web;
 android.content.SharedPreferences registry;
 @Override public void onCreate(Bundle b){super.onCreate(b);registry=getSharedPreferences("apps",MODE_PRIVATE); showManager();}
 String manifest(String id,String name,String url){return "id = "+JSONObject.quote(id)+"\nname = "+JSONObject.quote(name).replace("\\/","/")+"\nentry = "+JSONObject.quote(url).replace("\\/","/")+"\nwidth = 1280\nheight = 800\n";}
 void showManager(){
  if(web!=null){web.destroy();web=null;}
  ScrollView scroll=new ScrollView(this);layout=new LinearLayout(this);layout.setOrientation(1);layout.setPadding(24,64,24,24);scroll.addView(layout);setContentView(scroll);
  TextView title=new TextView(this);title.setText("Lilyco WebView · 应用管理");title.setTextSize(24);layout.addView(title);
  EditText id=new EditText(this);id.setHint("应用 ID");layout.addView(id);
  EditText name=new EditText(this);name.setHint("应用名称");layout.addView(name);
  EditText url=new EditText(this);url.setHint("HTTPS 或本机 HTTP 地址");layout.addView(url);
  Button add=new Button(this);add.setText("注册应用");layout.addView(add);
  add.setOnClickListener(v->{String i=id.getText().toString(),n=name.getText().toString(),u=url.getText().toString();String m=manifest(i,n,u);if(!validate(m)){Toast.makeText(this,"配置无效",0).show();return;} if(registry.contains(i)){Toast.makeText(this,"应用已存在",0).show();return;}try{registry.edit().putString(i,new JSONObject().put("name",n).put("url",u).toString()).apply();showManager();}catch(Exception e){Toast.makeText(this,"保存失败",0).show();}});
  for(String key:registry.getAll().keySet()){try{JSONObject a=new JSONObject(registry.getString(key,""));String n=a.getString("name"),u=a.getString("url");Button open=new Button(this);open.setText(n+" · 启动");layout.addView(open);open.setOnClickListener(v->launch(manifest(key,n,u),u));Button remove=new Button(this);remove.setText("移除 "+n);layout.addView(remove);remove.setOnClickListener(v->{registry.edit().remove(key).apply();showManager();});}catch(Exception ignored){}}
 }
 void launch(String m,String url){
  if(!validate(m))return;
  web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !allows(m,r.getUrl().toString());}});
  setContentView(web);web.loadUrl(url);
 }
 @Override public void onBackPressed(){if(web!=null){if(web.canGoBack())web.goBack();else showManager();}else super.onBackPressed();}
 @Override protected void onDestroy(){if(web!=null)web.destroy();super.onDestroy();}
}
