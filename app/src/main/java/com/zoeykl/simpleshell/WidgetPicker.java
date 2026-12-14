package com.zoeykl.simpleshell;

import android.appwidget.AppWidgetProviderInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

final class WidgetPicker {
    private final Desk desk;
    private final Consumer<AppWidgetProviderInfo> select;
    private final List<Entry> entries=new ArrayList<>(), visible=new ArrayList<>();
    private final LruCache<Entry,Drawable.ConstantState> previews=new LruCache<>(24);

    private static final class Entry {
        final AppWidgetProviderInfo provider;
        final String name,app;

        Entry(AppWidgetProviderInfo provider,String name,String app){
            this.provider=provider;this.name=name;this.app=app;
        }
    }

    WidgetPicker(Desk desk,List<AppWidgetProviderInfo> providers,Consumer<AppWidgetProviderInfo> select){
        this.desk=desk;this.select=select;
        PackageManager pm=desk.h.getPackageManager();
        Map<String,String> apps=new HashMap<>();
        for(AppWidgetProviderInfo provider:providers){
            String pkg=provider.provider.getPackageName();
            String app=apps.get(pkg);
            if(app==null){
                try{app=pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();}
                catch(PackageManager.NameNotFoundException ignored){app=pkg;}
                apps.put(pkg,app);
            }
            String name=provider.loadLabel(pm);
            entries.add(new Entry(provider,name==null||name.isEmpty()?app:name,app));
        }
        entries.sort(Comparator.comparing((Entry item)->item.app,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(item->item.name,String.CASE_INSENSITIVE_ORDER));
        visible.addAll(entries);
    }

    void show(){
        LinearLayout contents=desk.row(true);
        EditText search=new EditText(desk.c);
        search.setSingleLine();
        search.setHint("Search widgets");
        search.setTextColor(desk.ink);
        search.setHintTextColor(0xffccc4ce);
        search.setTextSize(14);
        search.setPadding(desk.dp(12),0,desk.dp(12),0);
        search.setBackground(new Glass(Glass.ROW,desk.dp(6)));
        contents.addView(search,-1,desk.dp(48));

        GridView grid=new GridView(desk.c);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(desk.dp(206));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(desk.dp(8));
        grid.setHorizontalSpacing(desk.dp(8));
        grid.setPadding(desk.dp(2),desk.dp(8),desk.dp(2),desk.dp(2));
        grid.setClipToPadding(false);
        grid.setSelector(android.R.color.transparent);
        grid.setOnItemClickListener((parent,view,position,id)->select.accept(visible.get(position).provider));

        TextView empty=desk.label("No matching widgets.",14);
        empty.setGravity(Gravity.CENTER);
        FrameLayout area=new FrameLayout(desk.c);
        area.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        area.addView(empty,new FrameLayout.LayoutParams(-1,-1));
        contents.addView(area,desk.fill());
        grid.setEmptyView(empty);

        BaseAdapter adapter=new BaseAdapter(){
            @Override public int getCount(){return visible.size();}
            @Override public Entry getItem(int i){return visible.get(i);}
            @Override public long getItemId(int i){return i;}
            @Override public View getView(int i,View recycled,ViewGroup parent){
                Card card=recycled instanceof Card?(Card)recycled:new Card();
                card.bind(getItem(i));
                return card;
            }
        };
        grid.setAdapter(adapter);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            public void onTextChanged(CharSequence text,int start,int before,int count){}
            public void afterTextChanged(Editable text){
                String query=text.toString().trim().toLowerCase(Locale.ROOT);
                visible.clear();
                for(Entry entry:entries){
                    if((entry.name+" "+entry.app).toLowerCase(Locale.ROOT).contains(query))visible.add(entry);
                }
                adapter.notifyDataSetChanged();
                if(!visible.isEmpty())grid.setSelection(0);
            }
        });
        desk.sheet("Desktop widgets",contents,"Close",null,false);
    }

    private final class Card extends LinearLayout {
        private final ImageView preview;
        private final TextView title,app;
        private Entry current;

        Card(){
            super(desk.c);
            setOrientation(VERTICAL);
            setLayoutParams(new AbsListView.LayoutParams(-1,-2));
            setMinimumHeight(desk.dp(140));
            setPadding(desk.dp(6),desk.dp(6),desk.dp(6),desk.dp(7));
            ControlChrome.background(desk,this,Glass.ROW,false);
            preview=new ImageView(desk.c);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setPadding(desk.dp(10),desk.dp(7),desk.dp(10),desk.dp(7));
            preview.setBackground(new Glass(Glass.WELL,desk.dp(5)));
            preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(preview,-1,desk.dp(86));
            title=desk.label("",14);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setMaxLines(2);
            addView(title,-1,-2);
            app=desk.label("",12);
            app.setTextColor(0xffd8cdd7);
            addView(app,-1,-2);
        }

        void bind(Entry item){
            if(current==item)return;
            current=item;
            title.setText(item.name);
            app.setText(item.app.equals(item.name)?"":item.app);
            app.setVisibility(item.app.equals(item.name)?GONE:VISIBLE);
            setContentDescription(item.app.equals(item.name)?item.name:item.name+", "+item.app);
            Drawable.ConstantState cached=previews.get(item);
            if(cached!=null){
                preview.setImageDrawable(cached.newDrawable(getResources()));
                return;
            }
            preview.setImageResource(android.R.drawable.ic_menu_view);
            if(desk.h.worker.isShutdown())return;
            int density=getResources().getDisplayMetrics().densityDpi;
            desk.h.worker.execute(()->{
                Drawable loaded=null;
                try{loaded=item.provider.loadPreviewImage(desk.c,density);}
                catch(RuntimeException ignored){}
                if(loaded==null)try{loaded=item.provider.loadIcon(desk.c,density);}
                catch(RuntimeException ignored){}
                if(loaded==null)return;
                Drawable asset=loaded;
                desk.h.runOnUiThread(()->{
                    Drawable.ConstantState state=asset.getConstantState();
                    if(state!=null)previews.put(item,state);
                    if(current==item)preview.setImageDrawable(asset);
                });
            });
        }
    }
}
