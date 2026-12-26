/* Android UI and WebView integration for Steam only. Modified from the web
 * workflow documented by softbad123 and @Clarrycy. See assets/NOTICE.txt. */
package net.jiangdu.sgs;

import android.annotation.SuppressLint;
import android.app.*;
import android.content.pm.ActivityInfo;
import android.content.DialogInterface;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import androidx.webkit.ScriptHandler;
import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Collections;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SuppressWarnings("deprecation")
public final class MainActivity extends Activity {
    private static final int PAPER=0xfff8f6ee, INK=0xff143d3c, JADE=0xff115553, MUTED=0xff536864;
    private static final int FILL=-1, WRAP=-2;
    private enum Stage { HOME, ACCOUNTS, AUTH, BUSY, GAME, CLEAN, RETRY }
    private AccountBook book;
    private String sessionId, cleaningId;
    private boolean removing, returnToList;
    private NetworkWatch network;
    private int retries;
    private TextView networkBar;
    private boolean interrupted, socketsDown, autoReconnect, retryPending;
    private long lastNetworkReturn;
    private int countdown;
    private static final int[] DELAYS={2,4,8};
    private Runnable reconnectTimer;
    private Stage stage=Stage.HOME;
    private FrameLayout root;
    private WebView web;
    private SteamFlow attempt;
    private Exchange task;
    private ScriptHandler entryScript;
    private String pending, gameURL;
    private boolean delivered, compact, foreground;
    private boolean gameStarted;
    private JSONObject waitingGrant;
    private long grantReceived;
    private int generation;
    private TextView loading;
    private String progressText;
    private String version;
    private static final long GRANT_WAIT_MS=60000;
    private AlertDialog popup;
    private final Handler ui=new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        try { version=getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch(android.content.pm.PackageManager.NameNotFoundException e) { version="1.2.0"; }
        book=new AccountBook(this);
        Profiles.purge(book);
        sessionId=book.current();
        network=new NetworkWatch(this,this::onNetwork);
        root = new FrameLayout(this);
        root.addOnLayoutChangeListener((v,l,t,r,b,pl,pt,pr,pb)->fit());
        root.setOnApplyWindowInsetsListener((v,i) -> {
            if (Build.VERSION.SDK_INT>=30) {
                int types=WindowInsets.Type.displayCutout() | WindowInsets.Type.ime();
                if (stage!=Stage.GAME) types |= WindowInsets.Type.systemBars();
                Insets b=i.getInsets(types);
                v.setPadding(b.left,b.top,b.right,b.bottom);
            } else if (stage!=Stage.GAME) {
                v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            } else if (Build.VERSION.SDK_INT>=28 && i.getDisplayCutout()!=null) {
                DisplayCutout b=i.getDisplayCutout();
                v.setPadding(b.getSafeInsetLeft(),b.getSafeInsetTop(),b.getSafeInsetRight(),b.getSafeInsetBottom());
            } else v.setPadding(0,0,0,0);
            fit();
            return i;
        });
        setContentView(root);
        home();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private LinearLayout box(int direction) {
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(direction);
        b.setGravity(Gravity.CENTER);
        return b;
    }
    private TextView label(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setText(s); t.setTextColor(color); t.setTextSize(size);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(2),1);
        return t;
    }
    private TextView button(String s, boolean primary, Runnable action) {
        TextView b=label(s,primary ? 17:14,primary ? Color.WHITE:JADE,primary);
        b.setPadding(dp(14),dp(9),dp(14),dp(9)); b.setMinHeight(dp(primary?56:48));
        b.setFocusable(true);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);
                info.setClassName(Button.class.getName());
            }
        });
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(primary ? JADE:Color.TRANSPARENT);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(primary?0x44ffffff:0x14115553),bg,null));
        b.setOnClickListener(v -> action.run());
        return b;
    }
    private void space(LinearLayout b,int min,float weight) {
        b.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(min),weight));
    }

    private void bars() {
        boolean game=stage==Stage.GAME, dark=game || stage==Stage.AUTH;
        Window w=getWindow();
        if(stage==Stage.AUTH || stage==Stage.BUSY) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        int flags=dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        if(game) flags|=View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        w.getDecorView().setSystemUiVisibility(flags);
        w.setStatusBarColor(dark?INK:PAPER); w.setNavigationBarColor(dark?INK:PAPER);
        if(game) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root.setBackgroundColor(game ? Color.BLACK : dark ? INK : PAPER);
        root.requestApplyInsets();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && root!=null && stage==Stage.GAME) bars();
    }

    private void release() {
        generation++;
        networkBar=null;interrupted=false;socketsDown=false;autoReconnect=false;
        reconnectTimer=null;retryPending=false;lastNetworkReturn=0;
        if (popup!=null) {popup.dismiss();popup=null;}
        ui.removeCallbacksAndMessages(null);
        if(task!=null){task.cancel();task=null;}
        attempt=null;
        pending=null; gameURL=null; delivered=false; gameStarted=false;
        waitingGrant=null; loading=null; progressText=null;
        if (entryScript!=null) { try { entryScript.remove(); } catch(RuntimeException ignored){} entryScript=null; }
        WebView old=web; web=null;
        root.removeAllViews();
        if(old!=null) {
            if(old.getParent() instanceof ViewGroup) ((ViewGroup)old.getParent()).removeView(old);
            old.destroy();
        }
    }
    private void reset(Stage next) {
        release();
        stage=next;
        bars();
        setRequestedOrientation(stage==Stage.GAME ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE :
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }
    private void home() {
        reset(Stage.HOME);
        sessionId=book.current();retries=0;
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true); scroll.setVerticalScrollBarEnabled(false);
        LinearLayout column=box(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        scroll.addView(column,new ScrollView.LayoutParams(FILL,WRAP));
        root.addView(scroll,new FrameLayout.LayoutParams(Math.min(dp(500),getResources().getDisplayMetrics().widthPixels),FILL,Gravity.CENTER));
        LinearLayout head=box(LinearLayout.HORIZONTAL);
        head.setPadding(dp(24),dp(16),dp(10),0);
        ImageView icon=new ImageView(this); icon.setImageResource(R.drawable.mark);
        head.addView(icon,dp(34),dp(34));
        TextView name=label("江渡",19,INK,true); name.setLetterSpacing(.09f);
        name.setPadding(dp(10),0,0,0);head.addView(name);
        head.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        head.addView(button("使用说明",false,this::help));
        column.addView(head,FILL,WRAP);
        space(column,4,1);
        column.addView(new RiverView(this),FILL,WRAP);
        space(column,0,.28f);
        TextView title=label("三国杀十周年",31,INK,true);
        title.setLetterSpacing(.07f);
        column.addView(title);
        space(column,7,0);
        column.addView(label("一将成名  ·  Steam 渠道网页版",15,MUTED,false));
        space(column,16,.5f);
        LinearLayout chosen=box(LinearLayout.HORIZONTAL);
        chosen.setPadding(dp(14),0,dp(4),0);
        chosen.setBackground(panel(0xffe8eee6));
        TextView active=label(book.name(sessionId),15,INK,true);
        active.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        active.setSingleLine(true);active.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chosen.addView(active,new LinearLayout.LayoutParams(0,WRAP,1));
        chosen.addView(button("切换账号  ›",false,this::accounts));
        chosen.setOnClickListener(v->accounts());
        column.addView(chosen,insetParams());
        space(column,10,0);
        column.addView(button(book.bound(sessionId)?"快捷登录    →":"使用 Steam 登录    →",true,this::login),insetParams());
        space(column,12,0);
        column.addView(label(book.bound(sessionId)?"优先使用已有会话，过期后需重新授权":"在 Steam 官方页面授权，进入游戏后自动横屏",13,MUTED,false));
        space(column,10,1);
        LinearLayout actions=box(LinearLayout.HORIZONTAL);
        actions.addView(button("添加账号",false,()->editAccount(null)));
        actions.addView(label("·",14,MUTED,false));
        actions.addView(button("清除当前登录",false,this::confirmClear));
        column.addView(actions);
        column.addView(label("第三方登录工具   ·   v"+version,12,MUTED,false));
        space(column,14,0);
    }
    private LinearLayout.LayoutParams insetParams() {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(FILL,WRAP);
        lp.setMargins(dp(28),0,dp(28),0);
        return lp;
    }
    private GradientDrawable panel(int color) {
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));return d;
    }
    private void accounts() {
        reset(Stage.ACCOUNTS);
        LinearLayout page=box(LinearLayout.VERTICAL);
        root.addView(page,new FrameLayout.LayoutParams(Math.min(dp(520),getResources().getDisplayMetrics().widthPixels),FILL,Gravity.CENTER));
        LinearLayout head=box(LinearLayout.HORIZONTAL);head.setPadding(dp(6),dp(10),dp(6),dp(8));
        head.addView(button("‹ 首页",false,this::home));
        head.addView(label("账号管理",19,INK,true),new LinearLayout.LayoutParams(0,WRAP,1));
        head.addView(button("＋ 添加",false,()->editAccount(null)));
        page.addView(head,FILL,WRAP);
        ScrollView list=new ScrollView(this);
        page.addView(list,new LinearLayout.LayoutParams(FILL,0,1));
        LinearLayout rows=box(LinearLayout.VERTICAL);
        rows.setPadding(dp(20),dp(5),dp(20),dp(24));
        list.addView(rows,FILL,WRAP);
        boolean multi=Profiles.supported();
        TextView hint=label(multi?"每个账号独立保留网页登录状态。选择「快捷登录」后，Steam 可能要求再次确认。":"当前浏览器内核只支持默认账号。请更新系统 WebView 并重启应用后再使用其他账号。",14,MUTED,false);
        hint.setGravity(Gravity.START);hint.setPadding(dp(4),dp(4),dp(4),dp(8));
        rows.addView(hint,FILL,WRAP);
        for(String id:book.ids()){
            boolean current=book.current().equals(id),bound=book.bound(id);
            space(rows,10,0);
            LinearLayout card=box(LinearLayout.VERTICAL);
            card.setBackground(panel(current?0xffdfece3:0xffffffff));
            card.setPadding(dp(16),dp(14),dp(8),dp(4));
            LinearLayout upper=box(LinearLayout.HORIZONTAL);
            TextView title=label(book.name(id),18,INK,true);
            title.setGravity(Gravity.START);
            upper.addView(title,new LinearLayout.LayoutParams(0,WRAP,1));
            if(current){TextView tag=label("当前",12,JADE,true);tag.setPadding(dp(12),0,dp(10),0);upper.addView(tag);}
            card.addView(upper,FILL,WRAP);
            TextView sub=label(bound?"已关联游戏账号":"尚未关联游戏账号",13,MUTED,false);
            sub.setGravity(Gravity.START);sub.setPadding(0,dp(3),0,0);
            card.addView(sub,FILL,WRAP);
            LinearLayout actions=box(LinearLayout.HORIZONTAL);
            actions.addView(button("管理",false,()->manage(id)));
            actions.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
            if(!current)actions.addView(button("选用",false,()->{if(available(id)){book.select(id);home();}}));
            TextView go=button(bound?"快捷登录":"登录",false,()->{
                if(available(id)){book.select(id);login();}
            });
            go.setTypeface(Typeface.DEFAULT_BOLD); actions.addView(go);
            card.addView(actions,FILL,WRAP);
            rows.addView(card,FILL,WRAP);
        }
    }
    private boolean available(String id) {
        if(AccountBook.DEFAULT.equals(id) || Profiles.supported())return true;
        show(new AlertDialog.Builder(this).setTitle("此设备暂不支持独立账号")
            .setMessage("请更新 Android System WebView 或 Chrome 并重启江渡。默认账号仍可使用，其他账号不会共用它的登录数据。")
            .setPositiveButton("知道了",null));
        return false;
    }
    private void manage(String id) {
        String[] choices=AccountBook.DEFAULT.equals(id)?new String[]{"修改备注","清除登录数据"}:
            new String[]{"修改备注","清除登录数据","移除账号"};
        show(new AlertDialog.Builder(this).setTitle(book.name(id)).setItems(choices,(d,i)->{
            if(i==0) editAccount(id);
            else if(available(id)) confirmClear(id,i==2);
        }).setNegativeButton("取消",null));
    }
    private void editAccount(String id) {
        boolean add=id==null;
        if(add && !available(""))return;
        LinearLayout body=box(LinearLayout.VERTICAL);body.setPadding(dp(22),dp(10),dp(22),0);
        TextView hint=label("只填方便辨认的备注，不要填写密码或验证码。",14,MUTED,false);
        hint.setGravity(Gravity.START);body.addView(hint,FILL,WRAP);
        EditText field=new EditText(this);
        field.setHint("账号备注，最多 16 个字符");field.setSingleLine(true);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        if(!add){field.setText(book.name(id));field.selectAll();}
        body.addView(field,FILL,WRAP);
        show(new AlertDialog.Builder(this).setTitle(add?"添加 Steam 账号":"修改账号备注").setView(body)
            .setNegativeButton("取消",null).setPositiveButton(add?"添加并登录":"保存",null));
        AlertDialog dialog=popup;
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                String name=field.getText().toString();
                if(add){book.add(name);dialog.dismiss();login();}
                else{book.rename(id,name);dialog.dismiss();accounts();}
            } catch(IllegalArgumentException e){field.setError(e.getMessage());}
        });
        field.requestFocus();
    }

    private void show(AlertDialog.Builder b) {
        if (isDestroyed() || isFinishing()) return;
        if(popup!=null && popup.isShowing()) popup.dismiss();
        popup=b.create(); popup.show();
    }
    private void help() {
        show(new AlertDialog.Builder(this).setTitle("使用江渡")
            .setMessage("1. 点击「添加账号」填写备注，再到 Steam 官方页面登录。可切换到 Steam 确认令牌。首次登录成功后，该备注将关联这个游戏账号。\n\n2. 在「切换账号」中快捷登录、修改备注或清除指定账号。浏览器分开保留各账号的网页会话，Steam 仍可能要求验证。江渡不另存密码或授权令牌。\n\n3. 断网后尽量保留当前页面。若游戏连接未恢复，可从系统返回菜单选择「重新连接」。能否回到原对局由游戏服务器决定。\n\n本工具与游卡和 Valve 无隶属关系。")
            .setPositiveButton("知道了",null).setNeutralButton("开源许可",(d,i)->licenses()));
    }
    private String asset(String path) throws IOException {return Exchange.read(getAssets().open(path),65536);}
    private void licenses() {
        try {
            show(new AlertDialog.Builder(this).setTitle("来源与许可")
                .setMessage(asset("NOTICE.txt")+"\n"+asset("LICENSE-MIT.txt")+"\n"+asset("LICENSE-Apache-2.0.txt"))
                .setPositiveButton("关闭",null));
        } catch(IOException e){fail("许可文件读取失败。");}
    }
    private void confirmClear() {
        if(available(book.current()))confirmClear(book.current(),false);
    }
    private void confirmClear(String id,boolean remove) {
        show(new AlertDialog.Builder(this).setTitle(remove?"移除「"+book.name(id)+"」？":"清除「"+book.name(id)+"」的登录？")
            .setMessage("仅清除此账号的登录 Cookie、网站存储和本机关联。"+(remove?"同时移除本机备注。":"下次可以重新绑定。")+"其他账号和 Steam 客户端不受影响。")
            .setNegativeButton("取消",null).setPositiveButton(remove?"移除":"清除",(d,i)->clear(id,remove,stage==Stage.ACCOUNTS)));
    }
    private void clear(){clear(book.current(),false,false);}
    private void clear(String target,boolean remove,boolean fromList) {
        cleaningId=target;removing=remove;returnToList=fromList;
        reset(Stage.CLEAN);
        int id=generation;
        root.addView(label("正在清除登录数据…",16,INK,true));
        ui.postDelayed(()->{if(stage==Stage.CLEAN && id==generation)clearFailed();},15000);
        try {
            CookieManager cm=Profiles.clearSites(target);
            if(cm==null){finishClear(id,true);return;}
            cm.removeAllCookies(x -> {
                if(id!=generation || stage!=Stage.CLEAN) return;
                flushCookies(cm,id);
            });
        } catch(RuntimeException | LinkageError e) {clearFailed();}
    }
    private void flushCookies(CookieManager cm,int id) {
        new Thread(()->{
            try {
                cm.flush();
                boolean cleared=!cm.hasCookies();
                ui.post(()->finishClear(id,cleared));
            } catch(RuntimeException | LinkageError e) {ui.post(()->finishClear(id,false));}
        },"Jiangdu-clear").start();
    }
    private void finishClear(int id,boolean ok) {
        if(isDestroyed() || stage!=Stage.CLEAN || id!=generation) return;
        if(!ok){clearFailed();return;}
        if(removing) {
            book.remove(cleaningId);
            Profiles.purge(book);
        } else book.forget(cleaningId);
        if(returnToList)accounts();else home();
        Toast.makeText(this,removing?"已移除本机账号":"已清除此账号的登录数据",Toast.LENGTH_SHORT).show();
    }
    private void clearFailed() {
        if(returnToList)accounts();else home();
        show(new AlertDialog.Builder(this).setTitle("未能确认清除结果")
            .setMessage("原账号可能仍在登录。请重新清除该账号的登录数据，其他账号不受影响。")
            .setNegativeButton("返回",null).setPositiveButton("重试清除",(d,i)->clear(cleaningId,removing,returnToList)));
    }

    // Only fixed stage descriptions, public error numbers and versions. No
    // web content, exception text, account identifiers or request URLs.
    private String diagnostic(String msg) {
        String kernel="未识别";
        try {
            android.content.pm.PackageInfo provider=WebView.getCurrentWebViewPackage();
            if(provider!=null && provider.versionName!=null && provider.versionName.matches("[0-9.]{1,40}"))
                kernel=provider.versionName;
        } catch(RuntimeException | LinkageError ignored){}
        String phase=stage==Stage.AUTH?"Steam 授权":stage==Stage.BUSY?"游卡登录":
            stage==Stage.GAME?(delivered?"游戏运行":progressText==null?"打开游戏页":progressText):"启动检查";
        return "江渡 "+version+" / Android API "+Build.VERSION.SDK_INT+" / WebView "+kernel+"\n"+phase+"\n"+msg;
    }
    private void copyDiagnostic(String message) {
        try {
            android.content.ClipboardManager cb=getSystemService(android.content.ClipboardManager.class);
            cb.setPrimaryClip(android.content.ClipData.newPlainText("江渡诊断",message));
            Toast.makeText(this,"已复制版本、阶段和错误提示",Toast.LENGTH_SHORT).show();
        } catch(RuntimeException e) {Toast.makeText(this,"复制失败",Toast.LENGTH_SHORT).show();}
    }
    private void fail(String msg) {
        if (isDestroyed() || isFinishing()) return;
        String details=diagnostic(msg);
        home();
        show(new AlertDialog.Builder(this).setTitle("未能进入游戏").setMessage(msg)
            .setNeutralButton("复制诊断",(d,i)->copyDiagnostic(details))
            .setNegativeButton("返回首页",null).setPositiveButton("重新登录",(d,i)->login()));
    }
    private void later(WebView target, String msg) {
        ui.post(()->{if (target==web) fail(msg);});
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView create(boolean game) {
        WebView v=web=new WebView(this);
        CookieManager cookies=Profiles.attach(v,sessionId);
        v.setBackgroundColor(game?Color.BLACK:0xff192532);
        v.setSaveEnabled(false);
        v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings s=v.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false); s.setSupportMultipleWindows(false);
        s.setSupportZoom(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
        s.setTextZoom(100);
        cookies.setAcceptThirdPartyCookies(v,false);
        if(game) {
            Matcher version=Pattern.compile("Chrome/[0-9.]+").matcher(s.getUserAgentString());
            String chrome=version.find()?version.group():"Chrome/120.0.0.0";
            s.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "+chrome+" Safari/537.36");
            s.setMediaPlaybackRequiresUserGesture(false);
            v.setOverScrollMode(View.OVER_SCROLL_NEVER);
        } else s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        v.setWebViewClient(new Client());
        return v;
    }

    private void cancelTimer(){
        if(reconnectTimer!=null)ui.removeCallbacks(reconnectTimer);
        reconnectTimer=null;
    }
    private void banner(String text,Runnable click) {
        if(networkBar==null) {
            networkBar=label("",13,Color.WHITE,true);
            networkBar.setBackground(panel(0xf01b4546));
            networkBar.setPadding(dp(16),dp(10),dp(16),dp(10));
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            lp.setMargins(dp(8),0,dp(8),dp(10));root.addView(networkBar,lp);
        }
        networkBar.setText(text);
        networkBar.setVisibility(View.VISIBLE);
        networkBar.setOnClickListener(click==null?null:v->click.run());
        networkBar.setClickable(click!=null);
    }
    private void hideBanner(){if(networkBar!=null)networkBar.setVisibility(View.GONE);}

    // Start a fresh OAuth attempt for the same slot. Never reload the game
    // with a consumed response or re-submit an uncertain POST.
    private void retryTransport() {
        if(!book.current().equals(sessionId)){home();return;}
        if(retries>=DELAYS.length){fail("连续三次重连未成功，请检查网络后手动登录。");return;}
        reset(Stage.RETRY);
        LinearLayout b=box(LinearLayout.VERTICAL);root.addView(b,FILL,FILL);
        b.addView(label(book.name(sessionId),18,INK,true));space(b,14,0);
        loading=label("",15,MUTED,false);b.addView(loading);space(b,22,0);
        b.addView(button("立即重试",true,()->{retries++;startLogin();}),insetParams());
        b.addView(button("取消",false,this::home));
        scheduleRetry();
    }
    private void scheduleRetry(){
        if(stage!=Stage.RETRY)return;
        cancelTimer();
        if(!network.online() || !foreground){
            loading.setText("等待网络恢复，回到应用后自动重试");return;
        }
        int id=generation;
        countdown=DELAYS[retries];
        reconnectTimer=new Runnable(){
            public void run(){
                if(reconnectTimer!=this || generation!=id || stage!=Stage.RETRY)return;
                if(!network.online() || !foreground){scheduleRetry();return;}
                if(countdown<=0){retries++;startLogin();return;}
                loading.setText("连接中断，"+countdown+" 秒后重试  ·  "+(retries+1)+"/3");
                countdown--;
                ui.postDelayed(this,1000);
            }
        };
        reconnectTimer.run();
    }
    private void retryLater(WebView source){
        if(source!=web || retryPending)return;
        retryPending=true;
        ui.post(()->{
            if(source==web && !(stage==Stage.AUTH && attempt==null)) retryTransport();
        });
    }
    private void onNetwork(boolean online){
        if(stage==Stage.RETRY){scheduleRetry();return;}
        if((stage!=Stage.GAME && stage!=Stage.AUTH) || web==null)return;
        if(!online){
            interrupted=true;
            cancelTimer();
            banner("网络已断开，正在等待恢复…",null);
            web.setNetworkAvailable(false);
        }else if(interrupted){
            interrupted=false;lastNetworkReturn=SystemClock.elapsedRealtime();
            web.setNetworkAvailable(true);
            if(stage==Stage.GAME && delivered) {
                if(socketsDown) reconnectCountdown();
                else recoveryTip("网络已恢复，若仍掉线可点此重连");
            } else hideBanner();
        }
    }
    private void recoveryTip(String msg) {
        cancelTimer();
        banner(msg,this::confirmReconnect);
        reconnectTimer=this::hideBanner;
        ui.postDelayed(reconnectTimer,12000);
    }
    // The game gets the first opportunity to resume a match. A system
    // network change alone must never close an otherwise healthy page.
    private void socketEvent(String status) {
        if("socket-up".equals(status)){
            socketsDown=false;autoReconnect=false;
            cancelTimer();
            if(network.online())hideBanner();
        }else if("socket-down".equals(status) && !socketsDown){
            socketsDown=true;
            if(!network.online() || interrupted) return;
            if(lastNetworkReturn!=0 && SystemClock.elapsedRealtime()-lastNetworkReturn<=15000)
                reconnectCountdown();
            else recoveryTip("游戏连接中断，若未恢复可点此重连");
        }
    }
    private void reconnectCountdown() {
        cancelTimer();
        autoReconnect=true;
        if(!foreground || !network.online() || !socketsDown)return;
        int id=generation;countdown=15;
        reconnectTimer=new Runnable() {
            public void run() {
                if(generation!=id || reconnectTimer!=this || !autoReconnect ||
                    stage!=Stage.GAME || !delivered || !socketsDown || !network.online() || !foreground)return;
                if(countdown==0){
                    if(popup!=null && popup.isShowing()){autoReconnect=false;hideBanner();return;}
                    if(retries>=DELAYS.length){autoReconnect=false;recoveryTip("多次重连失败，点此手动登录");return;}
                    retries++;startLogin();return;
                }
                banner("等待游戏恢复 · "+countdown+" 秒后重新登录  |  取消",()->{
                    autoReconnect=false;cancelTimer();hideBanner();
                });
                countdown--;ui.postDelayed(this,1000);
            }
        };
        reconnectTimer.run();
    }
    private void confirmReconnect(){
        autoReconnect=false;cancelTimer();hideBanner();
        show(new AlertDialog.Builder(this).setTitle("重新连接「"+book.name(sessionId)+"」？")
            .setMessage("将关闭当前游戏页，用这个账号重新登录。能否回到原对局由游戏服务器决定。")
            .setNegativeButton("保留页面",null).setPositiveButton("重新连接",(d,i)->{
                retries=0;
                if(network.online())startLogin();else retryTransport();
            }));
    }
    private void login() {
        sessionId=book.current();
        retries=0;
        if(!available(sessionId))return;
        if(!network.online())retryTransport();else startLogin();
    }
    private void startLogin() {
        if(!book.current().equals(sessionId)){home();return;}
        if(!AccountBook.DEFAULT.equals(sessionId) && !Profiles.supported()){
            home();available(sessionId);return;
        }
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) ||
                    !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                fail("请先更新 Android System WebView 或 Chrome。当前浏览器内核不支持游戏登录。");
                return;
            }
            reset(Stage.AUTH);
            WebView v=create(false);
            LinearLayout page=box(LinearLayout.VERTICAL);
            root.addView(page,FILL,FILL);
            LinearLayout bar=box(LinearLayout.HORIZONTAL);
            bar.setPadding(dp(4),dp(2),dp(12),dp(2));
            TextView cancel=button("取消",false,this::home); cancel.setTextColor(Color.WHITE);
            bar.addView(cancel);
            TextView host=label("store.steampowered.com",14,Color.WHITE,true);
            host.setSingleLine(true);
            bar.addView(host,new LinearLayout.LayoutParams(0,WRAP,1));
            TextView refresh=button("重试",false,this::login);refresh.setTextColor(Color.WHITE);
            bar.addView(refresh);
            page.addView(bar,FILL,WRAP);
            TextView owner=label(book.name(sessionId),13,0xffc9e3d7,false);
            owner.setPadding(dp(8),0,dp(8),dp(6));
            page.addView(owner,FILL,WRAP);
            ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            page.addView(progress,FILL,dp(3));
            page.addView(v,new LinearLayout.LayoutParams(FILL,0,1));
            v.setWebChromeClient(new WebChromeClient(){
                @Override public void onProgressChanged(WebView view,int p) {
                    if (view!=web) return;
                    progress.setProgress(p);
                    progress.setVisibility(p==100?View.INVISIBLE:View.VISIBLE);
                    if(SteamFlow.steam(view.getUrl()))host.setText(Uri.parse(view.getUrl()).getHost());
                }
            });
            attempt=new SteamFlow(SystemClock.elapsedRealtime());
            v.loadUrl(attempt.url());
            ui.postDelayed(()->{if(web==v)fail("本次授权已超时，请重新登录。");},720000);
        } catch(RuntimeException | LinkageError e){ fail("无法启动内置浏览器。请启用或更新 Android System WebView 或 Chrome，再重新打开江渡。"); }
    }

    private final class Client extends WebViewClient {
        private boolean route(WebView view,String url) {
            if(view!=web) return true;
            if(stage==Stage.AUTH && SteamFlow.callback(url)) {
                SteamFlow a=attempt;
                attempt=null;
                if(a!=null) {
                    try {
                        String token=a.consume(url,SystemClock.elapsedRealtime());
                        ui.post(()->{if(view==web && stage==Stage.AUTH) exchange(token);});
                    } catch(Exception e){later(view,"Steam 授权已取消、过期或返回信息不完整，请重新授权。");}
                }
                return true;
            }
            if(stage==Stage.AUTH && SteamFlow.steam(url)) return false;
            if(stage==Stage.GAME && gameURL.equals(url)) return false;
            if(stage==Stage.GAME && url.startsWith(SteamFlow.ORIGIN+"/login/"))
                later(view,"游戏返回了登录页。可能是登录已失效或网页版本有变化，请重新登录。");
            else if(stage==Stage.AUTH && attempt!=null)
                later(view,"登录页面尝试跳转到未支持的地址，已停止访问。请从 Steam 商店登录页重新开始。");
            else if(stage==Stage.GAME)
                Toast.makeText(MainActivity.this,"游戏外链接未打开",Toast.LENGTH_SHORT).show();
            return true;
        }
        @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req) {
            return req.isForMainFrame() && route(v,req.getUrl().toString());
        }
        @Override public void onPageStarted(WebView v,String url,Bitmap icon) {
            if (v!=web) return;
            if (route(v,url)) {v.stopLoading();return;}
            if(stage==Stage.GAME) {
                if(gameStarted) {
                    v.stopLoading();
                    later(v,"游戏页面已刷新，本次登录结果不能重复使用。请重新授权。");
                    return;
                }
                gameStarted=true;
            }
        }
        @Override public void onPageFinished(WebView v,String url) {
            if (v==web && stage==Stage.AUTH && SteamFlow.callback(url)) route(v,url);
        }
        @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError err) {
            if(req.isForMainFrame() && v==web && !(stage==Stage.AUTH && attempt==null)) {
                int code=err.getErrorCode();
                if("GET".equals(req.getMethod()) && (code==ERROR_CONNECT || code==ERROR_TIMEOUT ||
                        code==ERROR_HOST_LOOKUP || code==ERROR_IO)){
                    retryLater(v);return;
                }
                String tip=code==ERROR_FAILED_SSL_HANDSHAKE?"无法建立安全连接，请检查系统时间或更换网络。":
                    code==ERROR_HOST_LOOKUP?"无法找到服务器，请检查网络。":
                    code==ERROR_TIMEOUT?"连接超时，请稍后重试。":"请检查网络后重试。";
                later(v, (stage==Stage.AUTH?"Steam 登录页":"三国杀游戏页")+"加载失败（"+code+"）。"+tip);
            }
        }
        @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,WebResourceResponse res) {
            if(req.isForMainFrame() && v==web && !(stage==Stage.AUTH && attempt==null)){
                int code=res.getStatusCode();
                if("GET".equals(req.getMethod()) && (code==502 || code==503 || code==504))
                    retryLater(v);
                else later(v,"页面暂时不可用（HTTP "+code+"），请稍后再试。");
            }
        }
        @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d) {
            if(v==web) later(v,"浏览器进程已退出。请释放手机内存或更新 Android System WebView。");
            return true;
        }
    }

    private void exchange(String token) {
        reset(Stage.BUSY);
        LinearLayout b=box(LinearLayout.VERTICAL);root.addView(b,FILL,FILL);
        b.addView(new ProgressBar(this),dp(36),dp(36));space(b,16,0);
        b.addView(label("正在连接三国杀…",17,INK,true));space(b,20,0);
        b.addView(button("取消",false,this::home));
        Exchange request=task=new Exchange();
        ui.postDelayed(()->{if(task==request)retryTransport();},50000);
        new Thread(()->{
            try {
                JSONObject grant=request.run(token);
                long received=SystemClock.elapsedRealtime();
                ui.post(()->{if(task==request && !isDestroyed()){
                    task=null;
                    waitingGrant=grant;
                    grantReceived=received;
                    openWhenVisible();
                }});
            } catch(Exception e) {
                String msg=e instanceof Exchange.Refused?e.getMessage():e instanceof IOException?
                    "无法连接游卡登录服务，请检查网络连接。":"游戏登录返回的信息不完整，请检查网页版是否有更新。";
                boolean temporary=e instanceof java.net.SocketTimeoutException || e instanceof java.net.SocketException ||
                    e instanceof java.net.UnknownHostException || e instanceof Exchange.Temporary;
                ui.post(()->{if(task==request && !isDestroyed()){
                    if(temporary)retryTransport();else fail(msg);
                }});
            }
        },"Steam-game-exchange").start();
    }

    private void openWhenVisible() {
        if(stage!=Stage.BUSY || waitingGrant==null) return;
        if(!foreground) {
            int id=generation;
            ui.postDelayed(()->{
                if(id==generation && stage==Stage.BUSY && waitingGrant!=null) {
                    waitingGrant=null;
                    grantReceived=-1;
                }
            },GRANT_WAIT_MS);
            return;
        }
        JSONObject result=waitingGrant;
        waitingGrant=null;
        if(SystemClock.elapsedRealtime()-grantReceived>=GRANT_WAIT_MS) {
            fail("应用在后台停留过久，请重新授权。");
        } else game(result);
    }

    private void progress(String text) {
        if(loading!=null && !delivered && !text.equals(progressText)) {
            progressText=text;
            loading.setText(text+"…");
        }
    }

    private void game(JSONObject grant) {
        if(!book.current().equals(sessionId)){home();return;}
        try {
            book.bind(sessionId,grant.getString("account"));
        } catch(Exception invalid) {
            home();
            show(new AlertDialog.Builder(this).setTitle("账号与备注不匹配")
                .setMessage("本次返回的游戏账号与本机记录不一致，已停止登录。请选择对应的账号，或清除当前登录数据后重新绑定。")
                .setNegativeButton("切换账号",(d,i)->accounts()).setPositiveButton("清除当前登录",(d,i)->confirmClear()));
            return;
        }
        reset(Stage.GAME);
        try {
            WebView v=create(true);
            root.addView(v,new FrameLayout.LayoutParams(FILL,FILL,Gravity.CENTER));
            compact=getSharedPreferences("display",MODE_PRIVATE).getBoolean("fit16x9",false);
            fit();
            loading=label("",14,Color.WHITE,false);
            progress("正在打开游戏页");
            loading.setBackgroundColor(0xe6143d3c);
            loading.setPadding(dp(16),dp(9),dp(16),dp(9));
            root.addView(loading,new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
            String channel=grant.getString("channel_id");
            gameURL=SteamFlow.GAME+channel;
            pending=grant.toString();
            Set<String> origin=Collections.singleton(SteamFlow.ORIGIN);
            WebViewCompat.addWebMessageListener(v,"Jiangdu",origin,(view,message,source,main,reply)->{
                if(!main || view!=web || stage!=Stage.GAME || source==null ||
                        !"https".equals(source.getScheme()) || !"web.sanguosha.com".equals(source.getHost()) ||
                        source.getUserInfo()!=null || (source.getPort()!=-1 && source.getPort()!=443)) return;
                if(message==null || message.getType()!=WebMessageCompat.TYPE_STRING) return;
                String status=message.getData();
                if(status==null || status.length()>32) return;
                if(delivered){socketEvent(status);return;}
                if(("ready:"+channel).equals(status) && pending!=null) {
                    String data=pending;
                    pending=null;
                    progress("正在初始化游戏");
                    try {
                        reply.postMessage(data);
                        if (entryScript!=null){entryScript.remove();entryScript=null;}
                    } catch(RuntimeException e){later(view,"游戏页未能接收登录结果。");}
                } else if("failed".equals(status)) {
                    later(view,"游戏未接受登录结果，请重新授权。若反复出现，请复制诊断信息。");
                } else if("timeout".equals(status)) {
                    later(view,progressText+"超时，请检查网络后重试。");
                } else if("replaced".equals(status)) {
                    later(view,"游戏在登录期间重新初始化，请重新授权。");
                } else if(pending!=null) return;
                else if("engine".equals(status)) progress("正在初始化游戏");
                else if("resources".equals(status)) progress("正在加载游戏资源");
                else if("font".equals(status)) progress("正在加载字体");
                else if("entering".equals(status)) progress("正在进入游戏");
                else if("delivered".equals(status)) {
                    delivered=true;
                    ui.postDelayed(()->{if(view==web && !socketsDown && network.online())retries=0;},60000);
                    loading.setVisibility(View.GONE);
                    Toast.makeText(this,"按系统返回键可调整画面或退出",Toast.LENGTH_SHORT).show();
                }
            });
            entryScript=WebViewCompat.addDocumentStartJavaScript(v,asset("handoff.js"),origin);
            v.setWebChromeClient(new WebChromeClient());
            v.loadUrl(gameURL);
            ui.postDelayed(()->{if (v==web && pending!=null){
                if(!network.online() || lastNetworkReturn>0)retryTransport();
                else fail("游戏页未响应，请确认网络畅通并更新 Android System WebView。");
            }},60000);
            ui.postDelayed(()->{if (v==web && !delivered){
                if(!network.online() || lastNetworkReturn>0)retryTransport();
                else fail(progressText+"超时，请在网络稳定时重试。");
            }},300000);
        } catch(Exception | LinkageError e){fail("未能初始化游戏页面，请检查 Android System WebView 版本。");}
    }
    private void fit() {
        if(stage!=Stage.GAME || web==null)return;
        int w=root.getWidth()-root.getPaddingLeft()-root.getPaddingRight();
        int h=root.getHeight()-root.getPaddingTop()-root.getPaddingBottom();
        if (w<=0 || h<=0) return;
        int width=compact?Math.min(w,h*16/9):FILL;
        int height=compact?Math.min(h,w*9/16):FILL;
        ViewGroup.LayoutParams old=web.getLayoutParams();
        if(old!=null && (old.width!=width || old.height!=height))
            web.setLayoutParams(new FrameLayout.LayoutParams(width,height,Gravity.CENTER));
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if(stage==Stage.GAME && web!=null) web.post(this::fit);
        if((stage==Stage.HOME || stage==Stage.ACCOUNTS) && root.getChildCount()>0) {
            View scroll=root.getChildAt(0);
            scroll.setLayoutParams(new FrameLayout.LayoutParams(Math.min(dp(500),getResources().getDisplayMetrics().widthPixels),FILL,Gravity.CENTER));
        }
    }
    @Override public void onBackPressed() {
        if (stage==Stage.GAME) {
            LinearLayout options=box(LinearLayout.VERTICAL);
            options.setPadding(dp(18),dp(12),dp(18),0);
            options.addView(button("重新连接",false,this::confirmReconnect),FILL,WRAP);
            options.addView(label("返回首页会关闭游戏，画面比例会保留。",13,MUTED,false));
            show(new AlertDialog.Builder(this).setTitle("游戏选项 · "+book.name(sessionId))
                .setView(options)
                .setNegativeButton("继续游戏",null)
                .setNeutralButton(compact?"铺满屏幕":"切换 16∶9",(d,i)->{
                    compact=!compact;
                    getSharedPreferences("display",MODE_PRIVATE).edit().putBoolean("fit16x9",compact).apply();
                    fit();
                })
                .setPositiveButton("返回首页",(d,i)->home()));
        } else if(stage==Stage.HOME) finish();
        else if(stage==Stage.CLEAN) clearFailed();
        else home();
    }
    @Override protected void onPause(){
        foreground=false;
        if(stage==Stage.RETRY || autoReconnect)cancelTimer();
        if(web!=null)web.onPause();
        super.onPause();
    }
    @Override protected void onStart(){super.onStart();network.start();}
    @Override protected void onStop(){network.stop();super.onStop();}
    @Override protected void onResume(){
        super.onResume();foreground=true;
        if(web!=null)web.onResume();
        if(stage==Stage.RETRY)scheduleRetry();
        if(stage==Stage.GAME && autoReconnect && network.online() && socketsDown)reconnectCountdown();
        if(stage==Stage.BUSY && task==null && waitingGrant==null && grantReceived==-1)
            fail("应用在后台停留过久，请重新授权。");
        else openWhenVisible();
    }
    @Override protected void onDestroy(){
        if(network!=null)network.stop();
        if (root!=null) release();
        super.onDestroy();
    }
}
