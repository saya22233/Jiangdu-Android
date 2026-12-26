package net.jiangdu.sgs;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import android.app.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.content.DialogInterface;
import java.io.*;
import java.lang.reflect.*;
import org.json.JSONObject;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;
import org.robolectric.Shadows;
import android.webkit.WebView;
import androidx.webkit.*;
import java.util.Set;
import android.net.Uri;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="zh-rCN-w390dp-h844dp-port-xhdpi",instrumentedPackages={"androidx.webkit"}, shadows={UiTest.Features.class,UiTest.WebTools.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiTest {
  private android.net.ConnectivityManager cm;
  private android.net.Network wifi;
  @org.junit.Before public void onlineByDefault(){
    cm=org.robolectric.RuntimeEnvironment.getApplication().getSystemService(android.net.ConnectivityManager.class);
    var shadow=Shadows.shadowOf(cm);
    shadow.setActiveNetworkInfo(org.robolectric.shadows.ShadowNetworkInfo.newInstance(android.net.NetworkInfo.DetailedState.CONNECTED,
       android.net.ConnectivityManager.TYPE_WIFI,0,true,android.net.NetworkInfo.State.CONNECTED));
    shadow.setDefaultNetworkActive(true);
    wifi=cm.getActiveNetwork();
    var internet=org.robolectric.shadows.ShadowNetworkCapabilities.newInstance();
    Shadows.shadowOf(internet).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
    shadow.setNetworkCapabilities(wifi,internet);
    Features.available=true;Features.broken=false;
    WebTools.attached.clear();
  }
  private void waitMs(long ms){Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));}
  private void connectivity(boolean on) {
    for(var callback:Shadows.shadowOf(cm).getNetworkCallbacks()){
      if(on)callback.onAvailable(wifi);else callback.onLost(wifi);
    }
    waitMs(1100);
  }
  @Implements(value=WebViewFeature.class,isInAndroidSdk=false)
  public static class Features {
    static boolean available=true,broken=false,multi=true;
    @Implementation public static boolean isFeatureSupported(String feature) {
      if (broken) throw new ExceptionInInitializerError();
      if(WebViewFeature.MULTI_PROFILE.equals(feature) && !multi)return false;
      return available;
    }
  }
  @Implements(value=WebViewCompat.class,isInAndroidSdk=false)
  public static class WebTools {
    static final java.util.Map<WebView,String> attached=new java.util.IdentityHashMap<>();
    @Implementation public static void setProfile(WebView v,String id){
      assertTrue(id.startsWith("jd_"));
      assertFalse(attached.containsKey(v));
      attached.put(v,id);
    }
    @Implementation public static Profile getProfile(WebView v){
      String id=attached.get(v);assertNotNull(id);
      return (Profile)java.lang.reflect.Proxy.newProxyInstance(Profile.class.getClassLoader(),new Class[]{Profile.class},(o,m,args)->{
        if(m.getName().equals("getName"))return id;
        if(m.getName().equals("getCookieManager"))return android.webkit.CookieManager.getInstance();
        throw new AssertionError(m.getName());
      });
    }
    static WebViewCompat.WebMessageListener listener;
    @Implementation public static void addWebMessageListener(WebView v,String name,Set<String> origins,WebViewCompat.WebMessageListener l) {
      assertEquals("Jiangdu",name);assertEquals(Set.of("https://web.sanguosha.com"),origins);listener=l;
    }
    @Implementation public static ScriptHandler addDocumentStartJavaScript(WebView v,String code,Set<String> origins) {
      assertTrue(code.contains("platformLoginBack"));assertEquals(Set.of("https://web.sanguosha.com"),origins);
      return ()->{};
    }
  }
  private WebView web(MainActivity a) throws Exception {
    Field f=MainActivity.class.getDeclaredField("web");f.setAccessible(true);return (WebView)f.get(a);
  }
  private void idle() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
  private void event(MainActivity a,String status) throws Exception {
    WebTools.listener.onPostMessage(web(a),new WebMessageCompat(status),Uri.parse(SteamFlow.ORIGIN),true,
      new JavaScriptReplyProxy(){public void postMessage(String m){}public void postMessage(byte[] b){fail();}});
  }
  private void activeGame(MainActivity a) throws Exception {
    startGame(a);event(a,"ready:320061");event(a,"delivered");
  }
  @Test public void shortDropKeepsWebViewAndCancelsCountdown() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();activeGame(a);var w=web(a);var v=a.findViewById(android.R.id.content);
      connectivity(false);assertNotNull(button(v,"网络已断开"));event(a,"socket-down");
      waitMs(19000);assertSame(w,web(a));connectivity(true);
      assertNotNull(button(v,"秒后重新登录"));event(a,"socket-up");
      waitMs(18000);assertSame(w,web(a));
    }
  }
  @Test public void interruptedMatchFreshAuthAndUserCanCancel() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();activeGame(a);var w=web(a);
      connectivity(false);event(a,"socket-down");connectivity(true);
      button(a.findViewById(android.R.id.content),"秒后重新登录").performClick();
      waitMs(17000);assertSame(w,web(a));
      event(a,"socket-up");connectivity(false);event(a,"socket-down");connectivity(true);waitMs(16000);
      assertNotSame(w,web(a));assertTrue(Shadows.shadowOf(web(a)).getLastLoadedUrl().startsWith("https://store.steampowered.com/oauth/login?"));
    }
  }
  @Test public void noForcedReloadOnNetworkChangeAlone() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();activeGame(a);var w=web(a);
      connectivity(false);connectivity(true);waitMs(20000);
      assertSame(w,web(a));
    }
  }
  @Test public void freshAttemptsBoundedAndCancelStopsTimers() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();var v=a.findViewById(android.R.id.content);
      button(v,"使用 Steam 登录").performClick();assertNotNull(web(a));
      var retry=MainActivity.class.getDeclaredMethod("retryTransport");retry.setAccessible(true);
      var urls=new java.util.HashSet<String>();
      for(int delay:new int[]{2000,4000,8000}){
        assertTrue(urls.add(Shadows.shadowOf(web(a)).getLastLoadedUrl()));
        retry.invoke(a);waitMs(delay-100);assertNull(web(a));waitMs(200);assertNotNull(web(a));
      }
      retry.invoke(a);waitMs(15000);assertNull(web(a));assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
      ShadowAlertDialog.getLatestAlertDialog().dismiss();button(v,"使用 Steam 登录").performClick();
      retry.invoke(a);a.onBackPressed();waitMs(16000);assertNull(web(a));
    }
  }
  @Test public void unsupportedProfileNeverFallsBackSilently() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();var v=a.findViewById(android.R.id.content);
      var book=new AccountBook(a);String extra=book.add("测试小号");
      Features.multi=false;
      button(v,"使用 Steam 登录").performClick();
      assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
      assertNull(web(a));assertEquals(extra,book.current());
      ShadowAlertDialog.getLatestAlertDialog().dismiss();
      button(v,"切换账号").performClick();button(v,"选用").performClick();
      assertEquals(AccountBook.DEFAULT,book.current());button(v,"使用 Steam 登录").performClick();
      assertNotNull(web(a));assertNull(WebTools.attached.get(web(a)));
    } finally {Features.multi=true;}
  }
  @Test public void offlineLoginDoesNotRestartUntilForeground() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();var v=a.findViewById(android.R.id.content);
      connectivity(false);button(v,"使用 Steam 登录").performClick();waitMs(12000);
      assertNull(web(a));assertNotNull(button(v,"等待网络恢复"));
      c.pause();connectivity(true);waitMs(15000);assertNull(web(a));
      c.resume();waitMs(2150);assertNotNull(web(a));
      assertTrue(Shadows.shadowOf(web(a)).getLastLoadedUrl().startsWith("https://store.steampowered.com/oauth/login?"));
    }
  }
  @Test public void backgroundDoesNotRestartMatchAndRestoredConnectionWins() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();activeGame(a);WebView old=web(a);
      connectivity(false);event(a,"socket-down");connectivity(true);c.pause();
      waitMs(17000);assertSame(old,web(a));c.resume();
      waitMs(2000);event(a,"socket-up");waitMs(20000);assertSame(old,web(a));
    }
  }
  @Test public void separateWebProfilesAndIdentityMismatch() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();var v=a.findViewById(android.R.id.content);
      button(v,"添加账号").performClick();
      AlertDialog add=ShadowAlertDialog.getLatestAlertDialog();
      EditText field=(EditText)findEdit(add.getWindow().getDecorView());assertNotNull(field);
      field.setText("周末小号");add.getButton(DialogInterface.BUTTON_POSITIVE).performClick();idle();
      AccountBook book=new AccountBook(a);
      var selected=book.current();assertTrue(selected.startsWith("jd_"));
      assertEquals(selected,WebTools.attached.get(web(a)));startGame(a);
      assertEquals(selected,WebTools.attached.get(web(a)));assertTrue(book.bound(selected));
      assertFalse(book.bound(AccountBook.DEFAULT));
      var game=MainActivity.class.getDeclaredMethod("game",JSONObject.class);game.setAccessible(true);
      game.invoke(a,new JSONObject().put("account","other").put("channel_id","320061"));
      assertNull(web(a));assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
      assertTrue(book.matches(selected,"offline-test"));assertFalse(book.matches(selected,"other"));
      ShadowAlertDialog.getLatestAlertDialog().dismiss();button(v,"快捷登录").performClick();
      assertEquals(selected,WebTools.attached.get(web(a)));a.onBackPressed();
      book.rename(AccountBook.DEFAULT,"主账号");book.bind(AccountBook.DEFAULT,"another");
      book.add("备用账号");book.select(selected);
      button(v,"切换账号").performClick();idle();layout(v,780,1540);
      Bitmap bitmap=Bitmap.createBitmap(780,1540,Bitmap.Config.ARGB_8888);
      v.draw(new Canvas(bitmap));
      try(var out=new FileOutputStream("validation/accounts.png")){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
      button(v,"选用").performClick();assertEquals(AccountBook.DEFAULT,book.current());
      button(v,"快捷登录").performClick();assertNotNull(web(a));assertNull(WebTools.attached.get(web(a)));
    }
  }
  private View findEdit(View v) {
    if(v instanceof EditText)return v;
    if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
       View t=findEdit(((ViewGroup)v).getChildAt(i));if(t!=null)return t;
    }
    return null;
  }
  private void startGame(MainActivity a) throws Exception {
    Method m=MainActivity.class.getDeclaredMethod("game",JSONObject.class);m.setAccessible(true);
    m.invoke(a,new JSONObject().put("channel_id","320061").put("account","offline-test").put("token","never-copy"));
  }
  private void layout(View root,int w,int h) {
    root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
    root.layout(0,0,w,h);
  }
  @Test public void unsupportedWebView() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();View v=a.findViewById(android.R.id.content);
      Features.available=false;
      button(v,"使用 Steam 登录").performClick();
      assertNull(web(a));assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
      ShadowAlertDialog.getLatestAlertDialog().dismiss();
      Features.broken=true;
      button(v,"使用 Steam 登录").performClick();
      assertNull(web(a));assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }finally{Features.broken=false;Features.available=true;}
  }
  @Test public void reloadRequiresFreshLoginAndDiagnosticIsSafe() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();startGame(a);var w=web(a);
      var client=Shadows.shadowOf(w).getWebViewClient();
      client.onPageStarted(w,SteamFlow.GAME+"320061",null);
      assertSame(w,web(a));
      client.onPageStarted(w,SteamFlow.GAME+"320061",null);
      idle();assertNull(web(a));
      var d=ShadowAlertDialog.getLatestAlertDialog();
      d.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();idle();
      String text=a.getSystemService(android.content.ClipboardManager.class).getPrimaryClip().getItemAt(0).getText().toString();
      assertTrue(text.contains("刷新"));assertTrue(text.contains("1.2.0"));
      assertFalse(text.contains("http"));assertFalse(text.contains("never-copy"));assertFalse(text.contains("offline-test"));
    }
  }
  @Test public void aspectPersistsAndRecalculates() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();startGame(a);WebView v=web(a);
      a.onBackPressed();ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_NEUTRAL).performClick();idle();
      var root=(View)v.getParent();
      root.setPadding(0,0,0,0);
      layout(root,2400,1080);
      assertEquals(1920,v.getLayoutParams().width);assertEquals(1080,v.getLayoutParams().height);
      layout(root,1600,1200);assertEquals(1600,v.getLayoutParams().width);assertEquals(900,v.getLayoutParams().height);
      startGame(a);v=web(a);
      assertEquals(900,v.getLayoutParams().height);
      a.onBackPressed();ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_NEUTRAL).performClick();idle();
      assertEquals(-1,v.getLayoutParams().width);assertEquals(-1,v.getLayoutParams().height);
    }
  }
  @Test public void missingPageTimesOut() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();startGame(a);
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(61));
      assertNull(web(a));assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }
  }
  private void queueResult(MainActivity a,long age) throws Exception {
    Class<?> stage=Class.forName("net.jiangdu.sgs.MainActivity$Stage");
    var m=MainActivity.class.getDeclaredMethod("reset",stage);m.setAccessible(true);m.invoke(a,stage.getDeclaredField("BUSY").get(null));
    Field f=MainActivity.class.getDeclaredField("waitingGrant");f.setAccessible(true);f.set(a,new JSONObject().put("channel_id","320061").put("account","offline-test"));
    f=MainActivity.class.getDeclaredField("grantReceived");f.setAccessible(true);f.setLong(a,android.os.SystemClock.elapsedRealtime()-age);
    m=MainActivity.class.getDeclaredMethod("openWhenVisible");m.setAccessible(true);m.invoke(a);
  }
  @Test public void waitsForForeground() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();c.pause();queueResult(a,2000);assertNull(web(a));
      c.resume();assertNotNull(web(a));
      c.pause();queueResult(a,65000);c.resume();assertNull(web(a));
      assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }
  }
  @Test public void oldClearCallbackCannotResetNewLogin() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();
      Field generation=MainActivity.class.getDeclaredField("generation");generation.setAccessible(true);
      Method clear=MainActivity.class.getDeclaredMethod("clear");clear.setAccessible(true);clear.invoke(a);
      int id=generation.getInt(a);
      a.onBackPressed();
      var warn=ShadowAlertDialog.getLatestAlertDialog();assertTrue(warn.isShowing());warn.dismiss();
      button(a.findViewById(android.R.id.content),"使用 Steam 登录").performClick();
      WebView active=web(a);assertNotNull(active);
      var late=MainActivity.class.getDeclaredMethod("finishClear",int.class,boolean.class);
      late.setAccessible(true);late.invoke(a,id,true);idle();assertSame(active,web(a));
    }
  }
  @Test public void authAndClear() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();View v=a.findViewById(android.R.id.content);
      button(v,"使用 Steam 登录").performClick();
      WebView auth=web(a);assertNotNull(auth);
      assertTrue(Shadows.shadowOf(auth).getLastLoadedUrl().startsWith("https://store.steampowered.com/oauth/login?"));
      assertTrue(auth.getSettings().getJavaScriptEnabled());assertFalse(auth.getSettings().getAllowFileAccess());
      assertTrue((a.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)!=0);
      a.onBackPressed();assertNull(web(a));
      assertTrue((a.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)==0);
      button(v,"清除当前登录").performClick();
      ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
      idle();
      for(int i=0;i<100 && button(v,"使用 Steam 登录")==null;i++){Thread.sleep(10);idle();}
      assertNotNull(button(v,"使用 Steam 登录"));
    }
  }
  @Test public void landscapeAndBack() throws Exception {
    try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
      var a=c.get();
      Method m=MainActivity.class.getDeclaredMethod("game",JSONObject.class);m.setAccessible(true);
      m.invoke(a,new JSONObject().put("channel_id","320061").put("account","offline-test"));
      var w=web(a);assertNotNull(w);assertEquals(SteamFlow.GAME+"320061",Shadows.shadowOf(w).getLastLoadedUrl());
      assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,a.getRequestedOrientation());
      var messages=new java.util.ArrayList<String>();
      var reply=new JavaScriptReplyProxy(){public void postMessage(String s){messages.add(s);} public void postMessage(byte[] b){fail();}};
      var listener=WebTools.listener;
      var status=new WebMessageCompat("ready:320061");
      listener.onPostMessage(w,new WebMessageCompat(new byte[]{1}),Uri.parse(SteamFlow.ORIGIN),true,reply);
      listener.onPostMessage(w,new WebMessageCompat("a".repeat(100)),Uri.parse(SteamFlow.ORIGIN),true,reply);
      listener.onPostMessage(w,status,Uri.parse(SteamFlow.ORIGIN),false,reply);
      listener.onPostMessage(w,status,Uri.parse(SteamFlow.ORIGIN+".example"),true,reply);
      listener.onPostMessage(w,status,Uri.parse(SteamFlow.ORIGIN+":444"),true,reply);
      assertTrue(messages.isEmpty());
      listener.onPostMessage(w,status,Uri.parse(SteamFlow.ORIGIN+"/"),true,reply);
      listener.onPostMessage(w,status,Uri.parse(SteamFlow.ORIGIN),true,reply);
      assertEquals(1,messages.size());
      listener.onPostMessage(w,new WebMessageCompat("font"),Uri.parse(SteamFlow.ORIGIN),true,reply);
      assertNotNull(button(a.findViewById(android.R.id.content),"正在加载字体"));
      listener.onPostMessage(w,new WebMessageCompat("delivered"),Uri.parse(SteamFlow.ORIGIN),true,reply);
      a.onBackPressed(); AlertDialog d=ShadowAlertDialog.getLatestAlertDialog(); assertTrue(d.isShowing());
      d.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      assertNotNull(web(a));
      a.onBackPressed();
      ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
      assertNull(web(a));assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,a.getRequestedOrientation());
    }
  }
  private View button(View v, String text){
    if (v instanceof TextView && ((TextView)v).getText().toString().contains(text)) return v;
    if (v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++){
      View b=button(((ViewGroup)v).getChildAt(i),text);
      if(b!=null) return b;
    }
    return null;
  }
  @Test public void launch() throws Exception {
    try (var controller=Robolectric.buildActivity(MainActivity.class).setup()) {
      MainActivity a=controller.get();
      View content=a.findViewById(android.R.id.content);
      int w=780,h=1540;
      content.measure(View.MeasureSpec.makeMeasureSpec(w,1073741824),View.MeasureSpec.makeMeasureSpec(h,1073741824));
      content.layout(0,0,w,h);
      assertTrue(button(content,"使用 Steam 登录").isClickable());
      Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
      content.draw(new Canvas(bitmap));
      try (var out=new FileOutputStream("validation/home.png")) {bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
      assertTrue(Exchange.read(a.getAssets().open("handoff.js"),65536).contains("platformLoginBack"));
      button(content,"使用说明").performClick();
      AlertDialog help=ShadowAlertDialog.getLatestAlertDialog();assertTrue(help.isShowing()); help.dismiss();
      button(content,"清除当前登录").performClick();
      AlertDialog clear=ShadowAlertDialog.getLatestAlertDialog(); assertTrue(clear.isShowing()); clear.dismiss();
      assertEquals("net.jiangdu.sgs",a.getPackageName());
    }
  }
  @Test public void grant() throws Exception {
    JSONObject data=new JSONObject().put("channel_id",320061).put("timestamp",123).put("account",111).put("token","a").put("sign","b").put("__proto__","ignored");
    JSONObject value=new JSONObject().put("code",0).put("data",data);
    JSONObject result=Exchange.validate(value);
    assertEquals("111",result.getString("account"));assertFalse(result.has("__proto__"));assertEquals("320061",result.getString("channel_id"));
    data.put("channel_id","120061");Exchange.validate(value);
    data.put("channel_id","320023"); assertThrows(Exchange.Refused.class,()->Exchange.validate(value));
    value.put("code",7);assertThrows(Exchange.Refused.class,()->Exchange.validate(value));
    data.put("channel_id","320061").remove("sign"); value.put("code",0); assertThrows(Exception.class,()->Exchange.validate(value));
  }
}
