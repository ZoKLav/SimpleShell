package com.zoeykl.simpleshell;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

final class LauncherIcon extends View {
    private final Drawable icon;
    private final int inset;

    LauncherIcon(Desk desk, Drawable icon, int paddingDp) {
        super(desk.c);
        this.icon=icon;
        inset=desk.dp(paddingDp);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        if(icon==null)return;
        int width=getWidth()-2*inset,height=getHeight()-2*inset;
        if(width<=0||height<=0)return;
        int intrinsicWidth=Math.max(1,icon.getIntrinsicWidth());
        int intrinsicHeight=Math.max(1,icon.getIntrinsicHeight());
        float scale=Math.min(width/(float)intrinsicWidth,height/(float)intrinsicHeight);
        int drawWidth=Math.max(1,Math.round(intrinsicWidth*scale));
        int drawHeight=Math.max(1,Math.round(intrinsicHeight*scale));
        int left=(getWidth()-drawWidth)/2,top=(getHeight()-drawHeight)/2;
        Rect previous=new Rect(icon.getBounds());
        int save=canvas.save();
        canvas.clipRect(inset,inset,getWidth()-inset,getHeight()-inset);
        try{
            icon.setBounds(left,top,left+drawWidth,top+drawHeight);
            icon.draw(canvas);
        }finally{
            icon.setBounds(previous);
            canvas.restoreToCount(save);
        }
    }
}
