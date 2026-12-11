package com.zoeykl.simpleshell;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Original vector treatment based on SimpleLock's aurora, chrome and channel colors. */
final class Glass extends Drawable {
    static final int WALL=0, PANEL=1, BAR=2, WELL=3, SELECT=4, CLOSE=5;
    private static float hueShift;
    private static float saturationScale=1f;
    private static boolean glossy=true;
    static void configure(android.content.SharedPreferences settings){
        int color=settings.getInt("shellAccent",Personalization.RED);
        float[] base=new float[3],accent=new float[3];
        Color.colorToHSV(Personalization.RED,base);
        Color.colorToHSV(color,accent);
        hueShift=accent[0]-base[0];
        saturationScale=Math.min(1.5f,accent[1]/base[1]);
        glossy=settings.getBoolean("shellStyle",true);
    }
    private static int tint(int color){
        if(Math.abs(hueShift)<.01f && Math.abs(saturationScale-1)<.01f)return color;
        float[] hsv=new float[3];Color.colorToHSV(color,hsv);
        hsv[0]=(hsv[0]+hueShift+360f)%360f;
        hsv[1]=Math.max(0,Math.min(1,hsv[1]*saturationScale));
        return Color.HSVToColor(Color.alpha(color),hsv);
    }
    private static int[] accented(int... colors){
        for(int i=0;i<colors.length;i++)colors[i]=tint(colors[i]);
        return colors;
    }
    final int kind;
    final float r;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF box=new RectF();
    final Path shape=new Path();
    final Shader.TileMode clamp=Shader.TileMode.CLAMP;
    Glass(int kind,float radius){this.kind=kind;r=radius;}
    void ramp(Canvas c,float h,int[] colors,float...stops){
        p.setShader(new LinearGradient(0,0,0,h,colors,stops.length==0?null:stops,clamp));
        c.drawPaint(p);
    }
    void sky(Canvas c,int w,int h){
        c.scale(w/1024f,h/640f);
        ramp(c,640,accented(0xff130910,0xff38111f,0xff541321,0xff211016,0xff0d090c));
        p.setShader(new RadialGradient(710,350,495,tint(0xe9eb3350),tint(0x00b32642),clamp));c.drawPaint(p);
        p.setShader(new RadialGradient(140,220,340,tint(0x91f2586d),tint(0x00bf2948),clamp));c.drawPaint(p);
        for(int i=0;i<6;i++){
            shape.reset();shape.moveTo(-20,490-i*26);
            shape.cubicTo(415,660-i*28,680,340+i*29,1050,72+i*22);
            shape.cubicTo(710,525+i*12,380,680-i*32,-20,495-i*20);shape.close();
            p.setShader(new LinearGradient(50,530,1000,120,accented(0x00c92038,0x6cfc4a65,0x22ff9aad,0x83ff3956),null,clamp));
            c.drawPath(shape,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.9f);
            p.setShader(new LinearGradient(30,0,1024,0,new int[]{0x00ffffff,0x67ffd4db,0x00ffffff},null,clamp));
            c.drawPath(shape,p);p.setStyle(Paint.Style.FILL);
        }
        ramp(c,640,new int[]{0x24000000,0x00000000,0x60000000});
    }
    public void draw(Canvas c){
        Rect b=getBounds();int w=b.width(),h=b.height();if(w<2||h<2)return;
        int save=c.save();c.translate(b.left,b.top);c.clipRect(0,0,w,h);
        p.setStyle(Paint.Style.FILL);
        if(kind==WALL){sky(c,w,h);c.restoreToCount(save);return;}
        float edge=Math.max(1,Math.min(2.5f,r*.13f));
        box.set(edge/2,edge/2,w-edge/2,h-edge/2);
        shape.reset();shape.addRoundRect(box,r,r,Path.Direction.CW);
        c.save();c.clipPath(shape);
        if(!glossy && kind!=CLOSE){
            p.setShader(null);
            p.setColor(kind==SELECT?tint(0xff812736):kind==WELL?0xff242125:0xff353035);
            c.drawPaint(p);
        }else if(kind==WELL)ramp(c,h,new int[]{0xfa272327,0xfc302c2f,0xff211f22,0xff393136},0,.06f,.95f,1);
        else{
            int[] colors=kind==CLOSE?new int[]{0xfffaa59c,0xffed6c57,0xffb32612,0xff8a1009,0xffe85634}:
                kind==SELECT?accented(0xff9d4e5b,0xff812736,0xff681e2c,0xff4c1521,0xff8a3648):
                kind==BAR?new int[]{0xf4534a4f,0xf43c3539,0xf4322c30,0xf4242124,0xf447363d}:
                new int[]{0xf867545d,0xf448373f,0xf4403239,0xf4272226,0xf449353e};
            ramp(c,h,colors,0,.42f,.44f,.82f,1);
            float lip=Math.min(h*.46f,42f*edge);
            shape.reset();shape.moveTo(0,0);shape.lineTo(w,0);shape.lineTo(w,lip*.72f);
            shape.quadTo(w*.42f,lip*1.3f,0,lip*.85f);shape.close();
            p.setShader(new LinearGradient(0,0,0,lip,0x25fff0f5,0x09fff2f7,clamp));c.drawPath(shape,p);
            p.setShader(new LinearGradient(0,0,w,h*.18f,new int[]{0x00ffffff,0x1affffff,0x00ffffff,0x00ffffff,0x14f9bbc8,0x00ffffff},new float[]{0,.14f,.16f,.62f,.71f,1},clamp));
            c.drawPaint(p);
        }
        c.restore();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(edge);
        p.setShader(new LinearGradient(0,0,0,h,new int[]{0xffab8c98,0xa47b656f,0x8664525b,0xcab68d9b},null,clamp));
        c.drawRoundRect(box,r,r,p);
        c.restoreToCount(save);
    }
    public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}
    public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);invalidateSelf();}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}

    static final class Orb extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path mark=new Path();
        final Shader.TileMode clamp=Shader.TileMode.CLAMP;
        Orb(Context c,Runnable open){
            super(c);setContentDescription("Start");setTooltipText("Start");setFocusable(true);
            setOnClickListener(v->open.run());
        }
        protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
        protected void onDraw(Canvas c){
            int s=c.save();c.translate(getWidth()/2f,getHeight()/2f);
            float f=Math.min(getWidth(),getHeight())/100f;c.scale(f,f);
            boolean hot=isHovered()||isFocused()||isSelected();
            p.setShader(new RadialGradient(0,0,50,accented(0x00000000,hot?0xffffa5b7:0x99180a10,0x00000000),new float[]{0,.87f,1},clamp));
            c.drawCircle(0,0,50,p);
            p.setShader(new LinearGradient(0,-45,0,45,new int[]{0xffffffff,0xffb798a4,0xff4a2533,0xff9f7888,0xffe8c8d4},null,clamp));c.drawCircle(0,0,45,p);
            p.setShader(new RadialGradient(1,28,72,accented(hot?0xffffa6bd:0xffed667f,0xff9e273f,0xff37101d,0xff6f2237),null,clamp));c.drawCircle(0,0,41,p);
            if(isPressed())c.translate(0,3);
            for(int i=0;i<3;i++){
                float y=-24+13*i;
                mark.reset();mark.moveTo(-25,y+12);mark.lineTo(0,y);mark.lineTo(25,y+12);
                mark.lineTo(0,y+24);mark.close();
                p.setShader(new LinearGradient(-23,y,19,y+24,i==0?0xffffb6ba:0xffffffff,i==0?0xffe82449:0xffe6b6c1,clamp));
                c.drawPath(mark,p);
            }
            p.setShader(new LinearGradient(0,-38,0,2,0xdeffffff,0x08ffffff,clamp));c.drawOval(-34,-38,34,1,p);
            c.restoreToCount(s);
        }
    }
}
