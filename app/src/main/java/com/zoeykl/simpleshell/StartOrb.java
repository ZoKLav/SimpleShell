package com.zoeykl.simpleshell;

import android.content.Intent;
import android.graphics.*;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

final class StartOrb extends FrameLayout {
    static final int PICK_PNG=42,PICK_WEBM=43;
    final Desk desk;
    final Glass.Orb standard;
    final View target;
    WebView video;
    int generation=-1;
    String style="";

    StartOrb(Desk desk){
        super(desk.c);this.desk=desk;
        standard=new Glass.Orb(desk.c,desk::start);
        standard.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(standard,new LayoutParams(-1,-1));
        target=new View(desk.c);
        target.setContentDescription("Start");
        target.setTooltipText("Start");
        target.setFocusable(true);
        target.setOnClickListener(v->desk.start());
        target.setOnHoverListener((v,event)->{
            standard.setSelected(event.getActionMasked()!=android.view.MotionEvent.ACTION_HOVER_EXIT||isSelected());
            return false;
        });
        target.setOnFocusChangeListener((v,focused)->standard.setSelected(focused||isSelected()));
        addView(target,new LayoutParams(-1,-1));
        apply();
    }

    @Override public void setSelected(boolean value){
        super.setSelected(value);
        standard.setSelected(value||target.hasFocus());
    }

    void apply(){
        Home home=desk.h;
        String next=home.p.getString("orbMedia","");
        if(generation==home.orbGeneration&&next.equals(style))return;
        generation=home.orbGeneration;style=next;
        while(getChildCount()>2)removeViewAt(1);
        releaseVideo();
        standard.setVisibility(VISIBLE);
        if("png".equals(next)&&home.orbBitmap!=null){
            ImageView picture=new ImageView(desk.c);
            picture.setImageBitmap(home.orbBitmap);
            picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
            picture.setContentDescription(null);
            addView(picture,1,new LayoutParams(-1,-1));
            standard.setVisibility(INVISIBLE);
        }else if("webm".equals(next))loadVideo();
    }

    private void loadVideo(){
        File file=file(desk.h,"webm");
        if(!file.isFile())return;
        try{
            WebView view=new WebView(desk.c);
            video=view;
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.setBackgroundColor(Color.TRANSPARENT);
            view.setFocusable(false);
            WebSettings settings=view.getSettings();
            settings.setJavaScriptEnabled(false);
            settings.setBlockNetworkLoads(true);
            settings.setAllowFileAccess(true);
            settings.setAllowContentAccess(false);
            settings.setMediaPlaybackRequiresUserGesture(false);
            view.setVerticalScrollBarEnabled(false);view.setHorizontalScrollBarEnabled(false);
            view.setWebChromeClient(new WebChromeClient());
            view.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){return true;}
                @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){
                    releaseVideo();
                    standard.setVisibility(VISIBLE);
                    desk.h.log("Start","The WebM orb renderer stopped.");
                    return true;
                }
            });
            addView(view,1,new LayoutParams(-1,-1));
            standard.setVisibility(INVISIBLE);
            String html="<!doctype html><meta name='viewport' content='width=device-width, initial-scale=1'>"
                    +"<style>html,body{margin:0;width:100%;height:100%;overflow:hidden;background:transparent}"
                    +"video{width:100%;height:100%;object-fit:contain;pointer-events:none}</style>"
                    +"<video autoplay muted loop playsinline preload='auto' src='start-orb.webm'></video>";
            view.loadDataWithBaseURL(Uri.fromFile(file.getParentFile()).toString()+"/index.html",html,"text/html","UTF-8",null);
        }catch(RuntimeException e){
            releaseVideo();standard.setVisibility(VISIBLE);
            desk.h.log("Start","WebView could not load the custom orb.");
        }
    }

    private void releaseVideo(){
        if(video!=null){
            WebView old=video;video=null;
            removeView(old);old.destroy();
        }
    }

    @Override protected void onDetachedFromWindow(){
        releaseVideo();super.onDetachedFromWindow();
    }

    private static File file(Home home,String kind){
        return new File(home.getFilesDir(),"start-orb."+kind);
    }

    static void choose(Desk desk){
        LinearLayout options=desk.row(true);
        options.addView(desk.menuOption("Choose transparent PNG…",android.R.drawable.ic_menu_gallery,()->pick(desk,PICK_PNG,"image/png")));
        options.addView(desk.menuOption("Choose animated WebM…",android.R.drawable.ic_media_play,()->pick(desk,PICK_WEBM,"video/webm")));
        options.addView(desk.menuOption("Restore default orb",android.R.drawable.ic_menu_revert,()->{
            desk.hideSheet();
            Home home=desk.h;
            home.orbRequest++;
            home.p.edit().remove("orbMedia").apply();
            home.orbBitmap=null;
            deleteMedia(home);
            refresh(home);
        }));
        desk.sheet("Start orb",options,"Close",null);
    }

    private static void deleteMedia(Home home){
        file(home,"png").delete();
        file(home,"webm").delete();
    }

    private static void pick(Desk desk,int code,String mime){
        desk.hideSheet();
        try{desk.h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime)
                .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),code);}
        catch(RuntimeException e){desk.info("Start orb","Android did not provide a compatible file picker.");}
    }

    static void picked(Home home,Uri uri,int code){
        String kind=code==PICK_PNG?"png":"webm";
        int request=++home.orbRequest;
        home.worker.execute(()->{
            File staged=null;
            try{
                staged=File.createTempFile("orb-", "."+kind,home.getFilesDir());
                long limit="png".equals(kind)?12L*1024*1024:20L*1024*1024;
                try(InputStream input=home.getContentResolver().openInputStream(uri);OutputStream output=new FileOutputStream(staged)){
                    if(input==null)throw new IOException("The file is unavailable.");
                    byte[] bytes=new byte[32768];
                    long size=0;
                    for(int n;(n=input.read(bytes))>=0;){
                        size+=n;
                        if(size>limit)throw new IOException("The selected file exceeds "+limit/(1024*1024)+" MiB.");
                        output.write(bytes,0,n);
                    }
                }
                Bitmap image="png".equals(kind)?readPng(staged):null;
                if("webm".equals(kind))checkVideo(staged);
                File ready=staged;staged=null;
                home.runOnUiThread(()->{
                    try{
                        if(home.isDestroyed()||request!=home.orbRequest)return;
                        Files.move(ready.toPath(),file(home,kind).toPath(),StandardCopyOption.REPLACE_EXISTING);
                        file(home,"png".equals(kind)?"webm":"png").delete();
                        home.orbBitmap=image;
                        home.p.edit().putString("orbMedia",kind).apply();
                        refresh(home);
                        home.main.toast("Start orb updated.");
                    }catch(IOException e){home.main.info("Start orb",e.getMessage());}
                    finally{ready.delete();}
                });
            }catch(Exception e){home.runOnUiThread(()->{
                if(request==home.orbRequest&&!home.isDestroyed())home.main.info("Start orb",String.valueOf(e.getMessage()));
            });}
            finally{if(staged!=null)staged.delete();}
        });
    }

    private static Bitmap readPng(File input)throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(input.getPath(),opts);
        if(!"image/png".equals(opts.outMimeType)||opts.outWidth<1||opts.outHeight<1)throw new IOException("Choose a valid PNG.");
        opts.inSampleSize=1;
        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>768)opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;
        Bitmap bitmap=BitmapFactory.decodeFile(input.getPath(),opts);
        if(bitmap==null)throw new IOException("Android could not decode this PNG.");
        return bitmap;
    }

    private static void checkVideo(File input)throws IOException{
        try(RandomAccessFile webm=new RandomAccessFile(input,"r")){
            if(webm.readInt()!=0x1a45dfa3)throw new IOException("Choose a valid WebM video.");
        }
        MediaExtractor extractor=new MediaExtractor();
        try{
            extractor.setDataSource(input.getPath());
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat track=extractor.getTrackFormat(i);
                String mime=track.getString(MediaFormat.KEY_MIME);
                if("video/x-vnd.on2.vp8".equals(mime)||"video/x-vnd.on2.vp9".equals(mime))return;
            }
        }finally{extractor.release();}
        throw new IOException("Choose a WebM with VP8 or VP9 video.");
    }

    static void restore(Home home){
        if(!"png".equals(home.p.getString("orbMedia","")))return;
        int request=++home.orbRequest;
        home.worker.execute(()->{
            try{
                Bitmap bitmap=readPng(file(home,"png"));
                home.runOnUiThread(()->{
                    if(!home.isDestroyed()&&request==home.orbRequest){home.orbBitmap=bitmap;refresh(home);}
                    else bitmap.recycle();
                });
            }catch(IOException ignored){}
        });
    }

    private static void refresh(Home home){
        home.orbGeneration++;
        for(Desk desk:home.desks)desk.orb.apply();
    }
}
