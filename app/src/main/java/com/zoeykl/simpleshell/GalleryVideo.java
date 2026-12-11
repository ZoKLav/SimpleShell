package com.zoeykl.simpleshell;

import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.*;
import android.widget.*;

final class GalleryVideo extends LinearLayout implements TextureView.SurfaceTextureListener {
    final Desk desk;
    final Uri source;
    final TextureView texture;
    final TextView play;
    final SeekBar progress;
    MediaPlayer player;
    Surface surface;
    boolean prepared,released,dragging;
    final Runnable tick=new Runnable(){
        @Override public void run(){
            if(released)return;
            if(prepared&&!dragging&&player!=null)progress.setProgress(player.getCurrentPosition());
            postDelayed(this,350);
        }
    };

    GalleryVideo(Desk desk,Uri uri){
        super(desk.c);this.desk=desk;source=uri;
        setOrientation(VERTICAL);setBackgroundColor(0xff100f10);
        texture=new TextureView(desk.c);
        texture.setSurfaceTextureListener(this);
        addView(texture,desk.fill());
        LinearLayout controls=desk.row(false);
        play=desk.center("Play",this::toggle);
        controls.addView(play,desk.dp(75),-1);
        progress=new SeekBar(desk.c);progress.setEnabled(false);
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar view,int position,boolean fromUser){}
            public void onStartTrackingTouch(SeekBar view){dragging=true;}
            public void onStopTrackingTouch(SeekBar view){
                dragging=false;
                if(prepared&&player!=null)player.seekTo(view.getProgress());
            }
        });
        controls.addView(progress,desk.flex());
        addView(controls,-1,desk.dp(42));
        post(tick);
    }

    private void toggle(){
        if(!prepared||player==null)return;
        if(player.isPlaying()){player.pause();play.setText("Play");}
        else{player.start();play.setText("Pause");}
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture state,int width,int height){
        if(released)return;
        surface=new Surface(state);
        MediaPlayer next=new MediaPlayer();
        player=next;
        try{
            next.setDataSource(desk.h,source);next.setSurface(surface);
            next.setOnPreparedListener(instance->{
                if(released||player!=instance)return;
                prepared=true;progress.setMax(instance.getDuration());
                progress.setEnabled(true);fit();
            });
            next.setOnVideoSizeChangedListener((instance,w,h)->fit());
            next.setOnCompletionListener(instance->play.setText("Play"));
            next.setOnErrorListener((instance,error,extra)->{play.setText("Unavailable");clearPlayer();return true;});
            next.prepareAsync();
        }catch(Exception e){clearPlayer();play.setText("Unavailable");}
    }

    private void fit(){
        if(!prepared||player==null||texture.getWidth()==0||texture.getHeight()==0
                ||player.getVideoWidth()==0||player.getVideoHeight()==0)return;
        float width=texture.getWidth(),height=texture.getHeight();
        float videoWidth=player.getVideoWidth(),videoHeight=player.getVideoHeight();
        float scale=Math.min(width/videoWidth,height/videoHeight);
        Matrix fit=new Matrix();
        fit.setScale(videoWidth*scale/width,videoHeight*scale/height,width/2,height/2);
        texture.setTransform(fit);
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture value,int width,int height){fit();}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture value){clearPlayer();return true;}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture value){}

    private void clearPlayer(){
        prepared=false;
        if(player!=null){player.release();player=null;}
        if(surface!=null){surface.release();surface=null;}
    }

    void release(){released=true;removeCallbacks(tick);clearPlayer();}
    @Override protected void onDetachedFromWindow(){release();super.onDetachedFromWindow();}
}
