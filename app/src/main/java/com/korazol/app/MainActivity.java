package com.korazol.app;

import android.app.Activity;
import android.app.Dialog;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.*;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import androidx.webkit.JavaScriptReplyProxy;
import org.json.JSONObject;
import java.util.Collections;

public class MainActivity extends Activity {
    private static final String HOME = "https://fwadh486-lab.github.io/kora-.zool/";
    private static final int BACKGROUND = Color.rgb(6,17,38);
    private static final int ACCENT = Color.rgb(176,150,255);
    private WebView webView;
    private ProgressBar progress;
    private LinearLayout errorPanel;
    private boolean pageFailed;
    private boolean returningToHome;
    private boolean readingExitLanguage;
    private Dialog exitDialog;
    private LaunchIntroView launchIntro;
    private android.window.OnBackInvokedCallback systemBackCallback;
    private String retryUrl = HOME;
    private Runnable permissionGranted;
    private Runnable permissionDenied;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        NativePush.createChannel(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACKGROUND);
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
                return insets;
            });
        }
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(12),0,dp(8),0);
        ImageView logo = new ImageView(this);
        logo.setImageResource(com.korazol.app.R.drawable.korazol_icon);
        logo.setContentDescription("90+ SCORE");
        toolbar.addView(logo,new LinearLayout.LayoutParams(dp(38),dp(38)));
        TextView title = new TextView(this);
        title.setText("90+ SCORE"); title.setTextColor(Color.WHITE); title.setTextSize(17);
        title.setPadding(dp(8),0,dp(8),0);
        toolbar.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        title.setGravity(Gravity.CENTER_VERTICAL);
        Button alerts = new Button(this,null,android.R.attr.borderlessButtonStyle);
        alerts.setText("🔔 الإشعارات"); alerts.setTextColor(ACCENT); alerts.setTextSize(12);
        alerts.setOnClickListener(v -> {if(webView!=null)webView.loadUrl(HOME+"?settings=1&v=43");});
        toolbar.addView(alerts,new LinearLayout.LayoutParams(-2,dp(48)));
        root.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(48)));
        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress,new LinearLayout.LayoutParams(-1,dp(3)));

        FrameLayout content = new FrameLayout(this);
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        webView = new WebView(this);
        webView.setBackgroundColor(BACKGROUND);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setUserAgentString(settings.getUserAgentString()+" KoraZolAndroid/"+appVersionName());
        if(WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){
            WebViewCompat.addWebMessageListener(webView,"KoraNative",Collections.singleton("https://fwadh486-lab.github.io"),(view,message,sourceOrigin,isMainFrame,reply)->{
                if(isMainFrame&&isAppUrl(Uri.parse(view.getUrl()==null?HOME:view.getUrl())))handleNativeMessage(message.getData(),reply);
            });
        }
        if (Build.VERSION.SDK_INT >= 26) settings.setSafeBrowsingEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                Uri uri = request.getUrl();
                if (isAppUrl(uri)) return false;
                if ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) openExternal(uri);
                return true;
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                Uri opened=Uri.parse(url);
                if(isAppUrl(opened))retryUrl=url;
                // The match page already presents its own compact navigation.
                toolbar.setVisibility(isMatchScreen(opened)?View.GONE:View.VISIBLE);
                pageFailed=false;errorPanel.setVisibility(View.GONE);progress.setVisibility(View.VISIBLE);
            }
            @Override public void onPageFinished(WebView view,String url) {
                progress.setVisibility(View.GONE);
                if (!pageFailed) errorPanel.setVisibility(View.GONE);
                if (returningToHome && (HOME.equals(url) || pageFailed)) {
                    returningToHome = false;
                    view.clearHistory();
                }
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showError();
            }
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if(webView==view){
                    android.view.ViewParent parent=view.getParent();
                    if(parent instanceof android.view.ViewGroup)((android.view.ViewGroup)parent).removeView(view);
                    webView=null;
                    view.destroy();
                    showError();
                }
                return true;
            }
            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                if (request.isForMainFrame()) showError();
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view,int value) {progress.setProgress(value);}
        });
        content.addView(webView,new FrameLayout.LayoutParams(-1,-1));
        errorPanel = new LinearLayout(this);
        errorPanel.setOrientation(LinearLayout.VERTICAL); errorPanel.setGravity(Gravity.CENTER);
        errorPanel.setPadding(dp(24),dp(24),dp(24),dp(24)); errorPanel.setBackgroundColor(BACKGROUND);
        TextView error = new TextView(this);error.setText("تعذر الاتصال ب90+ SCORE\nتأكد من الإنترنت وحاول مرة أخرى.");error.setTextColor(Color.WHITE);error.setTextSize(17);error.setGravity(Gravity.CENTER);
        errorPanel.addView(error,new LinearLayout.LayoutParams(-1,-2));
        Button retry = new Button(this);retry.setText("إعادة المحاولة");retry.setOnClickListener(v -> {errorPanel.setVisibility(View.GONE);if(webView==null){recreate();return;}webView.loadUrl(retryUrl);});
        errorPanel.addView(retry,new LinearLayout.LayoutParams(-2,dp(52)));
        errorPanel.setVisibility(View.GONE);content.addView(errorPanel,new FrameLayout.LayoutParams(-1,-1));
        showContent(root, savedInstanceState);
        if (Build.VERSION.SDK_INT >= 33) {
            systemBackCallback = this::navigateBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, systemBackCallback);
        }
        if (savedInstanceState==null || webView.restoreState(savedInstanceState)==null) openLaunchUrl(getIntent());
    }

    private void showContent(View root, Bundle savedInstanceState) {
        Intent intent = getIntent();
        boolean freshLauncherOpen = savedInstanceState == null && intent != null &&
            Intent.ACTION_MAIN.equals(intent.getAction()) &&
            intent.getStringExtra("url") == null;
        if (!freshLauncherOpen || !LaunchIntroView.motionEnabled(this)) {
            setContentView(root);
            return;
        }
        FrameLayout layers = new FrameLayout(this);
        layers.setBackgroundColor(BACKGROUND);
        layers.addView(root, new FrameLayout.LayoutParams(-1, -1));
        int originalAccessibility = root.getImportantForAccessibility();
        root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        launchIntro = new LaunchIntroView(this, () -> {
            if (launchIntro != null) layers.removeView(launchIntro);
            launchIntro = null;
            root.setImportantForAccessibility(originalAccessibility);
        });
        layers.addView(launchIntro, new FrameLayout.LayoutParams(-1, -1));
        setContentView(layers);
        // onCreate continues into the existing WebView load immediately behind the animation.
    }

    private void dismissLaunchIntro() {
        if (launchIntro != null) launchIntro.dismiss();
    }

    private String appVersionName() {
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return version == null || version.isEmpty() ? "unknown" : version;
        } catch (PackageManager.NameNotFoundException e) {
            return "unknown";
        }
    }
    private int dp(float value) {return Math.round(value*getResources().getDisplayMetrics().density);}
    private boolean isAppUrl(Uri uri) {
        String path=uri.getPath();
        return "https".equals(uri.getScheme()) && "fwadh486-lab.github.io".equals(uri.getHost()) && path!=null && path.startsWith("/kora-.zool/");
    }
    private boolean isMatchScreen(Uri uri) {
        return isAppUrl(uri) && "/kora-.zool/match-details.html".equals(uri.getPath());
    }
    private void showError(){pageFailed=true;progress.setVisibility(View.GONE);errorPanel.setVisibility(View.VISIBLE);}
    private void openExternal(Uri uri) {
        try {startActivity(new Intent(Intent.ACTION_VIEW,uri));} catch (Exception ignored) {
            Toast.makeText(this,"لا يوجد تطبيق لفتح الرابط",Toast.LENGTH_SHORT).show();
        }
    }
    private void openLaunchUrl(Intent intent){String url=intent==null?null:intent.getStringExtra("url");webView.loadUrl(url!=null&&isAppUrl(Uri.parse(url))?url:HOME);}
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.getStringExtra("url") != null) {
            dismissLaunchIntro();
            if (webView != null) openLaunchUrl(intent); else recreate();
        }
    }
    private void respond(JavaScriptReplyProxy reply,String id,JSONObject result){runOnUiThread(()->{try{if(!isFinishing()&&webView!=null)reply.postMessage(result.put("id",id).toString());}catch(Exception ignored){}});}
    private void handleNativeMessage(String raw,JavaScriptReplyProxy reply){
        if(raw==null||raw.length()>65536)return;
        try {
            JSONObject request=new JSONObject(raw);String id=request.getString("id"),command=request.getString("command");
            if(id.length()>80)return;
            if ("preview-sound".equals(command)) {
                JSONObject options=request.optJSONObject("preferences");
                String kind=options==null?"":options.optString("sound","");
                runOnUiThread(()->{
                    if(!NotificationSounds.isPreviewable(kind)) {
                        respond(reply,id,NativePush.error("invalid_sound"));
                        return;
                    }
                    boolean played=NotificationSounds.preview(this,kind);
                    JSONObject result=new JSONObject();
                    try { result.put("ok",played); } catch(Exception ignored) { }
                    if(!played)result=NativePush.error("sound_unavailable");
                    respond(reply,id,result);
                });
                return;
            }
            Runnable work=()->NativePush.command(this,command,request.optJSONObject("preferences"),result->respond(reply,id,result));
            if(command.equals("enable")&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                if(permissionGranted!=null){respond(reply,id,NativePush.error("busy"));return;}
                permissionGranted=work;permissionDenied=()->respond(reply,id,NativePush.error("not_allowed"));requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},71);
            }else work.run();
        }catch(Exception ignored){}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(code==71){Runnable next=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED?permissionGranted:permissionDenied;permissionGranted=null;permissionDenied=null;if(next!=null)next.run();}}
    @Override public void onBackPressed(){navigateBack();}
    private void navigateBack(){
        if (launchIntro != null) { dismissLaunchIntro(); return; }
        if (isFinishing() || returningToHome || readingExitLanguage ||
            (exitDialog != null && exitDialog.isShowing())) return;
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        final String current = webView == null ? null : webView.getUrl();
        final Uri url = current == null ? null : Uri.parse(current);
        if (url != null && isAppUrl(url) && !isHomeScreen(url)) {
            returningToHome = true;
            webView.loadUrl(HOME);
            return;
        }
        if (url == null || pageFailed || !isAppUrl(url)) {
            showExitDialog(false);
            return;
        }
        readingExitLanguage = true;
        webView.evaluateJavascript("document.documentElement.lang === 'en'", english -> {
            readingExitLanguage = false;
            if (webView != null && current.equals(webView.getUrl())) showExitDialog("true".equals(english));
        });
    }
    private boolean isHomeScreen(Uri url){
        String root = Uri.parse(HOME).getPath();
        String path = url.getPath();
        if (!(root.equals(path) || (root + "index.html").equals(path))) return false;
        return !url.getQueryParameterNames().contains("settings") &&
            !url.getQueryParameterNames().contains("team") &&
            !url.getQueryParameterNames().contains("match") &&
            (url.getQueryParameter("tab") == null || "kzHome".equals(url.getQueryParameter("tab")));
    }
    private void showExitDialog(boolean en){
        if (isFinishing() || isDestroyed() || (exitDialog != null && exitDialog.isShowing())) return;
        exitDialog = ExitConfirmDialog.create(this, en, this::finish);
        exitDialog.setOnDismissListener(dialog -> exitDialog = null);
        exitDialog.show();
        ExitConfirmDialog.applyWidth(this, exitDialog);
    }
    @Override protected void onSaveInstanceState(Bundle outState){if(webView!=null)webView.saveState(outState);super.onSaveInstanceState(outState);}
    @Override protected void onPause() {
        if (webView != null) webView.onPause();
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }
    @Override protected void onStop() {
        dismissLaunchIntro();
        super.onStop();
    }
    @Override protected void onDestroy(){
        dismissLaunchIntro();
        if (Build.VERSION.SDK_INT >= 33 && systemBackCallback != null)
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(systemBackCallback);
        if (exitDialog != null) exitDialog.dismiss();
        if (webView != null) {
            webView.stopLoading();
            webView.setWebViewClient(null);
            webView.setWebChromeClient(null);
            if (webView.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup) webView.getParent()).removeView(webView);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
