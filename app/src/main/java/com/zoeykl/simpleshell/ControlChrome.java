package com.zoeykl.simpleshell;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ControlChrome {
    private static final int DETAIL=0xffe1dbe1;

    static void background(Desk desk,View view,int surface,boolean selected){
        StateListDrawable states=new StateListDrawable();
        int radius=desk.dp(7);
        states.addState(new int[]{-android.R.attr.state_enabled},new Glass(Glass.WELL,radius));
        for(int state:new int[]{android.R.attr.state_pressed,android.R.attr.state_focused,android.R.attr.state_hovered})
            states.addState(new int[]{state},new Glass(Glass.ROW_ACTIVE,radius));
        states.addState(new int[0],new Glass(selected?Glass.ROW_ACTIVE:surface,radius));
        view.setBackground(states);
    }

    static TextView button(Desk desk,String label,Runnable action){
        TextView button=desk.center(label,action);
        button.setSingleLine(false);
        button.setMaxLines(2);
        button.setMinHeight(desk.dp(48));
        background(desk,button,Glass.ROW,false);
        return button;
    }

    static LauncherIcon badge(Desk desk,int icon,int color,int padding){
        Drawable glyph=desk.h.getDrawable(icon).mutate();
        glyph.setTint(0xfffbf6fb);
        LauncherIcon badge=new LauncherIcon(desk,glyph,padding);
        badge.setBackground(new Glass(Glass.ROW,desk.dp(9),Appearance.blend(color,Color.BLACK,.20f)));
        return badge;
    }

    static LinearLayout entry(Desk desk,String title,String detail,int icon,int color,
                              boolean compact,int surface,Runnable open){
        LinearLayout row=desk.row(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(desk.dp(9),desk.dp(6),desk.dp(7),desk.dp(6));
        row.setMinimumHeight(desk.dp(compact?50:62));
        if(icon!=0){
            int size=desk.dp(compact?32:42);
            row.addView(badge(desk,icon,color,compact?7:9),size,size);
        }
        LinearLayout text=desk.row(true);
        TextView name=desk.label(title,compact?14:15);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setPadding(desk.dp(icon==0?3:9),0,desk.dp(4),0);
        text.addView(name,-1,-2);
        if(detail!=null&&!detail.isEmpty()){
            TextView caption=desk.label(detail,12);
            caption.setTextColor(DETAIL);
            caption.setPadding(desk.dp(icon==0?3:9),desk.dp(2),desk.dp(4),0);
            text.addView(caption,-1,-2);
        }
        row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=desk.label("›",23);
        arrow.setPadding(0,0,0,0);
        arrow.setGravity(Gravity.CENTER);
        arrow.setTextColor(0xffede3ed);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow,desk.dp(18),-1);
        background(desk,row,surface,false);
        row.setFocusable(true);
        row.setContentDescription(detail==null||detail.isEmpty()?title:title+", "+detail);
        row.setOnClickListener(view->open.run());
        return row;
    }

    static LinearLayout heading(Desk desk,String heading,String category,int icon,int color){
        LinearLayout banner=desk.row(false);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(desk.dp(11),desk.dp(9),desk.dp(10),desk.dp(9));
        banner.setBackground(new Glass(Glass.PANEL,desk.dp(9)));
        banner.setMinimumHeight(desk.dp(66));
        banner.addView(badge(desk,icon,color,10),desk.dp(44),desk.dp(44));
        LinearLayout titles=desk.row(true);
        if(category!=null){
            TextView section=desk.label(category,12);
            section.setTextColor(DETAIL);
            section.setSingleLine(true);
            section.setEllipsize(TextUtils.TruncateAt.END);
            titles.addView(section,-1,-2);
        }
        TextView title=desk.label(heading,22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setAccessibilityHeading(true);
        titles.addView(title,-1,-2);
        banner.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        return banner;
    }

    static int badgeColor(Desk desk){
        return desk.h.p.getInt("shellAccent",Personalization.RED);
    }
}
