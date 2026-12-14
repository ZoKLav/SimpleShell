package com.zoeykl.simpleshell;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Original vector treatment based on SimpleLock's aurora, chrome and channel colors. */
final class Glass extends Drawable {
    static final int WALL=0, PANEL=1, BAR=2, WELL=3, SELECT=4, CLOSE=5, MENU=6, ROW=7, ROW_ACTIVE=8;
    private static float hueShift;
    private static float saturationScale=1f;
    private static boolean glossy=true;
    private static final android.util.SparseIntArray tintedColors=new android.util.SparseIntArray();
    static void configure(android.content.SharedPreferences settings){
        int color=settings.getInt("shellAccent",Personalization.RED);
        float[] base=new float[3],accent=new float[3];
        Color.colorToHSV(Personalization.RED,base);
        Color.colorToHSV(color,accent);
        tintedColors.clear();
        hueShift=accent[0]-base[0];
        saturationScale=Math.min(1.5f,accent[1]/base[1]);
        glossy=settings.getBoolean("shellStyle",true);
    }
    static int tint(int color){
        if(Math.abs(hueShift)<.01f && Math.abs(saturationScale-1)<.01f)return color;
        int cached=tintedColors.indexOfKey(color);
        if(cached>=0)return tintedColors.valueAt(cached);
        float[] hsv=new float[3];Color.colorToHSV(color,hsv);
        hsv[0]=(hsv[0]+hueShift+360f)%360f;
        hsv[1]=Math.max(0,Math.min(1,hsv[1]*saturationScale));
        int result=Color.HSVToColor(Color.alpha(color),hsv);
        tintedColors.put(color,result);
        return result;
    }
    private static int[] accented(int... colors){
        for(int i=0;i<colors.length;i++)colors[i]=tint(colors[i]);
        return colors;
    }
    static boolean isGlossy(){return glossy;}
    final int kind,customColor;
    final float r;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF box=new RectF();
    final Path shape=new Path();
    final Shader.TileMode clamp=Shader.TileMode.CLAMP;
    Glass(int kind,float radius){this(kind,radius,Color.TRANSPARENT);}
    Glass(int kind,float radius,int color){this.kind=kind;r=radius;customColor=color;}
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
            p.setShader(new LinearGradient(30,0,1024,0,accented(0x00ffffff,0x67ffd4db,0x00ffffff),null,clamp));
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
        boolean row=kind==ROW||kind==ROW_ACTIVE;
        if(row)drawRow(c,h);
        else if(!glossy){
            p.setShader(null);
            p.setColor(customColor!=Color.TRANSPARENT?customColor:tint(kind==SELECT?0xff812736:kind==CLOSE?0xff893346:
                    kind==WELL?0xff242125:kind==MENU?0xff342832:0xff353035));
            c.drawPaint(p);
        }else{
            if(customColor!=Color.TRANSPARENT){
                ramp(c,h,new int[]{Appearance.blend(customColor,Color.WHITE,.32f),customColor,
                        Appearance.blend(customColor,Color.BLACK,.18f),Appearance.blend(customColor,Color.BLACK,.44f),
                        Appearance.blend(customColor,Color.WHITE,.10f)},0,.39f,.44f,.83f,1);
            }else if(kind==WELL){
                ramp(c,h,accented(0xf5493d45,0xfc30272e,0xff211f22,0xff493841),0,.075f,.92f,1);
            }else{
                int[] colors=kind==CLOSE?accented(0xffffb2be,0xffdb647a,0xffa92f4b,0xff7c2538,0xffc9516e):
                    kind==MENU?accented(0xff795565,0xff503943,0xff3b2b34,0xff292229,0xff4c3240):
                    kind==SELECT?accented(0xffb95771,0xff8c3048,0xff681e2c,0xff4c1521,0xff9a3d55):
                    kind==BAR?accented(0xf47a5366,0xf44f3644,0xf433242e,0xf4252025,0xf44e3242):
                    accented(0xf88c6377,0xf4553948,0xf4402d37,0xf4272226,0xf4533648);
                ramp(c,h,colors,0,.40f,.44f,.83f,1);
            }
            drawReflection(c,w,h,edge);
        }
        c.restore();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(edge);
        int[] rim=customColor!=Color.TRANSPARENT?new int[]{Appearance.blend(customColor,Color.WHITE,.68f),
                Appearance.blend(customColor,Color.WHITE,.24f),customColor,Appearance.blend(customColor,Color.WHITE,.46f)}:
                accented(0xffdac2cd,0xa48f7382,0x8664525b,0xcacfa5b8);
        if(row){
            p.setShader(null);
            p.setColor(tint(kind==ROW_ACTIVE?0xcfa56277:0x558b6f7d));
        }else if(glossy)p.setShader(new LinearGradient(0,0,0,h,rim,null,clamp));
        else{
            p.setShader(null);
            p.setColor(customColor!=Color.TRANSPARENT?Appearance.blend(customColor,Color.WHITE,.25f):tint(0xff7b656f));
        }
        c.drawRoundRect(box,r,r,p);
        c.restoreToCount(save);
    }
    private void drawRow(Canvas canvas,int height){
        int fill=customColor!=Color.TRANSPARENT?customColor:tint(kind==ROW_ACTIVE?0xff593543:0xff352d34);
        if(glossy){
            ramp(canvas,height,new int[]{Appearance.blend(fill,Color.WHITE,.075f),fill,
                    Appearance.blend(fill,Color.BLACK,.09f)});
        }else{
            p.setShader(null);
            p.setColor(fill);
            canvas.drawPaint(p);
        }
    }
    private void drawReflection(Canvas canvas,int width,int height,float edge){
        boolean inset=kind==WELL;
        float lip=Math.min(height*(inset?.30f:.46f),(inset?17f:42f)*edge);
        shape.reset();
        shape.moveTo(0,0);
        shape.lineTo(width,0);
        shape.lineTo(width,lip*.73f);
        shape.quadTo(width*.42f,lip*1.27f,0,lip*.83f);
        shape.close();
        // The white reflection stays visible when the selected tint is very dark or nearly gray.
        p.setShader(new LinearGradient(0,0,0,lip,inset?0x2cffffff:0x63ffffff,
                inset?0x03ffffff:0x0cffffff,clamp));
        canvas.drawPath(shape,p);
        if(inset)return;
        p.setShader(new LinearGradient(0,0,width,height*.18f,
                accented(0x00ffffff,0x26ffffff,0x00ffffff,0x00ffffff,0x22f9bbc8,0x00ffffff),
                new float[]{0,.14f,.16f,.62f,.71f,1},clamp));
        canvas.drawPaint(p);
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
            p.setShader(new LinearGradient(0,-45,0,45,accented(0xffffffff,0xffb798a4,0xff4a2533,0xff9f7888,0xffe8c8d4),null,clamp));c.drawCircle(0,0,45,p);
            p.setShader(new RadialGradient(1,28,72,accented(hot?0xffffa6bd:0xffed667f,0xff9e273f,0xff37101d,0xff6f2237),null,clamp));c.drawCircle(0,0,41,p);
            if(isPressed())c.translate(0,3);
            for(int i=0;i<3;i++){
                float y=-24+13*i;
                mark.reset();mark.moveTo(-25,y+12);mark.lineTo(0,y);mark.lineTo(25,y+12);
                mark.lineTo(0,y+24);mark.close();
                p.setShader(new LinearGradient(-23,y,19,y+24,tint(i==0?0xffffb6ba:0xffffffff),tint(i==0?0xffe82449:0xffe6b6c1),clamp));
                c.drawPath(mark,p);
            }
            p.setShader(new LinearGradient(0,-38,0,2,0xdeffffff,0x08ffffff,clamp));c.drawOval(-34,-38,34,1,p);
            c.restoreToCount(s);
        }
    }
}
