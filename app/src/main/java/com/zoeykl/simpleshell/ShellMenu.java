package com.zoeykl.simpleshell;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class ShellMenu {
    private final Desk desk;
    private final View anchor;
    private final LinearLayout card,rows;
    private View firstItem;

    ShellMenu(Desk desk,View anchor,String title){
        this.desk=desk;this.anchor=anchor;
        card=desk.row(true);
        card.setBackground(new Glass(Glass.MENU,desk.dp(7)));
        card.setElevation(desk.dp(9));
        card.setPadding(desk.dp(4),desk.dp(3),desk.dp(4),desk.dp(4));
        card.setClickable(true);

        TextView header=desk.label(title,12);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(Glass.tint(0xfff4c5d0));
        header.setSingleLine();
        header.setEllipsize(TextUtils.TruncateAt.END);
        header.setAccessibilityHeading(true);
        card.addView(header,-1,desk.dp(32));

        rows=desk.row(true);
        rows.setBackground(new Glass(Glass.WELL,desk.dp(4)));
        rows.setPadding(desk.dp(3),desk.dp(3),desk.dp(3),desk.dp(3));
        ScrollView scroll=desk.scroll(rows);
        card.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }

    void item(int resource,String title,Runnable action){
        LinearLayout item=desk.row(false);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setMinimumHeight(desk.dp(48));
        StateListDrawable background=new StateListDrawable();
        for(int state:new int[]{android.R.attr.state_pressed,android.R.attr.state_hovered,android.R.attr.state_focused})
            background.addState(new int[]{state},new Glass(Glass.ROW_ACTIVE,desk.dp(4)));
        background.addState(new int[0],new Glass(Glass.ROW,desk.dp(4)));
        item.setBackground(background);
        ImageView icon=new ImageView(desk.c);
        icon.setImageResource(resource);
        icon.setColorFilter(Glass.tint(0xffeed3dc));
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setPadding(desk.dp(7),desk.dp(9),desk.dp(7),desk.dp(9));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(icon,desk.dp(41),desk.dp(43));
        TextView label=desk.label(title,14);
        label.setPadding(0,desk.dp(7),desk.dp(8),desk.dp(7));
        item.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        item.setContentDescription(title);
        item.setFocusable(true);
        item.setOnClickListener(v->{desk.dismissMenu();action.run();});
        LinearLayout.LayoutParams placement=new LinearLayout.LayoutParams(-1,-2);
        placement.setMargins(0,desk.dp(1),0,desk.dp(1));
        rows.addView(item,placement);
        if(firstItem==null)firstItem=item;
    }

    void divider(){
        View line=new View(desk.c);
        line.setBackgroundColor(Glass.tint(0x63c9a7b4));
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,desk.dp(1));
        layout.setMargins(desk.dp(7),desk.dp(3),desk.dp(7),desk.dp(3));
        rows.addView(line,layout);
    }

    void show(){
        if(firstItem==null||desk.layer.getHeight()<=0)return;
        int margin=desk.dp(6);
        int width=Math.min(desk.dp(294),desk.getWidth()-2*margin);
        int maxHeight=desk.layer.getHeight()-2*margin;
        if(width<=0||maxHeight<=0)return;
        rows.measure(View.MeasureSpec.makeMeasureSpec(Math.max(0,width-card.getPaddingLeft()-card.getPaddingRight()),
                View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        int height=Math.min(maxHeight,desk.dp(32)+card.getPaddingTop()+card.getPaddingBottom()+rows.getMeasuredHeight());

        int[] origin=new int[2],location=new int[2];
        desk.getLocationInWindow(origin);
        anchor.getLocationInWindow(location);
        int ax=location[0]-origin[0],ay=location[1]-origin[1];
        boolean pointer=desk.hasMenuPoint(ax,ay,anchor.getWidth(),anchor.getHeight());
        int x=pointer?desk.menuX:ax;
        int y=pointer?desk.menuY+desk.dp(8):ay+anchor.getHeight();
        if(y+height>desk.layer.getHeight()-margin)y=(pointer?desk.menuY:ay)-height-desk.dp(4);

        desk.dismissMenu();
        FrameLayout overlay=new FrameLayout(desk.c);
        overlay.setOnClickListener(v->desk.dismissMenu());
        FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(width,height,Gravity.TOP|Gravity.LEFT);
        position.leftMargin=Math.max(margin,Math.min(x,desk.getWidth()-width-margin));
        position.topMargin=Math.max(margin,Math.min(y,desk.layer.getHeight()-height-margin));
        overlay.addView(card,position);
        desk.menu=overlay;
        desk.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        if(!desk.isInTouchMode())firstItem.requestFocus();
    }
}
