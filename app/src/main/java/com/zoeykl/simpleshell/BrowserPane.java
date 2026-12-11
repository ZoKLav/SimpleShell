package com.zoeykl.simpleshell;

import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Message;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.*;
import android.widget.*;
import java.util.ArrayList;

final class BrowserPane extends LinearLayout {
    private static final int MAX_TABS=16;

    private static final class Tab {
        WebView web;
        String title="New tab";
        String url="";
        String status="Enter a web address to begin.";
    }

    private final Desk desk;
    private final TabStrip strip;
    private final EditText address;
    private final TextView state;
    private final FrameLayout content;
    private final ArrayList<Tab> tabs=new ArrayList<>();
    private Tab active;

    static void open(Desk desk) {
        for(Desk.Pane pane:desk.panes){
            if(pane.body instanceof BrowserPane){
                desk.dismissMenu();
                pane.focusPane();
                return;
            }
        }
        desk.pane("Browser",new BrowserPane(desk),874,530,-1);
        desk.h.log("Browser","Opened the in-shell browser");
    }

    static void openAddress(Desk desk,String target){
        open(desk);
        for(Desk.Pane pane:desk.panes)if(pane.body instanceof BrowserPane){
            BrowserPane browser=(BrowserPane)pane.body;
            if(browser.active!=null&&!browser.active.url.isEmpty()&&!browser.createTab(null))return;
            browser.address.setText(target);
            browser.navigate();return;
        }
    }

    private BrowserPane(Desk desk) {
        super(desk.c);
        this.desk=desk;
        setOrientation(VERTICAL);
        strip=new TabStrip(desk,"New browser tab",()->createTab(null));
        addView(strip,-1,desk.dp(35));
        LinearLayout bar=desk.row(false);
        bar.setBackground(new Glass(Glass.BAR,desk.dp(4)));
        button(bar,"‹","Back",this::goBack);
        button(bar,"›","Forward",()->{if(active.web!=null&&active.web.canGoForward())active.web.goForward();});
        button(bar,"↻","Reload",()->{if(active.web!=null)active.web.reload();});
        address=new EditText(desk.c);
        address.setSingleLine();
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setTextColor(desk.ink);
        address.setHintTextColor(0xffcbbfc3);
        address.setHint("Enter a web address");
        address.setTextSize(14);
        address.setPadding(desk.dp(9),0,desk.dp(9),0);
        address.setBackgroundColor(0xff252124);
        bar.addView(address,desk.flex());
        button(bar,"Go","Open address",this::navigate);
        address.setOnEditorActionListener((view,action,event)->{
            if(event==null||event.getAction()==KeyEvent.ACTION_UP)navigate();
            return true;
        });
        addView(bar,-1,desk.dp(42));
        content=new FrameLayout(desk.c);
        content.setBackgroundColor(0xff232025);
        addView(content,desk.fill());
        state=desk.label("",13);
        addView(state,-1,desk.dp(28));
        createTab(null);
    }

    private void button(LinearLayout bar,String text,String description,Runnable action) {
        TextView button=desk.center(text,action);
        button.setContentDescription(description);
        button.setTooltipText(description);
        bar.addView(button,desk.dp(43),-1);
    }

    private boolean createTab(Message popup) {
        if(tabs.size()>=MAX_TABS){
            desk.toast("Browser is at its "+MAX_TABS+" tab limit.");
            return false;
        }
        Tab tab=new Tab();
        createWebView(tab);
        if(popup!=null && tab.web==null)return false;
        tabs.add(tab);
        select(tab);
        if(popup!=null){
            ((WebView.WebViewTransport)popup.obj).setWebView(tab.web);
            popup.sendToTarget();
        }
        return true;
    }

    private void createWebView(Tab tab) {
        try {
            tab.web=new WebView(desk.c);
            tab.web.setBackgroundColor(0xff232025);
            WebSettings prefs=tab.web.getSettings();
            prefs.setJavaScriptEnabled(true);
            prefs.setDomStorageEnabled(true);
            prefs.setAllowFileAccess(false);
            prefs.setAllowContentAccess(false);
            prefs.setSupportMultipleWindows(true);
            prefs.setJavaScriptCanOpenWindowsAutomatically(false);
            prefs.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            tab.web.setWebChromeClient(new WebChromeClient(){
                @Override public void onReceivedTitle(WebView view,String title){
                    if(title!=null&&!title.trim().isEmpty()){tab.title=title;showTabs();}
                }
                @Override public boolean onCreateWindow(WebView view,boolean dialog,boolean gesture,Message result){
                    return gesture && createTab(result);
                }
                @Override public void onCloseWindow(WebView view){close(tabs.indexOf(tab));}
            });
            tab.web.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                    if(webAddress(request.getUrl()) || !request.isForMainFrame())return false;
                    updateStatus(tab,"This link requires an external handler.");
                    return true;
                }
                @Override public void onPageStarted(WebView view,String url,Bitmap favicon){
                    if(webAddress(Uri.parse(url))){
                        tab.url=url;
                        if(tab==active&&!address.hasFocus())address.setText(url);
                    }
                    updateStatus(tab,"Loading…");
                }
                @Override public void onPageFinished(WebView view,String url){
                    if("Loading…".equals(tab.status))updateStatus(tab,"Ready");
                }
                @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){
                    if(request.isForMainFrame())updateStatus(tab,error.getDescription().toString());
                }
                @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){
                    destroy(tab);
                    updateStatus(tab,"The browser renderer exited.");
                    if(tab==active)showActive();
                    desk.h.log("Browser","Renderer exited");
                    return true;
                }
            });
            tab.web.setDownloadListener((url,agent,disposition,mime,length)->updateStatus(tab,"Downloads are unavailable."));
        }catch(RuntimeException e){
            destroy(tab);
            updateStatus(tab,"Android WebView could not start on this device.");
            desk.h.log("Browser","WebView unavailable: "+e.getClass().getSimpleName());
        }
    }

    private void updateStatus(Tab tab,String message){
        tab.status=message;
        if(tab==active)state.setText(message);
    }

    private void select(Tab tab){
        if(active!=null && active.web!=null && active!=tab)active.web.onPause();
        active=tab;
        address.clearFocus();
        showActive();
        showTabs();
    }

    private void showActive(){
        content.removeAllViews();
        address.setText(active.url);
        state.setText(active.status);
        if(active.web!=null){
            content.addView(active.web,new FrameLayout.LayoutParams(-1,-1));
            active.web.onResume();
        }else{
            content.addView(desk.center("Retry WebView",()->{
                createWebView(active);
                showActive();
                if(active.web!=null&&!active.url.isEmpty())active.web.loadUrl(active.url);
            }));
        }
    }

    private void showTabs(){
        ArrayList<String> titles=new ArrayList<>();
        for(Tab tab:tabs)titles.add(tab.title);
        strip.show(titles,tabs.indexOf(active),index->select(tabs.get(index)),this::close);
    }

    private void close(int index){
        if(index<0||index>=tabs.size())return;
        Tab tab=tabs.remove(index);
        destroy(tab);
        if(tabs.isEmpty()){
            active=null;
            createTab(null);
        }else if(tab==active){
            select(tabs.get(Math.min(index,tabs.size()-1)));
        }else showTabs();
    }

    boolean shortcut(KeyEvent event){
        if(!event.isCtrlPressed())return false;
        switch(event.getKeyCode()){
            case KeyEvent.KEYCODE_T:createTab(null);return true;
            case KeyEvent.KEYCODE_W:close(tabs.indexOf(active));return true;
            case KeyEvent.KEYCODE_TAB:
                int index=tabs.indexOf(active)+(event.isShiftPressed()?-1:1);
                select(tabs.get(Math.floorMod(index,tabs.size())));return true;
            default:return false;
        }
    }

    private static boolean webAddress(Uri uri){
        return ("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))
                && uri.getHost()!=null&&!uri.getHost().isEmpty();
    }

    private void navigate(){
        if(active.web==null)return;
        String value=address.getText().toString().trim();
        if(value.isEmpty())return;
        if(!value.contains("://"))value="https://"+value;
        Uri uri=Uri.parse(value);
        if(!webAddress(uri)||uri.getUserInfo()!=null){
            updateStatus(active,"Enter an HTTP or HTTPS address.");
            return;
        }
        desk.h.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(),0);
        address.clearFocus();
        active.web.requestFocus();
        active.web.loadUrl(uri.toString());
    }

    boolean goBack(){
        if(active==null||active.web==null||!active.web.canGoBack())return false;
        active.web.goBack();
        return true;
    }

    private void destroy(Tab tab){
        WebView old=tab.web;
        tab.web=null;
        if(old!=null){
            content.removeView(old);
            old.destroy();
        }
    }

    @Override protected void onDetachedFromWindow(){
        for(Tab tab:tabs)destroy(tab);
        super.onDetachedFromWindow();
    }
}
