package com.example.mediciview;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * medici.tv для Android TV: одно активити, весь UI построен кодом.
 * v2: оптимизация скорости — отключение анимаций сайта, кэш пультовой
 * навигации с инвалидацией по MutationObserver/scroll, приоритет рендерера.
 */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://www.medici.tv/ru";
    private static final int ACCENT = 0xFFC21C22;
    private static final int BG = 0xFF0F1121;
    private static final int PANEL = 0xFF1B1C2F;
    private static final int FG = 0xFFF8FAFE;
    private static final int MUTED = 0xFFA8ADBD;

    private static final String[][] SECTIONS = {
            {"Главная", HOME_URL},
            {"Концерты", "https://www.medici.tv/ru/concerts"},
            {"Оперы", "https://www.medici.tv/ru/operas"},
            {"Балет", "https://www.medici.tv/ru/ballets"},
            {"Джаз", "https://www.medici.tv/ru/jazz"},
            {"Док. фильмы", "https://www.medici.tv/ru/documentaries"},
            {"Мастер-классы", "https://www.medici.tv/ru/masterclasses"},
            {"Календарь", "https://www.medici.tv/ru/calendar"},
            {"Подборки", "https://www.medici.tv/ru/collections"},
            {"Поиск", "https://www.medici.tv/ru/search"},
            {"Вход", "https://www.medici.tv/ru/login"}
    };

    private LinearLayout root;
    private HorizontalScrollView panelScroll;
    private LinearLayout panelRow;
    private ProgressBar progress;
    private WebView webView;
    private TextView pageTitle;

    private View customView;
    private WebChromeClient.CustomViewCallback customCb;
    private long lastBackAt = 0L;
    private boolean typing = false;
    private boolean hintShown = false;

    // Отключение анимаций и переходов сайта: главный источник тормозов на слабых ТВ.
    private static final String TCSS_JS =
        "(function(){" +
        "if (window.__tvcssInstalled) return;" +
        "window.__tvcssInstalled = true;" +
        "var s=document.createElement('style');s.id='tvcss';" +
        "s.textContent='*,*::before,*::after{transition:none!important;animation:none!important;}'+" +
        "'html{scroll-behavior:auto!important}';" +
        "document.documentElement.appendChild(s);" +
        "})();";

    // JS-движок пультовой навигации, v2: кэш списка элементов с инвалидацией.
    private static final String TVNAV_JS =
        "(function(){" +
        "if (window.__tvnavInstalled) return;" +
        "window.__tvnavInstalled = true;" +
        "var SEL='a,button,input,select,textarea,video,[role=button],[role=tab],[role=option],[role=menuitem],[role=switch],[role=checkbox],[role=radio],[onclick],[tabindex]';" +
        "var cur=null,hl=null,typing=false,cache=null,cacheDirty=true;" +
        "function markDirty(){cacheDirty=true;}" +
        "try{" +
        " new MutationObserver(markDirty).observe(document.documentElement,{childList:true,subtree:true});" +
        " window.addEventListener('scroll',markDirty,{passive:true});" +
        " window.addEventListener('resize',markDirty);" +
        "}catch(e){}" +
        "function allDocs(d){var arr=[d];var fs=d.querySelectorAll('iframe');" +
        " for(var i=0;i<fs.length;i++){try{var dd=fs[i].contentDocument;if(dd)arr=arr.concat(allDocs(dd));}catch(e){}}" +
        " return arr;}" +
        "function ensureHl(){if(hl&&hl.isConnected)return;" +
        " hl=document.createElement('div');hl.id='tvnav-hl';" +
        " hl.style.cssText='position:fixed;z-index:2147483647;pointer-events:none;display:none;border:4px solid #fff;border-radius:8px;';" +
        " (document.body||document.documentElement).appendChild(hl);}" +
        "function rectOf(e){var r=e.getBoundingClientRect();" +
        " return {x:r.left,y:r.top,w:r.width,h:r.height,cx:r.left+r.width/2,cy:r.top+r.height/2};}" +
        "function visible(e){if(e.disabled)return false;" +
        " var r=e.getBoundingClientRect();if(r.width<6||r.height<6)return false;" +
        " if(r.right<2||r.bottom<2||r.left>window.innerWidth-2||r.top>window.innerHeight-2)return false;" +
        " var cs=window.getComputedStyle(e);" +
        " if(cs.display==='none'||cs.visibility==='hidden')return false;" +
        " return true;}" +
        "function collect(){" +
        " if(!cacheDirty&&cache)return cache;" +
        " var out=[];var list=document.querySelectorAll(SEL);" +
        " for(var i=0;i<list.length;i++){var e=list[i];" +
        " if(e.tagName==='A'&&!e.hasAttribute('href'))continue;" +
        " if(!visible(e))continue;out.push({e:e,r:rectOf(e)});}" +
        " cache=out;cacheDirty=false;return out;}" +
        "function show(e){" +
        " var r=rectOf(e);" +
        " var off=r.y<0||r.bottom>window.innerHeight||r.x<0||r.right>window.innerWidth;" +
        " if(off){try{e.scrollIntoView({block:'nearest'});}catch(err){}r=rectOf(e);}" +
        " ensureHl();var p=4;" +
        " hl.style.display='block';" +
        " hl.style.left=(r.x-p)+'px';hl.style.top=(r.y-p)+'px';" +
        " hl.style.width=(r.w+p*2)+'px';hl.style.height=(r.h+p*2)+'px';" +
        " cur=e;}" +
        "function hideHl(){if(hl)hl.style.display='none';cur=null;}" +
        "function best(items,dir){" +
        " var cr=cur?rectOf(cur):null;" +
        " var bcx=window.innerWidth/2,bcy=window.innerHeight/2;" +
        " var bi=null,bd=1e12;" +
        " for(var i=0;i<items.length;i++){var it=items[i];" +
        " if(cur&&it.e===cur)continue;" +
        " var cx=it.r.cx,cy=it.r.cy,ok,dMain,dOff;" +
        " if(dir==='up'){ok=cr?(cy<cr.cy-6):true;dMain=cr?(cr.cy-cy):Math.abs(cy-bcy);dOff=Math.abs(cx-(cr?cr.cx:bcx));}" +
        " else if(dir==='down'){ok=cr?(cy>cr.cy+6):true;dMain=cr?(cy-cr.cy):Math.abs(cy-bcy);dOff=Math.abs(cx-(cr?cr.cx:bcx));}" +
        " else if(dir==='left'){ok=cr?(cx<cr.cx-6):true;dMain=cr?(cr.cx-cx):Math.abs(cx-bcx);dOff=Math.abs(cy-(cr?cr.cy:bcy));}" +
        " else{ok=cr?(cx>cr.cx+6):true;dMain=cr?(cx-cr.cx):Math.abs(cx-bcx);dOff=Math.abs(cy-(cr?cr.cy:bcy));}" +
        " if(!ok)continue;var d=dMain+dOff*2.2;if(d<bd){bd=d;bi=it;}}" +
        " return bi;}" +
        "function scrollDir(dir){" +
        " if(dir==='down')window.scrollBy({top:Math.round(window.innerHeight*0.85),behavior:'instant'});" +
        " else if(dir==='up')window.scrollBy({top:-Math.round(window.innerHeight*0.85),behavior:'instant'});" +
        " else if(dir==='left')window.scrollBy({left:-Math.round(window.innerWidth*0.8),behavior:'instant'});" +
        " else if(dir==='right')window.scrollBy({left:Math.round(window.innerWidth*0.8),behavior:'instant'});" +
        " if(cur&&cur.isConnected){try{cur.scrollIntoView({block:'nearest'});}catch(e){}}" +
        " return 'scroll';}" +
        "function activeVideo(){var docs=allDocs(document);var b=null,ba=0;" +
        " for(var i=0;i<docs.length;i++){var vs=docs[i].querySelectorAll('video');" +
        " for(var j=0;j<vs.length;j++){var v=vs[j];var a=v.clientWidth*v.clientHeight;" +
        " if(a>ba){ba=a;b=v;}}}" +
        " return b;}" +
        "function isTextInput(e){" +
        " if(e.tagName==='TEXTAREA')return true;" +
        " if(e.tagName!=='INPUT')return false;" +
        " var t=(e.getAttribute('type')||'text').toLowerCase();" +
        " return t==='text'||t==='search'||t==='email'||t==='url'||t==='password'||t==='tel'||t==='number'||t==='';}" +
        "window.tvnavNav=function(dir){" +
        " if(typing)return 'typing';" +
        " var items=collect();" +
        " var b=best(items,dir);" +
        " if(!b)return scrollDir(dir);" +
        " show(b.e);return 'nav';};" +
        "window.tvnavClick=function(){" +
        " if(typing)return 'typing';" +
        " if(!cur||!cur.isConnected){" +
        " var items=collect();if(!items.length)return 'none';" +
        " var b=best(items,'down');if(!b)return 'none';cur=b.e;show(cur);}" +
        " var e=cur,tag=e.tagName;" +
        " if(isTextInput(e)){typing=true;try{e.focus();e.click();}catch(err){}return 'input';}" +
        " if(tag==='SELECT'){typing=true;try{e.focus();}catch(err){}return 'input';}" +
        " if(tag==='VIDEO')return window.tvnavMedia('toggle');" +
        " var r=rectOf(e);" +
        " var o={bubbles:true,cancelable:true,view:window,clientX:r.cx,clientY:r.cy};" +
        " try{e.dispatchEvent(new PointerEvent('pointerdown',o));}catch(err){}" +
        " try{e.dispatchEvent(new MouseEvent('mousedown',o));}catch(err){}" +
        " try{e.dispatchEvent(new PointerEvent('pointerup',o));}catch(err){}" +
        " try{e.dispatchEvent(new MouseEvent('mouseup',o));}catch(err){}" +
        " try{e.dispatchEvent(new MouseEvent('click',o));}catch(err){}" +
        " try{e.click();}catch(err){}" +
        " if(tag==='A'){var href=e.getAttribute('href');" +
        " if(href&&e.target!=='_blank'&&href.indexOf('javascript:')!==0)window.location.href=href;}" +
        " return 'click';};" +
        "window.tvnavMedia=function(cmd){" +
        " var v=activeVideo();if(!v)return 'novideo';" +
        " try{" +
        " if(cmd==='toggle'){if(v.paused){var p=v.play();if(p&&p.catch)p.catch(function(){});}else v.pause();}" +
        " else if(cmd==='play'){var p2=v.play();if(p2&&p2.catch)p2.catch(function(){});}" +
        " else if(cmd==='pause')v.pause();" +
        " else if(cmd==='mute')v.muted=!v.muted;" +
        " }catch(e){}return 'ok';};" +
        "window.tvnavSeek=function(delta){" +
        " var v=activeVideo();if(!v)return 'novideo';" +
        " try{v.currentTime=Math.max(0,(v.currentTime||0)+delta);}catch(e){}" +
        " return 'ok';};" +
        "window.tvnavBack=function(){" +
        " if(typing){typing=false;" +
        " try{var ae=document.activeElement;" +
        " if(ae&&(ae.tagName==='INPUT'||ae.tagName==='TEXTAREA'||ae.tagName==='SELECT'))ae.blur();}catch(e){}" +
        " hideHl();return 'blur';}" +
        " return 'history';};" +
        "window.tvnavClear=function(){hideHl();};" +
        "window.tvnavTyping=function(){return typing?'yes':'no';};" +
        "})();";

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        immersive();

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.getProgressDrawable().setColorFilter(ACCENT, PorterDuff.Mode.SRC_IN);
        progress.setVisibility(View.INVISIBLE);
        root.addView(progress, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dip(4)));

        panelScroll = new HorizontalScrollView(this);
        panelScroll.setHorizontalScrollBarEnabled(false);
        panelScroll.setBackgroundColor(PANEL);

        panelRow = new LinearLayout(this);
        panelRow.setOrientation(LinearLayout.HORIZONTAL);
        panelRow.setGravity(Gravity.CENTER_VERTICAL);
        panelRow.setPadding(dip(12), dip(9), dip(12), dip(9));

        for (String[] s : SECTIONS) panelRow.addView(sectionBtn(s[0], s[1]));
        panelRow.addView(reloadBtn());

        pageTitle = new TextView(this);
        pageTitle.setTextColor(MUTED);
        pageTitle.setTextSize(13f);
        pageTitle.setSingleLine(true);
        pageTitle.setPadding(dip(14), 0, dip(6), 0);
        pageTitle.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        pageTitle.setLayoutParams(tp);
        panelRow.addView(pageTitle);

        panelScroll.addView(panelRow, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(panelScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dip(62)));

        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setSupportZoom(false);
        ws.setBuiltInZoomControls(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setAllowFileAccess(false);
        ws.setUserAgentString(ws.getUserAgentString() + " medicitv-remote/1.0");
        webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        webView.setBackgroundColor(BG);
        webView.setWebViewClient(client);
        webView.setWebChromeClient(chrome);
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(webView);
        setContentView(root);

        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(HOME_URL);
            if (!hintShown) {
                hintShown = true;
                Toast.makeText(this,
                        "Стрелки — навигация, OK — выбор, MENU — панель разделов",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private void immersive() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    private int dip(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView sectionBtn(String title, final String url) {
        final TextView b = new TextView(this);
        b.setText(title);
        b.setTextColor(FG);
        b.setTextSize(15f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setPadding(dip(18), dip(9), dip(18), dip(9));
        b.setFocusable(true);
        b.setClickable(true);
        b.setBackgroundResource(0);
        b.setOnFocusChangeListener((v, has) -> {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dip(8));
            g.setColor(has ? ACCENT : 0x00000000);
            b.setBackground(g);
            b.setTextColor(has ? 0xFFFFFFFF : FG);
        });
        b.setOnClickListener(v -> {
            webView.requestFocus();
            typing = false;
            webView.loadUrl(url);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dip(8);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView reloadBtn() {
        final TextView b = sectionBtn("Обновить", null);
        b.setOnClickListener(v -> webView.reload());
        return b;
    }

    private final WebViewClient client = new WebViewClient() {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            String u = r.getUrl().toString();
            return !(u.startsWith("http://") || u.startsWith("https://"));
        }

        @Override
        public void onPageStarted(WebView v, String url, Bitmap favicon) {
            progress.setVisibility(View.VISIBLE);
            typing = false;
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            progress.setVisibility(View.INVISIBLE);
            pageTitle.setText(v.getTitle());
            inject();
        }

        @Override
        public void doUpdateVisitedHistory(WebView v, String url, boolean isReload) {
            inject();
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) {
                toast("Не удалось загрузить страницу");
            }
        }
    };

    private final WebChromeClient chrome = new WebChromeClient() {
        @Override
        public void onProgressChanged(WebView v, int p) {
            progress.setProgress(p);
            if (p >= 100) progress.setVisibility(View.INVISIBLE);
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback cb) {
            if (customView != null) {
                cb.onCustomViewHidden();
                return;
            }
            customView = view;
            customCb = cb;
            root.setVisibility(View.GONE);
            view.setBackgroundColor(0xFF000000);
            FrameLayout fl = (FrameLayout) findViewById(android.R.id.content);
            fl.addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            view.setFocusable(true);
            view.setFocusableInTouchMode(true);
            view.requestFocus();
        }

        @Override
        public void onHideCustomView() {
            if (customView == null) return;
            FrameLayout fl = (FrameLayout) findViewById(android.R.id.content);
            fl.removeView(customView);
            customView = null;
            if (customCb != null) {
                try {
                    customCb.onCustomViewHidden();
                } catch (Exception ignored) {
                }
                customCb = null;
            }
            root.setVisibility(View.VISIBLE);
            webView.requestFocus();
        }
    };

    private void inject() {
        if (webView == null) return;
        webView.evaluateJavascript(TCSS_JS, null);
        webView.evaluateJavascript(TVNAV_JS, null);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) webView.destroy();
        super.onDestroy();
    }

    private void nav(String dir) {
        if (typing) return;
        webView.evaluateJavascript("window.tvnavNav&&tvnavNav('" + dir + "')", null);
    }

    private void clickFocused() {
        if (typing) return;
        webView.evaluateJavascript("window.tvnavClick&&tvnavClick()", this::onNavResult);
    }

    private void media(String cmd) {
        webView.evaluateJavascript("window.tvnavMedia&&tvnavMedia('" + cmd + "')", null);
    }

    private void seek(int delta) {
        webView.evaluateJavascript("window.tvnavSeek&&tvnavSeek(" + delta + ")", null);
    }

    private void backInWebView() {
        webView.evaluateJavascript("window.tvnavBack&&tvnavBack()", result -> {
            if (result != null && result.contains("blur")) {
                typing = false;
            } else if (webView.canGoBack()) {
                webView.goBack();
            } else {
                long now = System.currentTimeMillis();
                if (now - lastBackAt < 2500) {
                    finish();
                } else {
                    lastBackAt = now;
                    toast("Нажмите НАЗАД ещё раз, чтобы выйти");
                }
            }
        });
    }

    private void onNavResult(String result) {
        if (result != null && result.contains("input")) {
            typing = true;
            webView.postDelayed(() -> {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                imm.showSoftInput(webView, InputMethodManager.SHOW_IMPLICIT);
            }, 250);
        }
    }

    private void togglePanel() {
        boolean visible = panelScroll.getVisibility() == View.VISIBLE;
        panelScroll.setVisibility(visible ? View.GONE : View.VISIBLE);
        if (visible) webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        else webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (!visible) webView.requestFocus();
    }

    private void exitFullscreen() {
        if (customView != null) {
            chrome.onHideCustomView();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (customView != null) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_BACK:
                    exitFullscreen();
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    media("toggle");
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY:
                    media("play");
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PAUSE:
                    media("pause");
                    return true;
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    seek(30);
                    return true;
                case KeyEvent.KEYCODE_MEDIA_REWIND:
                    seek(-30);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    media("toggle");
                    return true;
                default:
                    if (customView.dispatchKeyEvent(event)) return true;
                    return super.onKeyDown(keyCode, event);
            }
        }

        switch (keyCode) {
            case KeyEvent.KEYCODE_BACK:
                backInWebView();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                nav("up");
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                nav("down");
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                nav("left");
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                nav("right");
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                clickFocused();
                return true;
            case KeyEvent.KEYCODE_MENU:
                togglePanel();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                media("toggle");
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                media("play");
                return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                media("pause");
                return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                seek(30);
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                seek(-30);
                return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
