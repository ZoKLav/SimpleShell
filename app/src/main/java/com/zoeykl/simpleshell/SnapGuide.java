package com.zoeykl.simpleshell;

import android.graphics.*;
import android.view.View;

final class SnapGuide extends View {
    static final int NONE=0,LEFT=1,RIGHT=2,TOP=3,TL=4,TR=5,BL=6,BR=7;
    final Desk desk;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    int zone;
    SnapGuide(Desk desk){
        super(desk.c);this.desk=desk;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    static int hit(int x,int y,int w,int h,int margin,int corner){
        if(w<=0||h<=0||x< -margin||y< -margin||x>w+margin||y>h+margin)return NONE;
        if(x<=margin)return y<=corner?TL:y>=h-corner?BL:LEFT;
        if(x>=w-margin)return y<=corner?TR:y>=h-corner?BR:RIGHT;
        if(y<=margin)return TOP;
        return NONE;
    }
    static Rect bounds(int zone,int w,int h){
        int mid=w/2,half=h/2;
        switch(zone){
            case LEFT:return new Rect(0,0,mid,h);
            case RIGHT:return new Rect(mid,0,w,h);
            case TL:return new Rect(0,0,mid,half);
            case TR:return new Rect(mid,0,w,half);
            case BL:return new Rect(0,half,mid,h);
            case BR:return new Rect(mid,half,w,h);
            default:return new Rect(0,0,w,h);
        }
    }
    void show(int value){
        if(zone!=value){zone=value;invalidate();}
    }
    @Override protected void onDraw(Canvas canvas){
        if(zone==NONE)return;
        RectF rectangle=new RectF(bounds(zone,getWidth(),getHeight()));
        rectangle.inset(desk.dp(4),desk.dp(4));
        int accent=desk.h.p.getInt("shellAccent",Personalization.RED);
        paint.setColor((accent&0xffffff)|0x5a000000);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(rectangle,desk.dp(8),desk.dp(8),paint);
        paint.setColor(0xdfffe2ec);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(desk.dp(2));
        canvas.drawRoundRect(rectangle,desk.dp(8),desk.dp(8),paint);
    }
}
