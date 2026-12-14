package com.zoeykl.simpleshell;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.widget.*;
import android.view.View;
import java.io.InputStream;
import java.util.Locale;

final class Personalization {
    static final int PICK_WALLPAPER=40;
    static final int RED=0xffad3550;
    private static final String[] THEME_KEYS={"shellAccent","shellStyle","wallpaper","wallpaperFit",
            "separateFileIconPalette","taskbarHeight","iconSize","compactStart","startAll","showRecents","clock24","clockDate",
            "desktopShortcuts","showBattery","showNetwork","showBell","windowBorder","windowCorner","titleHeight","titleText","titleFill","frameColor","titleCentered","titleMinimize","titleMaximize","snapEnabled"};
    private static final String[] FITS={"Fill","Fit","Stretch"};

    private static final String[] THEMES={"Crimson","Cobalt","Jade","Violet","Amber","Graphite"};
    private static final int[] ACCENTS={RED,0xff3878bc,0xff348276,0xff7957ac,0xffa86632,0xff666973};

    static void restoreGlassDefault(SharedPreferences prefs){
        if(prefs.getBoolean("glassPresetsUpdated",false))return;
        SharedPreferences.Editor update=prefs.edit().putBoolean("glassPresetsUpdated",true);
        int accent=prefs.getInt("shellAccent",RED);
        if(accent==ACCENTS[4]||accent==ACCENTS[5]){
            // Earlier Amber and Graphite presets set Matte without a separate finish selection.
            update.remove("shellStyle");
        }
        update.apply();
    }

    static void controls(Control panel){
        Desk desk=panel.d;
        android.content.SharedPreferences prefs=panel.h.p;
        panel.sub("Desktop themes");
        for(int i=0;i<THEMES.length;i+=2){
            LinearLayout row=desk.row(false);
            for(int j=i;j<i+2;j++){
                int theme=j,color=ACCENTS[j];
                boolean selected=prefs.getInt("shellAccent",RED)==color&&!prefs.contains("wallpaper");
                LinearLayout card=desk.row(true);
                card.setGravity(android.view.Gravity.CENTER);
                ControlChrome.background(desk,card,Glass.ROW,selected);
                View preview=new DesktopSample(desk,color);
                LinearLayout.LayoutParams sample=new LinearLayout.LayoutParams(-1,desk.dp(62));
                sample.setMargins(desk.dp(12),desk.dp(9),desk.dp(12),0);
                card.addView(preview,sample);
                TextView title=desk.label(THEMES[j]+(selected?"  ✓":""),14);
                title.setGravity(android.view.Gravity.CENTER);
                card.addView(title,-1,-2);
                card.setFocusable(true);
                card.setOnClickListener(v->{
                    SharedPreferences.Editor editor=prefs.edit();
                    for(String key:new String[]{"frameColor","titleFill","wallpaper","wallpaperFit"})editor.remove(key);
                    editor.putInt("shellAccent",ACCENTS[theme]).remove("separateFileIconPalette").apply();
                    panel.h.wallpaper=null;panel.h.wallpaperRequest++;
                    apply(panel.h);panel.redraw();
                });
                LinearLayout.LayoutParams tile=new LinearLayout.LayoutParams(0,desk.dp(100),1);
                tile.setMargins(desk.dp(4),desk.dp(4),desk.dp(4),desk.dp(4));
                row.addView(card,tile);
            }
            panel.body.addView(row,-1,-2);
        }
        panel.action("Window Color and Appearance","Accent, finish, frames and taskbar.",()->appearance(panel));
        panel.action("Desktop Background",prefs.contains("wallpaper")?"Selected image":"Aurora",()->chooseWallpaper(panel));
        panel.action("Display","Resolution and hosted displays.",()->panel.showPage(0));
    }

    private static final class DesktopSample extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Glass window,bar;
        private final int color;
        DesktopSample(Desk desk,int color){
            super(desk.c);
            this.color=color;
            window=new Glass(Glass.PANEL,desk.dp(4),color);
            bar=new Glass(Glass.BAR,desk.dp(2),Appearance.blend(color,Color.BLACK,.48f));
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            paint.setShader(new LinearGradient(0,0,w,h,Appearance.blend(color,Color.BLACK,.72f),
                    Appearance.blend(color,Color.WHITE,.19f),Shader.TileMode.CLAMP));
            canvas.drawRoundRect(0,0,w,h,5,5,paint);
            paint.setShader(null);
            int left=w*34/100,top=h/7,right=w*88/100,bottom=h*74/100;
            window.setBounds(left,top,right,bottom);
            window.draw(canvas);
            paint.setColor(0xff232027);
            canvas.drawRoundRect(left+3,top+h/6,right-3,bottom-3,2,2,paint);
            paint.setColor(0xffe0d0df);
            canvas.drawCircle(right-6,top+5,1.5f,paint);
            bar.setBounds(0,h*83/100,w,h);
            bar.draw(canvas);
            paint.setColor(Appearance.blend(color,Color.WHITE,.48f));
            canvas.drawCircle(w*.08f,h*.91f,Math.max(2,h*.055f),paint);
        }
    }

    static void appearance(Control panel){
        panel.route("Window Color and Appearance",ControlCatalog.GROUPS[4],()->appearanceControls(panel));
    }

    private static void appearanceControls(Control panel){
        Desk desk=panel.d;
        Home home=desk.h;
        SharedPreferences prefs=home.p;
        panel.sub("Theme and wallpaper");
        panel.action("Accent color",String.format(Locale.ROOT,"#%06X",prefs.getInt("shellAccent",RED)&0xffffff),
                ()->chooseColor(panel));
        panel.choice("Glass finish","Turn off for Matte.",prefs.getBoolean("shellStyle",true),glassy->{
            prefs.edit().putBoolean("shellStyle",glassy).apply();
            apply(home);panel.redraw();
        });
        panel.action("Desktop background",prefs.contains("wallpaper")?"Selected image":"Aurora",()->chooseWallpaper(panel));
        panel.action("Image placement",FITS[fit(prefs)],()->{
            prefs.edit().putInt("wallpaperFit",(fit(prefs)+1)%FITS.length).apply();
            apply(home);panel.redraw();
        });
        panel.sub("Window frames");
        values(panel,"Border width","windowBorder",3,new int[]{1,3,6,9},new String[]{"Thin","Standard","Wide","Extra wide"});
        values(panel,"Corner radius","windowCorner",8,new int[]{0,4,8,14},new String[]{"Square","Slightly rounded","Rounded","Soft"});
        values(panel,"Title-bar height","titleHeight",38,new int[]{30,38,46},new String[]{"Compact","Standard","Tall"});
        values(panel,"Title text","titleText",0xfff4eff0,new int[]{0xfff4eff0,0xffffbcc8,0xffbedaff},new String[]{"White","Rose","Ice"});
        values(panel,"Border color","frameColor",0,new int[]{0,0xff5b444d,0xff8f2944,0xff3d546b,0xff4f675e},
                new String[]{"Theme","Charcoal","Crimson","Slate blue","Jade"});
        values(panel,"Title-bar fill","titleFill",0,new int[]{0,0xff262226,0xff6c2436,0xff283a53},
                new String[]{"Match frame","Charcoal","Red","Blue"});
        toggle(panel,"Center window titles","titleCentered",false);
        toggle(panel,"Show Minimize button","titleMinimize",true);
        toggle(panel,"Show Maximize button","titleMaximize",true);
        toggle(panel,"Snap at screen edges","snapEnabled",true);
        panel.action("Start orb",prefs.getString("orbMedia","").isEmpty()?"Default glass orb":prefs.getString("orbMedia","").toUpperCase(Locale.ROOT),
                ()->StartOrb.choose(panel.d));
        panel.sub("Desktop and Start");
        cycle(panel,"Desktop icon size","iconSize",1,new String[]{"Small","Medium","Large"});
        cycle(panel,"Taskbar height","taskbarHeight",1,new String[]{"Compact","Standard","Large"});
        toggle(panel,"Built-in desktop shortcuts","desktopShortcuts",true);
        toggle(panel,"Compact program rows","compactStart",false);
        toggle(panel,"Open Start to All programs","startAll",false);
        toggle(panel,"Show recent programs","showRecents",true);
        panel.sub("Notification area");
        toggle(panel,"Use 24-hour clock","clock24",false);
        toggle(panel,"Show date in taskbar","clockDate",true);
        toggle(panel,"Show notification bell","showBell",true);
        toggle(panel,"Show network icon","showNetwork",true);
        toggle(panel,"Show battery icon","showBattery",true);
        panel.action("Restore appearance defaults","Reset the appearance and layout options on this page.",()->
                desk.ask("Reset personalization?","Pinned apps, files and notification permissions will be kept.","Reset",()->{
                    SharedPreferences.Editor edits=prefs.edit();
                    for(String key:THEME_KEYS)edits.remove(key);
                    edits.apply();
                    home.wallpaper=null;home.wallpaperRequest++;
                    apply(home);panel.redraw();
                }));
    }

    private static void toggle(Control panel,String title,String key,boolean defaultValue){
        boolean on=panel.h.p.getBoolean(key,defaultValue);
        panel.choice(title,null,on,value->{
            panel.h.p.edit().putBoolean(key,value).apply();
            apply(panel.h);panel.redraw();
        });
    }

    private static void cycle(Control panel,String title,String key,int defaultChoice,String[] choices){
        int current=Math.max(0,Math.min(choices.length-1,panel.h.p.getInt(key,defaultChoice)));
        panel.action(title,choices[current],()->{
            LinearLayout list=panel.d.row(true);
            for(int i=0;i<choices.length;i++){
                int value=i;
                list.addView(panel.d.menuOption(choices[i]+(i==current?"  ✓":""),()->{
                    panel.d.hideSheet();panel.h.p.edit().putInt(key,value).apply();
                    apply(panel.h);panel.redraw();
                }));
            }
            panel.d.sheet(title,list,"Close",null);
        });
    }

    private static void values(Control panel,String title,String key,int fallback,int[] values,String[] labels){
        int old=panel.h.p.getInt(key,fallback);
        int index=0;while(index+1<values.length&&values[index]!=old)index++;
        panel.action(title,labels[index],()->{
            LinearLayout list=panel.d.row(true);
            for(int i=0;i<values.length;i++){
                int value=values[i];
                list.addView(panel.d.menuOption(labels[i]+(value==old?"  ✓":""),()->{
                    panel.d.hideSheet();panel.h.p.edit().putInt(key,value).apply();
                    apply(panel.h);panel.redraw();
                }));
            }
            panel.d.sheet(title,list,"Close",null);
        });
    }

    private static void chooseColor(Control panel){
        Desk desk=panel.d;
        LinearLayout list=desk.row(true);
        String[] names={"Gallery red","Cobalt","Forest","Violet","Amber","Graphite"};
        int[] colors={RED,0xff3878bc,0xff348276,0xff7957ac,0xffa86632,0xff666973};
        for(int i=0;i<colors.length;i++){
            int color=colors[i];
            TextView choice=desk.menuOption(names[i],android.R.drawable.ic_menu_edit,()->{desk.hideSheet();accent(panel,color);});
            choice.setBackground(new Glass(Glass.ROW,desk.dp(6),Appearance.blend(color,0xff1d1b1e,.52f)));
            list.addView(choice);
        }
        list.addView(desk.menuOption("Custom hex color…",android.R.drawable.ic_menu_edit,()->{
            desk.hideSheet();
            desk.edit("Accent color",String.format(Locale.ROOT,"#%06X",panel.h.p.getInt("shellAccent",RED)&0xffffff),text->{
                String value=text.trim();
                if(value.matches("#?[0-9A-Fa-f]{6}"))accent(panel,Color.parseColor(value.startsWith("#")?value:"#"+value));
                else desk.info("Accent color","Enter six hex digits, such as #AD3550.");
            });
        }));
        desk.sheet("Accent color",list,"Close",null);
    }

    private static void accent(Control panel,int color){
        panel.h.p.edit().putInt("shellAccent",color).remove("separateFileIconPalette").apply();
        apply(panel.h);panel.redraw();
    }

    private static void chooseWallpaper(Control panel){
        Desk desk=panel.d;
        Home home=panel.h;
        LinearLayout list=desk.row(true);
        list.addView(desk.menuOption("Choose image…",android.R.drawable.ic_menu_gallery,()->{
            desk.hideSheet();
            try{
                home.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),PICK_WALLPAPER);
            }catch(Exception e){desk.info("Desktop background","Android did not provide an image picker.");}
        }));
        list.addView(desk.menuOption("Use Aurora",android.R.drawable.ic_menu_view,()->{
            desk.hideSheet();home.p.edit().remove("wallpaper").apply();
            home.wallpaper=null;home.wallpaperRequest++;
            apply(home);panel.redraw();
        }));
        desk.sheet("Desktop background",list,"Close",null);
    }

    static void picked(Home home,Intent result){
        Uri uri=result.getData();
        if(uri==null)return;
        try{home.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(RuntimeException e){home.main.info("Desktop background","The selected image could not be kept after this session.");return;}
        load(home,uri,true);
    }

    static void restoreWallpaper(Home home){
        String value=home.p.getString("wallpaper",null);
        if(value!=null)load(home,Uri.parse(value),false);
    }

    private static void load(Home home,Uri uri,boolean picked){
        int ticket=++home.wallpaperRequest;
        home.worker.execute(()->{
            Bitmap image=null;
            try{
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inJustDecodeBounds=true;
                try(InputStream input=home.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(input,null,options);}
                options.inSampleSize=1;
                while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>2560)options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
                try(InputStream input=home.getContentResolver().openInputStream(uri)){image=BitmapFactory.decodeStream(input,null,options);}
            }catch(Exception ignored){}
            Bitmap result=image;
            home.runOnUiThread(()->{
                if(home.isDestroyed()||ticket!=home.wallpaperRequest)return;
                if(result==null){
                    if(picked)home.main.info("Desktop background","The selected image could not be read.");
                    return;
                }
                home.wallpaper=result;
                if(picked)home.p.edit().putString("wallpaper",uri.toString()).apply();
                apply(home);
                if(picked)home.main.toast("Desktop background updated.");
            });
        });
    }

    static int fit(SharedPreferences prefs){return Math.max(0,Math.min(2,prefs.getInt("wallpaperFit",0)));}
    static void apply(Home home){
        Glass.configure(home.p);
        home.updateSystemBars();
        for(Desk desk:home.desks)desk.applyPreferences();
    }

    static Drawable wallpaper(Bitmap bitmap,int fit){
        return new Drawable(){
            final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            @Override public void draw(Canvas canvas){
                Rect bounds=getBounds();
                int save=canvas.save();canvas.clipRect(bounds);
                canvas.drawColor(Glass.tint(0xff231d22));
                RectF target=new RectF(bounds);
                if(fit!=2){
                    float sx=bounds.width()/(float)bitmap.getWidth(),sy=bounds.height()/(float)bitmap.getHeight();
                    float scale=fit==1?Math.min(sx,sy):Math.max(sx,sy);
                    float w=bitmap.getWidth()*scale,h=bitmap.getHeight()*scale;
                    target.set(bounds.exactCenterX()-w/2,bounds.exactCenterY()-h/2,bounds.exactCenterX()+w/2,bounds.exactCenterY()+h/2);
                }
                canvas.drawBitmap(bitmap,null,target,paint);
                canvas.restoreToCount(save);
            }
            @Override public void setAlpha(int value){paint.setAlpha(value);}
            @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
            @Override public int getOpacity(){return PixelFormat.OPAQUE;}
        };
    }
}
