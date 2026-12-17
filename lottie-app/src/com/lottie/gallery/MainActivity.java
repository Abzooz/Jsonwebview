package com.lottie.gallery;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public final class MainActivity extends Activity {
    private static final int REQ_FILE_CHOOSER=4201;
    private WebView webView;
    private AndroidBridge bridge;
    private ValueCallback<Uri[]> fileCallback;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(14,18,38));
        getWindow().setNavigationBarColor(Color.rgb(14,18,38));
        webView=new WebView(this);
        webView.setBackgroundColor(Color.rgb(14,18,38));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        setContentView(webView);

        WebSettings s=webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadsImagesAutomatically(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        bridge=new AndroidBridge(this,webView);
        webView.addJavascriptInterface(bridge,"AndroidApp");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(fileCallback!=null)fileCallback.onReceiveValue(null);
                fileCallback=callback;
                try{startActivityForResult(params.createIntent(),REQ_FILE_CHOOSER);}
                catch(Exception e){fileCallback=null;callback.onReceiveValue(null);return false;}
                return true;
            }
        });
        if(state==null)webView.loadUrl("file:///android_asset/index.html");
        else webView.restoreState(state);
    }

    @Override protected void onSaveInstanceState(Bundle out){
        if(webView!=null)webView.saveState(out);
        super.onSaveInstanceState(out);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQ_FILE_CHOOSER){
            if(fileCallback!=null){
                fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode,data));
                fileCallback=null;
            }
            return;
        }
        if(bridge!=null)bridge.onActivityResult(requestCode,resultCode,data);
    }

    @Override public void onBackPressed(){
        if(webView==null){super.onBackPressed();return;}
        webView.evaluateJavascript(
            "if(history.state && history.state.view){history.back();}" +
            "else if(document.getElementById('editorView') && !document.getElementById('editorView').hidden){document.getElementById('editorBackBtn').click();}" +
            "else if(document.getElementById('singleView') && !document.getElementById('singleView').hidden){document.getElementById('singleBackBtn').click();}" +
            "else if(document.getElementById('folderView') && !document.getElementById('folderView').hidden){document.getElementById('folderBackBtn').click();}" +
            "else if(document.getElementById('startView') && !document.getElementById('startView').hidden){document.getElementById('galleryBackBtn').click();}" +
            "else{window.__androidBackAtRoot=true;}",null);
        webView.postDelayed(new Runnable(){public void run(){
            webView.evaluateJavascript("window.__androidBackAtRoot===true",new ValueCallback<String>(){public void onReceiveValue(String v){
                if("true".equals(v)){webView.evaluateJavascript("window.__androidBackAtRoot=false",null);MainActivity.super.onBackPressed();}
            }});
        }},100);
    }

    @Override protected void onDestroy(){
        if(fileCallback!=null){fileCallback.onReceiveValue(null);fileCallback=null;}
        if(webView!=null){webView.removeJavascriptInterface("AndroidApp");webView.destroy();webView=null;}
        super.onDestroy();
    }
}
